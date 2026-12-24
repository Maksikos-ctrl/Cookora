package com.cookora.data.repository

import com.cookora.data.demo.ChefReply
import com.cookora.data.demo.ChefReplyParser
import com.cookora.data.demo.DemoChef
import com.cookora.data.local.ChatDao
import com.cookora.data.local.ChatEntity
import com.cookora.data.local.GeneratedRecipeEntity
import com.cookora.data.local.RecipeDao
import com.cookora.data.remote.ChatRequestDto
import com.cookora.data.remote.ChatTurnDto
import com.cookora.data.remote.ChefStream
import com.cookora.data.remote.ContextDto
import com.cookora.data.remote.CookoraApi
import com.cookora.data.remote.RecipeRequestDto
import com.cookora.data.remote.VisionRequestDto
import com.cookora.data.remote.toImageDto
import com.cookora.domain.model.ChatMessage
import com.cookora.domain.model.ChatRole
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.DetectedIngredient
import com.cookora.domain.model.DishFeedback
import com.cookora.domain.model.GeneratorRequest
import com.cookora.domain.model.Recipe
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.RecipeRepository
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class RemoteServices(val api: CookoraApi, val stream: ChefStream)

/** [services] is null when no backend URL was configured at build time. The app then runs in Demo Mode. */
class Backend(val services: RemoteServices?)

@Singleton
class ChefRepositoryImpl @Inject constructor(
    backend: Backend,
    private val demo: DemoChef,
    private val chat: ChatDao,
    private val recipeDao: RecipeDao,
    private val recipes: RecipeRepository,
    private val json: Json,
) : ChefRepository {
    private val remote = backend.services

    override val isDemo: Boolean = remote == null

    override val history: Flow<List<ChatMessage>> = chat.history().map { rows -> rows.map { it.toDomain() } }

    override fun ask(question: String, image: File?, context: ChefContext): Flow<String> = flow {
        chat.insert(entity(ChatRole.USER, question, image?.path))
        val reply = if (remote == null) {
            demo.answer(question, context, recipes.recipes.first(), catalog()).also { typeOut(it) }
        } else {
            var raw = ""
            remote.stream.chat(ChatRequestDto(turns(image), context.toDto())).collect { piece ->
                raw += piece
                emit(ChefReplyParser.parse(raw).text)
            }
            ChefReplyParser.parse(raw)
        }
        chat.insert(
            entity(ChatRole.CHEF, reply.text).copy(
                recipeIds = reply.recipeIds.joinToString(","),
                timerSeconds = reply.timerSeconds,
                isDemo = isDemo,
            ),
        )
    }

    override suspend fun clearHistory() = chat.clear()

    override suspend fun generateRecipe(request: GeneratorRequest, context: ChefContext): Recipe {
        val services = remote ?: return demo.pickRecipe(request, context, recipes.recipes.first())
        val catalog = catalog()
        val dto = services.api.generateRecipe(
            RecipeRequestDto(
                wishes = request.wishes,
                servings = request.servings,
                maxMinutes = request.maxMinutes,
                maxBudgetEur = request.maxBudgetEur,
                knownIngredients = catalog.keys.toList(),
                context = context.toDto(withPantry = request.usePantry),
            ),
        )
        val id = "ai-${UUID.randomUUID()}"
        recipeDao.upsertGenerated(listOf(GeneratedRecipeEntity(id, json.encodeToString(dto), System.currentTimeMillis())))
        return dto.toDomain(id, catalog)
    }

    override suspend fun detectIngredients(image: File, languageTag: String): List<DetectedIngredient> {
        val catalog = catalog()
        val services = remote ?: return demo.sampleDetection(catalog)
        val request = VisionRequestDto(image.toImageDto(), languageTag, catalog.keys.toList())
        return services.api.detectIngredients(request).ingredients.map { item ->
            val known = item.id?.let(catalog::get)
            DetectedIngredient(
                known?.id, known?.name ?: item.name, known?.emoji ?: item.emoji,
                item.estimatedGrams.coerceAtLeast(0.0), item.confidence.coerceIn(0.0, 1.0),
            )
        }
    }

    override suspend fun reviewDish(image: File, recipe: Recipe?, languageTag: String): DishFeedback {
        val services = remote ?: return demo.sampleReview(recipe)
        val review = services.api.reviewDish(
            VisionRequestDto(image.toImageDto(), languageTag, recipe = recipe?.describe()),
        )
        return DishFeedback(
            review.summary, review.appearance.coerceIn(0, 100), review.color.coerceIn(0, 100),
            review.texture.coerceIn(0, 100), review.presentation.coerceIn(0, 100), review.improvements, isDemo = false,
        )
    }

    private suspend fun catalog() = recipes.ingredients().first().associateBy { it.id }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<String>.typeOut(reply: ChefReply) {
        val words = reply.text.split(' ')
        words.indices.forEach { index ->
            emit(words.take(index + 1).joinToString(" "))
            delay(TYPING_DELAY_MS)
        }
    }

    /** The newest messages, starting with a user turn. Only the current photo is sent, not older ones. */
    private suspend fun turns(image: File?): List<ChatTurnDto> {
        val rows = chat.latest(MAX_TURNS).dropWhile { it.role != ChatRole.USER }
        return rows.mapIndexed { index, row ->
            ChatTurnDto(
                role = if (row.role == ChatRole.USER) "user" else "assistant",
                text = row.text.take(MAX_TEXT),
                image = if (index == rows.lastIndex) image?.toImageDto() else null,
            )
        }
    }

    private suspend fun ChefContext.toDto(withPantry: Boolean = true) = ContextDto(
        language = languageTag.split('-').take(2).joinToString("-").takeIf { LANGUAGE.matches(it) } ?: languageTag.take(2),
        recipe = recipe?.describe(),
        step = stepIndex?.let { index -> recipe?.steps?.getOrNull(index)?.let { "${index + 1}: ${it.text}" } },
        pantry = if (withPantry) pantry.map { "${it.name}: ${it.grams.toInt()} g" }.take(200) else emptyList(),
        allergens = preferences.allergens.map { it.name },
        goal = preferences.goal.name,
        skill = preferences.skill.name,
        catalog = recipes.recipes.first().take(200).associate { it.id to it.title },
    )

    private fun Recipe.describe(): String = buildString {
        appendLine("$title, $servings servings")
        ingredients.forEach { appendLine("- ${it.ingredient.name}: ${"%.1f".format(java.util.Locale.ROOT, it.amount)} ${it.unit}") }
        steps.forEachIndexed { index, step -> appendLine("${index + 1}. ${step.text}") }
    }.take(MAX_RECIPE)

    private fun entity(role: ChatRole, text: String, imagePath: String? = null) =
        ChatEntity(0, role, text, imagePath, "", null, false, System.currentTimeMillis())

    private companion object {
        const val TYPING_DELAY_MS = 35L
        const val MAX_TURNS = 20
        const val MAX_TEXT = 4000
        const val MAX_RECIPE = 8000
        val LANGUAGE = Regex("[a-z]{2}(-[A-Za-z]{2,4})?")
    }
}

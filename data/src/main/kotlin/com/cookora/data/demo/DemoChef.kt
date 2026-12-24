package com.cookora.data.demo

import com.cookora.data.DemoPhrases
import com.cookora.domain.logic.PantryMatcher
import com.cookora.domain.logic.Recommender
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.DetectedIngredient
import com.cookora.domain.model.DishFeedback
import com.cookora.domain.model.GeneratorRequest
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.Recipe
import java.time.LocalDate
import javax.inject.Inject

/**
 * Rule-based stand-in used when no backend is configured. It never pretends to be AI:
 * everything it returns is flagged as demo and the UI labels it.
 */
class DemoChef @Inject constructor(private val phrases: DemoPhrases) {

    fun answer(question: String, context: ChefContext, recipes: List<Recipe>, catalog: Map<String, Ingredient>): ChefReply {
        val text = question.lowercase()
        val asksToReplace = REPLACE.any { it in text }
        val ingredient = catalog.values.filter { mentions(text, it) }.maxByOrNull { it.name.length }
        return when {
            asksToReplace && ingredient != null && ingredient.substituteIds.isNotEmpty() -> {
                val options = ingredient.substituteIds.mapNotNull(catalog::get)
                    .filter { option -> option.allergens.none { it in context.preferences.allergens } }
                    .joinToString { it.name }
                ChefReply(phrases.substitute(ingredient.name, options.ifEmpty { "–" }), emptyList(), null)
            }
            SALT.any { it in text } -> ChefReply(phrases.overSalted, emptyList(), null)
            BURNT.any { it in text } -> ChefReply(phrases.burnt, emptyList(), null)
            COOK.any { it in text } -> ChefReply(phrases.pantry, suggest(context, recipes).map { it.id }, null)
            context.recipe != null && context.stepIndex != null -> {
                val step = context.recipe!!.steps[context.stepIndex!!]
                val words = listOfNotNull(step.text, step.tip).joinToString(" ")
                ChefReply(phrases.currentStep(context.stepIndex!! + 1, words), emptyList(), step.timerSeconds)
            }
            else -> ChefReply(phrases.fallback, emptyList(), null)
        }
    }

    fun pickRecipe(request: GeneratorRequest, context: ChefContext, recipes: List<Recipe>): Recipe {
        val words = request.wishes.lowercase().split(Regex("\\W+")).filter { it.length > 3 }
        val safe = recipes.filter { Recommender.isSafe(it, context.preferences) }.ifEmpty { recipes }
        val inTime = safe.filter { request.maxMinutes == null || it.totalMinutes <= request.maxMinutes!! }.ifEmpty { safe }
        val ranked = if (request.usePantry) {
            PantryMatcher.match(inTime, context.pantry, LocalDate.now()).map { it.recipe }
        } else {
            Recommender.recommend(inTime, context.preferences, emptyList(), LocalDate.now()).ifEmpty { inTime }
        }
        return ranked.maxBy { recipe ->
            val haystack = (recipe.title + recipe.description + recipe.ingredients.joinToString { it.ingredient.name }).lowercase()
            words.count { it.take(5) in haystack }
        }.scaledTo(request.servings)
    }

    fun sampleDetection(catalog: Map<String, Ingredient>): List<DetectedIngredient> =
        listOf("cherry_tomatoes" to 250.0, "eggs" to 330.0, "spinach" to 200.0).mapNotNull { (id, grams) ->
            catalog[id]?.let { DetectedIngredient(id, it.name, it.emoji, grams, 0.9) }
        }

    fun sampleReview(recipe: Recipe?): DishFeedback = DishFeedback(
        summary = recipe?.description.orEmpty(),
        appearance = 84,
        color = 88,
        texture = 80,
        presentation = 76,
        improvements = recipe?.steps?.mapNotNull { it.tip }.orEmpty().take(2),
        isDemo = true,
    )

    private fun suggest(context: ChefContext, recipes: List<Recipe>) =
        PantryMatcher.match(recipes.filter { Recommender.isSafe(it, context.preferences) }, context.pantry, LocalDate.now())
            .take(3).map { it.recipe }

    /** Compares word stems, so "вместо сливок" still finds "сливки". */
    private fun mentions(text: String, ingredient: Ingredient): Boolean =
        ingredient.name.lowercase().split(' ').filter { it.length > 2 }.any { it.take(maxOf(3, it.length - 2)) in text } ||
            ingredient.id.replace('_', ' ') in text

    private companion object {
        val SALT = listOf("salt", "slan", "solen", "сол", "salz", "salé", "salad", "salat", "salgad", "sós", "sóz", "słon")
        val BURNT = listOf("burn", "pripál", "připál", "пригор", "подгор", "підгор", "przypal", "angebrannt", "brûl", "quem", "bruciat", "leég", "odéget")
        val REPLACE = listOf("substitut", "replace", "instead", "náhrad", "nahrad", "замен", "вместо", "замін", "замість", "zamien", "zastąp", "zamiast", "ersatz", "ersetz", "statt", "remplac", "sustitu", "sostitu", "substitu", "helyett")
        val COOK = listOf("what can i cook", "what can i make", "čo môžem", "co můžu", "co mohu", "что приготовить", "что можно", "що приготувати", "що можна", "co mogę", "was kann ich", "que cuisiner", "qué puedo", "cosa posso", "o que posso", "mit főz")
    }
}

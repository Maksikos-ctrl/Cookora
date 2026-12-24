package com.cookora.data.repository

import com.cookora.data.LanguageProvider
import com.cookora.data.TimerAlarms
import com.cookora.data.local.Content
import com.cookora.data.local.ContentSource
import com.cookora.data.local.CookingDao
import com.cookora.data.local.JourneyDao
import com.cookora.data.local.KitchenDao
import com.cookora.data.local.RecipeDao
import com.cookora.data.local.SessionEntity
import com.cookora.data.local.TimerEntity
import com.cookora.data.local.newId
import com.cookora.data.local.toEntity
import com.cookora.data.remote.GeneratedRecipeDto
import com.cookora.data.remote.ProductApi
import com.cookora.data.remote.ProductDto
import com.cookora.domain.logic.PantryMatcher
import com.cookora.domain.model.CookingSession
import com.cookora.domain.model.CookingTimer
import com.cookora.domain.model.DiaryEntry
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.PlannedMeal
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.ShoppingItem
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.domain.repository.ShoppingRepository
import java.io.File
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.json.Json

private fun now() = System.currentTimeMillis()

@Singleton
class RecipeRepositoryImpl @Inject constructor(
    private val source: ContentSource,
    private val dao: RecipeDao,
    private val language: LanguageProvider,
    private val json: Json,
    scope: CoroutineScope,
) : RecipeRepository {
    private val languageTag = MutableStateFlow(language.languageTag())

    internal val content: Flow<Content> = languageTag
        .map(source::load)
        .shareIn(CoroutineScope(scope.coroutineContext + Dispatchers.IO), SharingStarted.Lazily, replay = 1)

    override val recipes: Flow<List<Recipe>> = combine(content, dao.generated()) { content, generated ->
        generated.mapNotNull { row ->
            // A row written by a newer app version may not parse. Skip it instead of losing the whole list.
            runCatching { json.decodeFromString<GeneratedRecipeDto>(row.json).toDomain(row.id, content.ingredients) }.getOrNull()
        } + content.recipes
    }

    override val favoriteIds: Flow<Set<String>> = dao.favorites().map { it.toSet() }

    override fun recipe(id: String): Flow<Recipe?> = recipes.map { all -> all.firstOrNull { it.id == id } }

    override fun ingredients(): Flow<List<Ingredient>> =
        content.map { all -> all.ingredients.values.sortedBy { it.name } }

    override suspend fun toggleFavorite(id: String) = dao.toggleFavorite(id, now())

    override fun refreshLanguage() {
        languageTag.value = language.languageTag()
    }
}

@Singleton
class PantryRepositoryImpl @Inject constructor(
    private val dao: KitchenDao,
    private val products: ProductApi,
    private val recipes: RecipeRepository,
) : PantryRepository {
    override val items: Flow<List<PantryItem>> = combine(dao.pantry(), recipes.ingredients()) { rows, catalog ->
        val names = catalog.associateBy { it.id }
        rows.map { row -> row.toDomain().let { it.copy(name = names[it.ingredientId]?.name ?: it.name) } }
    }

    override suspend fun upsert(item: PantryItem) = dao.upsertPantry(listOf(item.toEntity(now())))

    override suspend fun delete(id: Long) = dao.deletePantry(id, now())

    override suspend fun consume(recipe: Recipe) {
        val before = dao.pantryNow().map { it.toDomain() }
        val after = PantryMatcher.consume(before, recipe)
        val changed = after.zip(before).filter { (new, old) -> new.grams != old.grams }.map { it.first }
        dao.upsertPantry(changed.map { it.toEntity(now()).copy(deleted = it.grams < 1) })
    }

    override suspend fun lookupBarcode(barcode: String): PantryItem? {
        val response = products.product(barcode)
        val product = response.product?.takeIf { response.status == 1 } ?: return null
        val known = matchIngredient(product)?.let { id -> recipes.ingredients().first().firstOrNull { it.id == id } }
        val name = known?.name ?: product.name.takeIf { it.isNotBlank() } ?: return null
        val grams = product.quantity?.content?.toDoubleOrNull() ?: known?.packGrams ?: 0.0
        return PantryItem(ingredientId = known?.id, name = name, emoji = known?.emoji ?: "🛒", grams = grams)
    }

    companion object {
        /** Open Food Facts categories, from specific to general. */
        private val CATEGORIES = listOf(
            "en:parmigiano-reggiano" to "parmesan", "en:feta" to "feta", "en:bryndza" to "bryndza",
            "en:cream-cheeses" to "cream_cheese", "en:sour-creams" to "sour_cream", "en:noodles" to "noodles",
            "en:pastas" to "pasta", "en:rices" to "rice", "en:soy-sauces" to "soy_sauce", "en:sesame-oils" to "sesame_oil",
            "en:olive-oils" to "olive_oil", "en:honeys" to "honey", "en:butters" to "butter", "en:creams" to "cream",
            "en:yogurts" to "yogurt", "en:milks" to "milk", "en:eggs" to "eggs", "en:flours" to "flour",
            "en:sugars" to "sugar", "en:tomato-pastes" to "tomato_paste", "en:olives" to "olives",
            "en:red-lentils" to "red_lentils", "en:tofu" to "tofu", "en:bacon" to "bacon", "en:salmons" to "salmon",
            "en:chicken-breasts" to "chicken_breast", "en:rolled-oats" to "oats", "en:potatoes" to "potatoes",
        )

        internal fun matchIngredient(product: ProductDto): String? =
            CATEGORIES.firstOrNull { (tag, _) -> tag in product.categories }?.second
    }
}

@Singleton
class ShoppingRepositoryImpl @Inject constructor(
    private val dao: KitchenDao,
    recipes: RecipeRepository,
) : ShoppingRepository {
    override val items: Flow<List<ShoppingItem>> = combine(dao.shopping(), recipes.ingredients()) { rows, catalog ->
        val names = catalog.associateBy { it.id }
        rows.map { row -> row.toDomain().let { it.copy(name = names[it.ingredientId]?.name ?: it.name) } }
    }

    override suspend fun add(items: List<ShoppingItem>) = dao.upsertShopping(items.map { it.toEntity(now()) })

    override suspend fun setChecked(id: Long, checked: Boolean) = dao.setChecked(id, checked, now())

    override suspend fun delete(id: Long) = dao.deleteShopping(id, now())

    override suspend fun moveCheckedToPantry(): Int = dao.moveCheckedToPantry(now())
}

@Singleton
class CookingRepositoryImpl @Inject constructor(
    private val dao: CookingDao,
    private val alarms: TimerAlarms,
) : CookingRepository {
    override val session: Flow<CookingSession?> = dao.session().map { it?.toDomain() }

    override val timers: Flow<List<CookingTimer>> = dao.timers().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveSession(session: CookingSession?) {
        if (session == null) return dao.clearSession()
        dao.upsertSession(
            SessionEntity(
                recipeId = session.recipeId,
                servings = session.servings,
                stepIndex = session.stepIndex,
                startedAt = session.startedAt.toEpochMilli(),
            ),
        )
    }

    override suspend fun startTimer(label: String, seconds: Int) =
        run(TimerEntity(now().coerceAtLeast(1), label, seconds, now() + seconds * 1000L, null))

    override suspend fun pauseTimer(id: Long) {
        val timer = dao.timer(id) ?: return
        dao.upsertTimer(timer.copy(endsAt = null, remainingSeconds = timer.toDomain().secondsLeft(Instant.now())))
        alarms.cancel(id)
    }

    override suspend fun resumeTimer(id: Long) {
        val timer = dao.timer(id) ?: return
        val left = timer.remainingSeconds ?: return
        run(timer.copy(endsAt = now() + left * 1000L, remainingSeconds = null))
    }

    override suspend fun cancelTimer(id: Long) {
        dao.deleteTimer(id)
        alarms.cancel(id)
    }

    /** Alarms do not survive a reboot, so running timers are scheduled again afterwards. */
    suspend fun rescheduleTimers() = dao.timersNow().map { it.toDomain() }.filter { it.isRunning }.forEach(alarms::schedule)

    private suspend fun run(timer: TimerEntity) {
        dao.upsertTimer(timer)
        alarms.schedule(timer.toDomain())
    }
}

@Singleton
class JourneyRepositoryImpl @Inject constructor(private val dao: JourneyDao) : JourneyRepository {
    override val diary: Flow<List<DiaryEntry>> = dao.diary().map { rows -> rows.map { it.toDomain() } }

    override suspend fun add(entry: DiaryEntry): Long {
        val row = entry.copy(id = if (entry.id == 0L) newId() else entry.id).toEntity(now())
        dao.upsertDiary(listOf(row))
        return row.id
    }

    override suspend fun delete(id: Long) {
        val row = dao.entry(id) ?: return
        row.photoPath?.let { File(it).delete() }
        dao.upsertDiary(listOf(row.copy(photoPath = null, note = "", deleted = true, updatedAt = now())))
    }

    override fun plan(from: LocalDate, to: LocalDate): Flow<List<PlannedMeal>> =
        dao.plan(from.toEpochDay(), to.toEpochDay()).map { rows -> rows.map { it.toDomain() } }

    override suspend fun setMeal(meal: PlannedMeal) = dao.upsertPlan(listOf(meal.toEntity(now())))

    override suspend fun removeMeal(date: LocalDate, slot: MealSlot) = dao.deleteMeal(date.toEpochDay(), slot, now())
}

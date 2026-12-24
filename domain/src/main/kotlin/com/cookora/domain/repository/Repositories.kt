package com.cookora.domain.repository

import com.cookora.domain.model.Account
import com.cookora.domain.model.ChatMessage
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.CookingSession
import com.cookora.domain.model.CookingTimer
import com.cookora.domain.model.DetectedIngredient
import com.cookora.domain.model.DiaryEntry
import com.cookora.domain.model.DishFeedback
import com.cookora.domain.model.GeneratorRequest
import com.cookora.domain.model.GeoPoint
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.PlannedMeal
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RouteInfo
import com.cookora.domain.model.ShoppingItem
import com.cookora.domain.model.Store
import com.cookora.domain.model.UserPreferences
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface PreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun update(transform: (UserPreferences) -> UserPreferences)
    suspend fun clear()
}

interface RecipeRepository {
    val recipes: Flow<List<Recipe>>
    val favoriteIds: Flow<Set<String>>
    fun recipe(id: String): Flow<Recipe?>
    fun ingredients(): Flow<List<Ingredient>>
    suspend fun toggleFavorite(id: String)
    /** Reload localized content after the app language changed. */
    fun refreshLanguage()
}

interface PantryRepository {
    val items: Flow<List<PantryItem>>
    suspend fun upsert(item: PantryItem)
    suspend fun delete(id: Long)
    /** Subtract cooked ingredients, using items that expire first. */
    suspend fun consume(recipe: Recipe)
    suspend fun lookupBarcode(barcode: String): PantryItem?
}

interface ShoppingRepository {
    val items: Flow<List<ShoppingItem>>
    suspend fun add(items: List<ShoppingItem>)
    suspend fun setChecked(id: Long, checked: Boolean)
    suspend fun delete(id: Long)
    /** Move everything that is ticked off into the pantry. */
    suspend fun moveCheckedToPantry(): Int
}

interface CookingRepository {
    val session: Flow<CookingSession?>
    val timers: Flow<List<CookingTimer>>
    suspend fun saveSession(session: CookingSession?)
    suspend fun startTimer(label: String, seconds: Int)
    suspend fun pauseTimer(id: Long)
    suspend fun resumeTimer(id: Long)
    suspend fun cancelTimer(id: Long)
}

interface JourneyRepository {
    val diary: Flow<List<DiaryEntry>>
    suspend fun add(entry: DiaryEntry): Long
    suspend fun delete(id: Long)
    fun plan(from: LocalDate, to: LocalDate): Flow<List<PlannedMeal>>
    suspend fun setMeal(meal: PlannedMeal)
    suspend fun removeMeal(date: LocalDate, slot: MealSlot)
}

interface ChefRepository {
    /** True when no backend is configured and answers come from the on-device demo chef. */
    val isDemo: Boolean
    val history: Flow<List<ChatMessage>>
    /** Emits the growing answer text, then stores the finished message. */
    fun ask(question: String, image: File?, context: ChefContext): Flow<String>
    suspend fun clearHistory()
    suspend fun generateRecipe(request: GeneratorRequest, context: ChefContext): Recipe
    suspend fun detectIngredients(image: File, languageTag: String): List<DetectedIngredient>
    suspend fun reviewDish(image: File, recipe: Recipe?, languageTag: String): DishFeedback
}

interface StoreRepository {
    val isDemo: Boolean
    suspend fun nearby(location: GeoPoint, languageTag: String): List<Store>
    suspend fun route(from: GeoPoint, to: Store): RouteInfo?
}

interface AuthRepository {
    /** False when Firebase is not configured; only guest mode is available then. */
    val isConfigured: Boolean
    val account: StateFlow<Account?>
    suspend fun signIn(email: String, password: String)
    suspend fun signUp(email: String, password: String)
    suspend fun signOut()
    suspend fun idToken(): String?
    /** Deletes remote data, the remote account and all local data. */
    suspend fun deleteAccount()
}

interface SyncRepository {
    suspend fun sync(): Boolean
}

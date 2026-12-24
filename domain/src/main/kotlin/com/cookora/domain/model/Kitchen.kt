package com.cookora.domain.model

import java.time.Instant
import java.time.LocalDate

data class PantryItem(
    val id: Long = 0,
    val ingredientId: String?,
    val name: String,
    val emoji: String,
    val grams: Double,
    val expiresOn: LocalDate? = null,
) {
    fun daysLeft(today: LocalDate): Long? = expiresOn?.let { it.toEpochDay() - today.toEpochDay() }
}

data class ShoppingItem(
    val id: Long = 0,
    val ingredientId: String?,
    val name: String,
    val emoji: String,
    val category: IngredientCategory,
    val grams: Double,
    val estimatedPriceEur: Double?,
    val checked: Boolean = false,
)

data class CookingTimer(
    val id: Long = 0,
    val label: String,
    val durationSeconds: Int,
    /** Set while running. */
    val endsAt: Instant?,
    /** Set while paused. */
    val remainingSeconds: Int?,
) {
    val isRunning: Boolean get() = endsAt != null

    fun secondsLeft(now: Instant): Int = when {
        endsAt != null -> ((endsAt.toEpochMilli() - now.toEpochMilli() + 999) / 1000).toInt().coerceAtLeast(0)
        else -> remainingSeconds ?: durationSeconds
    }
}

data class CookingSession(
    val recipeId: String,
    val servings: Int,
    val stepIndex: Int,
    val startedAt: Instant,
)

data class DiaryEntry(
    val id: Long = 0,
    val recipeId: String,
    val recipeTitle: String,
    val cookedAt: Instant,
    val rating: Int,
    val note: String = "",
    val photoPath: String? = null,
    val costEur: Double = 0.0,
    val servings: Int = 1,
    val kcalPerServing: Int = 0,
    val minutes: Int = 0,
    val cuisine: Cuisine = Cuisine.OTHER,
)

enum class MealSlot { BREAKFAST, LUNCH, DINNER }

data class PlannedMeal(
    val date: LocalDate,
    val slot: MealSlot,
    val recipeId: String,
    val servings: Int,
)

enum class ChatRole { USER, CHEF }

data class ChatMessage(
    val id: Long = 0,
    val role: ChatRole,
    val text: String,
    val imagePath: String? = null,
    val recipeIds: List<String> = emptyList(),
    val timerSeconds: Int? = null,
    val isDemo: Boolean = false,
    val createdAt: Instant = Instant.EPOCH,
)

/** What the chef knows about the moment the question was asked. */
data class ChefContext(
    val recipe: Recipe? = null,
    val stepIndex: Int? = null,
    val pantry: List<PantryItem> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val languageTag: String = "en",
)

data class DetectedIngredient(
    val ingredientId: String?,
    val name: String,
    val emoji: String,
    val estimatedGrams: Double,
    val confidence: Double,
)

data class DishFeedback(
    val summary: String,
    val appearance: Int,
    val color: Int,
    val texture: Int,
    val presentation: Int,
    val improvements: List<String>,
    val isDemo: Boolean,
) {
    val overall: Int get() = (appearance + color + texture + presentation) / 4
}

data class GeneratorRequest(
    val wishes: String,
    val maxMinutes: Int?,
    val maxBudgetEur: Double?,
    val usePantry: Boolean,
    val servings: Int,
)

data class Store(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int,
    val rating: Double?,
    val openNow: Boolean?,
    val hoursToday: String?,
    /** Relative price level of the chain; 1.0 is average. Null when nothing is known. */
    val priceLevel: Double?,
    val isDemo: Boolean,
) {
    fun estimatedBasket(basketEur: Double): Double? = priceLevel?.let { it * basketEur }
}

data class GeoPoint(val latitude: Double, val longitude: Double)

data class RouteInfo(val distanceMeters: Int, val durationSeconds: Int, val polyline: List<GeoPoint>)

data class Account(val id: String, val email: String?, val isGuest: Boolean)

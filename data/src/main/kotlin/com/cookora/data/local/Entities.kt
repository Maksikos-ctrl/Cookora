package com.cookora.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cookora.domain.model.ChatMessage
import com.cookora.domain.model.ChatRole
import com.cookora.domain.model.CookingSession
import com.cookora.domain.model.CookingTimer
import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.DiaryEntry
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.PlannedMeal
import com.cookora.domain.model.ShoppingItem
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * Rows that are synced between devices. Deleted rows stay as tombstones so that
 * another device does not bring them back; the newest [updatedAt] wins.
 */
interface SyncRow {
    val syncKey: String
    val updatedAt: Long
    val deleted: Boolean
}

/** Random ids stay unique across devices, unlike auto-increment ones. */
fun newId(): Long = Random.nextLong(1, Long.MAX_VALUE)

private fun Long.orNew() = if (this == 0L) newId() else this

@Serializable
@Entity(tableName = "pantry")
data class PantryEntity(
    @PrimaryKey val id: Long,
    val ingredientId: String?,
    val name: String,
    val emoji: String,
    val grams: Double,
    val expiresOn: Long?,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = id.toString()

    fun toDomain() = PantryItem(id, ingredientId, name, emoji, grams, expiresOn?.let(LocalDate::ofEpochDay))
}

fun PantryItem.toEntity(now: Long) =
    PantryEntity(id.orNew(), ingredientId, name, emoji, grams, expiresOn?.toEpochDay(), now)

@Serializable
@Entity(tableName = "shopping")
data class ShoppingEntity(
    @PrimaryKey val id: Long,
    val ingredientId: String?,
    val name: String,
    val emoji: String,
    val category: IngredientCategory,
    val grams: Double,
    val estimatedPriceEur: Double?,
    val checked: Boolean,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = id.toString()

    fun toDomain() = ShoppingItem(id, ingredientId, name, emoji, category, grams, estimatedPriceEur, checked)
}

fun ShoppingItem.toEntity(now: Long) =
    ShoppingEntity(id.orNew(), ingredientId, name, emoji, category, grams, estimatedPriceEur, checked, now)

@Serializable
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val recipeId: String,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = recipeId
}

@Serializable
@Entity(tableName = "generated_recipes")
data class GeneratedRecipeEntity(
    @PrimaryKey val id: String,
    val json: String,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = id
}

@Serializable
@Entity(tableName = "diary")
data class DiaryEntity(
    @PrimaryKey val id: Long,
    val recipeId: String,
    val recipeTitle: String,
    val cookedAt: Long,
    val rating: Int,
    val note: String,
    /** File on this device. Photos are not uploaded, so the path is cleared before syncing. */
    val photoPath: String?,
    val costEur: Double,
    val servings: Int,
    val kcalPerServing: Int,
    val minutes: Int,
    val cuisine: Cuisine,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = id.toString()

    fun toDomain() = DiaryEntry(
        id, recipeId, recipeTitle, Instant.ofEpochMilli(cookedAt), rating, note, photoPath, costEur, servings,
        kcalPerServing, minutes, cuisine,
    )
}

fun DiaryEntry.toEntity(now: Long) = DiaryEntity(
    id.orNew(), recipeId, recipeTitle, cookedAt.toEpochMilli(), rating, note, photoPath, costEur, servings,
    kcalPerServing, minutes, cuisine, now,
)

@Serializable
@Entity(tableName = "meal_plan", primaryKeys = ["date", "slot"])
data class PlannedMealEntity(
    val date: Long,
    val slot: MealSlot,
    val recipeId: String,
    val servings: Int,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRow {
    override val syncKey get() = "$date-$slot"

    fun toDomain() = PlannedMeal(LocalDate.ofEpochDay(date), slot, recipeId, servings)
}

fun PlannedMeal.toEntity(now: Long) = PlannedMealEntity(date.toEpochDay(), slot, recipeId, servings, now)

@Entity(tableName = "timers")
data class TimerEntity(
    @PrimaryKey val id: Long,
    val label: String,
    val durationSeconds: Int,
    val endsAt: Long?,
    val remainingSeconds: Int?,
) {
    fun toDomain() = CookingTimer(id, label, durationSeconds, endsAt?.let(Instant::ofEpochMilli), remainingSeconds)
}

@Entity(tableName = "cooking_session")
data class SessionEntity(
    @PrimaryKey val key: Int = 0,
    val recipeId: String,
    val servings: Int,
    val stepIndex: Int,
    val startedAt: Long,
) {
    fun toDomain() = CookingSession(recipeId, servings, stepIndex, Instant.ofEpochMilli(startedAt))
}

@Entity(tableName = "chat")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: ChatRole,
    val text: String,
    val imagePath: String?,
    val recipeIds: String,
    val timerSeconds: Int?,
    val isDemo: Boolean,
    val createdAt: Long,
) {
    fun toDomain() = ChatMessage(
        id, role, text, imagePath, recipeIds.split(',').filter(String::isNotEmpty), timerSeconds, isDemo,
        Instant.ofEpochMilli(createdAt),
    )
}

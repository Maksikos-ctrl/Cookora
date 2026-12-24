package com.cookora.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.cookora.domain.model.MealSlot
import kotlinx.coroutines.flow.Flow

@Dao
interface KitchenDao {
    @Query("SELECT * FROM pantry WHERE deleted = 0 ORDER BY expiresOn IS NULL, expiresOn, name")
    fun pantry(): Flow<List<PantryEntity>>

    @Query("SELECT * FROM pantry WHERE deleted = 0")
    suspend fun pantryNow(): List<PantryEntity>

    @Upsert
    suspend fun upsertPantry(items: List<PantryEntity>)

    @Query("UPDATE pantry SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deletePantry(id: Long, now: Long)

    @Query("SELECT * FROM shopping WHERE deleted = 0 ORDER BY category, name")
    fun shopping(): Flow<List<ShoppingEntity>>

    @Query("SELECT * FROM shopping WHERE deleted = 0 AND checked = 1")
    suspend fun checkedShopping(): List<ShoppingEntity>

    @Upsert
    suspend fun upsertShopping(items: List<ShoppingEntity>)

    @Query("UPDATE shopping SET checked = :checked, updatedAt = :now WHERE id = :id")
    suspend fun setChecked(id: Long, checked: Boolean, now: Long)

    @Query("UPDATE shopping SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteShopping(id: Long, now: Long)

    @Transaction
    suspend fun moveCheckedToPantry(now: Long): Int {
        val bought = checkedShopping()
        upsertPantry(bought.map { PantryEntity(newId(), it.ingredientId, it.name, it.emoji, it.grams, null, now) })
        upsertShopping(bought.map { it.copy(deleted = true, updatedAt = now) })
        return bought.size
    }
}

@Dao
interface RecipeDao {
    @Query("SELECT recipeId FROM favorites WHERE deleted = 0")
    fun favorites(): Flow<List<String>>

    @Query("SELECT * FROM favorites WHERE recipeId = :id")
    suspend fun favorite(id: String): FavoriteEntity?

    @Upsert
    suspend fun upsertFavorites(items: List<FavoriteEntity>)

    @Transaction
    suspend fun toggleFavorite(id: String, now: Long) {
        val isFavorite = favorite(id)?.deleted == false
        upsertFavorites(listOf(FavoriteEntity(id, now, deleted = isFavorite)))
    }

    @Query("SELECT * FROM generated_recipes WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun generated(): Flow<List<GeneratedRecipeEntity>>

    @Upsert
    suspend fun upsertGenerated(items: List<GeneratedRecipeEntity>)
}

@Dao
interface CookingDao {
    @Query("SELECT * FROM cooking_session LIMIT 1")
    fun session(): Flow<SessionEntity?>

    @Upsert
    suspend fun upsertSession(session: SessionEntity)

    @Query("DELETE FROM cooking_session")
    suspend fun clearSession()

    @Query("SELECT * FROM timers ORDER BY id")
    fun timers(): Flow<List<TimerEntity>>

    @Query("SELECT * FROM timers")
    suspend fun timersNow(): List<TimerEntity>

    @Query("SELECT * FROM timers WHERE id = :id")
    suspend fun timer(id: Long): TimerEntity?

    @Upsert
    suspend fun upsertTimer(timer: TimerEntity)

    @Query("DELETE FROM timers WHERE id = :id")
    suspend fun deleteTimer(id: Long)
}

@Dao
interface JourneyDao {
    @Query("SELECT * FROM diary WHERE deleted = 0 ORDER BY cookedAt DESC")
    fun diary(): Flow<List<DiaryEntity>>

    @Query("SELECT * FROM diary WHERE id = :id")
    suspend fun entry(id: Long): DiaryEntity?

    @Upsert
    suspend fun upsertDiary(items: List<DiaryEntity>)

    @Query("SELECT * FROM meal_plan WHERE deleted = 0 AND date BETWEEN :from AND :to ORDER BY date")
    fun plan(from: Long, to: Long): Flow<List<PlannedMealEntity>>

    @Upsert
    suspend fun upsertPlan(items: List<PlannedMealEntity>)

    @Query("UPDATE meal_plan SET deleted = 1, updatedAt = :now WHERE date = :date AND slot = :slot")
    suspend fun deleteMeal(date: Long, slot: MealSlot, now: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat ORDER BY id")
    fun history(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM (SELECT * FROM chat ORDER BY id DESC LIMIT :limit) ORDER BY id")
    suspend fun latest(limit: Int): List<ChatEntity>

    @Insert
    suspend fun insert(message: ChatEntity)

    @Query("DELETE FROM chat")
    suspend fun clear()
}

/** Reads every synced row, tombstones included. */
@Dao
interface SyncDao {
    @Query("SELECT * FROM pantry") suspend fun pantry(): List<PantryEntity>
    @Query("SELECT * FROM shopping") suspend fun shopping(): List<ShoppingEntity>
    @Query("SELECT * FROM favorites") suspend fun favorites(): List<FavoriteEntity>
    @Query("SELECT * FROM generated_recipes") suspend fun generated(): List<GeneratedRecipeEntity>
    @Query("SELECT * FROM diary") suspend fun diary(): List<DiaryEntity>
    @Query("SELECT * FROM meal_plan") suspend fun plan(): List<PlannedMealEntity>
}

@Database(
    entities = [
        PantryEntity::class, ShoppingEntity::class, FavoriteEntity::class, GeneratedRecipeEntity::class,
        DiaryEntity::class, PlannedMealEntity::class, TimerEntity::class, SessionEntity::class, ChatEntity::class,
    ],
    version = 1,
)
abstract class CookoraDatabase : RoomDatabase() {
    abstract fun kitchen(): KitchenDao
    abstract fun recipes(): RecipeDao
    abstract fun cooking(): CookingDao
    abstract fun journey(): JourneyDao
    abstract fun chat(): ChatDao
    abstract fun sync(): SyncDao
}

package com.cookora.data.remote

import com.cookora.data.local.DiaryEntity
import com.cookora.data.local.FavoriteEntity
import com.cookora.data.local.GeneratedRecipeEntity
import com.cookora.data.local.PantryEntity
import com.cookora.data.local.PlannedMealEntity
import com.cookora.data.local.ShoppingEntity
import com.cookora.data.local.SyncRow
import kotlinx.serialization.Serializable

@Serializable
data class KitchenSnapshot(
    val pantry: List<PantryEntity> = emptyList(),
    val shopping: List<ShoppingEntity> = emptyList(),
    val favorites: List<FavoriteEntity> = emptyList(),
    val generated: List<GeneratedRecipeEntity> = emptyList(),
    val diary: List<DiaryEntity> = emptyList(),
    val plan: List<PlannedMealEntity> = emptyList(),
) {
    fun mergedWith(remote: KitchenSnapshot, tombstonesSince: Long) = KitchenSnapshot(
        pantry = merge(pantry, remote.pantry, tombstonesSince),
        shopping = merge(shopping, remote.shopping, tombstonesSince),
        favorites = merge(favorites, remote.favorites, tombstonesSince),
        generated = merge(generated, remote.generated, tombstonesSince),
        diary = merge(diary, remote.diary, tombstonesSince) { local, winner ->
            // Photos stay on the device that took them.
            if (winner.photoPath == null) winner.copy(photoPath = local.photoPath) else winner
        },
        plan = merge(plan, remote.plan, tombstonesSince),
    )

    fun forUpload() = copy(diary = diary.map { it.copy(photoPath = null) })
}

/** Per row, the newest change wins. Tombstones older than [tombstonesSince] are dropped. */
internal fun <T : SyncRow> merge(
    local: List<T>,
    remote: List<T>,
    tombstonesSince: Long,
    keepLocal: (local: T, winner: T) -> T = { _, winner -> winner },
): List<T> {
    val mine = local.associateBy { it.syncKey }
    val theirs = remote.associateBy { it.syncKey }
    return (mine.keys + theirs.keys).mapNotNull { key ->
        val a = mine[key]
        val b = theirs[key]
        val winner = if (a != null && (b == null || a.updatedAt >= b.updatedAt)) a else b!!
        val row = if (a != null) keepLocal(a, winner) else winner
        row.takeUnless { it.deleted && it.updatedAt < tombstonesSince }
    }
}

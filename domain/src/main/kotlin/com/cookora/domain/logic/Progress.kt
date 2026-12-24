package com.cookora.domain.logic

import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.DiaryEntry
import java.time.LocalDate
import java.time.ZoneId

enum class ChefLevel(val minXp: Int) {
    KITCHEN_BEGINNER(0), HOME_COOK(150), LINE_COOK(400), SOUS_CHEF(900), HEAD_CHEF(1800), LEGENDARY_CHEF(3500);

    val next: ChefLevel? get() = entries.getOrNull(ordinal + 1)
}

enum class Achievement { FIRST_DISH, PHOTOGRAPHER, FIVE_DISHES, WORLD_TRAVELER, STREAK_3, STREAK_7, PERFECTIONIST, THRIFTY }

enum class DailyQuest { COOK_TODAY, ADD_PHOTO, NEW_RECIPE }

data class Progress(
    val xp: Int,
    val level: ChefLevel,
    val levelFraction: Float,
    val streakDays: Int,
    val achievements: Set<Achievement>,
    val questsDone: Set<DailyQuest>,
    val dishes: Int,
    val totalCostEur: Double,
    val totalMinutes: Int,
    val averageRating: Double,
    val cuisines: Map<Cuisine, Int>,
)

/** Progress is derived from the diary, so it can never drift from what was actually cooked. */
object ProgressCalculator {
    private const val XP_DISH = 50
    private const val XP_PHOTO = 20
    private const val XP_NEW_RECIPE = 30
    private const val XP_ACHIEVEMENT = 40

    fun calculate(diary: List<DiaryEntry>, today: LocalDate, zone: ZoneId): Progress {
        val sorted = diary.sortedBy { it.cookedAt }
        val days = sorted.map { it.cookedAt.atZone(zone).toLocalDate() }
        val firstTime = mutableSetOf<String>()
        val newEntries = sorted.filter { firstTime.add(it.recipeId) }
        val achievements = achievements(sorted, longestStreak(days.toSortedSet().toList()))
        val xp = sorted.size * XP_DISH +
            sorted.count { it.photoPath != null } * XP_PHOTO +
            newEntries.size * XP_NEW_RECIPE +
            achievements.size * XP_ACHIEVEMENT
        val level = ChefLevel.entries.last { xp >= it.minXp }
        val fraction = level.next?.let { (xp - level.minXp).toFloat() / (it.minXp - level.minXp) } ?: 1f
        val todayEntries = sorted.filterIndexed { i, _ -> days[i] == today }
        return Progress(
            xp = xp,
            level = level,
            levelFraction = fraction,
            streakDays = currentStreak(days.toSet(), today),
            achievements = achievements,
            questsDone = buildSet {
                if (todayEntries.isNotEmpty()) add(DailyQuest.COOK_TODAY)
                if (todayEntries.any { it.photoPath != null }) add(DailyQuest.ADD_PHOTO)
                if (todayEntries.any { it in newEntries }) add(DailyQuest.NEW_RECIPE)
            },
            dishes = sorted.size,
            totalCostEur = sorted.sumOf { it.costEur },
            totalMinutes = sorted.sumOf { it.minutes },
            averageRating = sorted.filter { it.rating > 0 }.map { it.rating }.average().takeUnless { it.isNaN() } ?: 0.0,
            cuisines = sorted.groupingBy { it.cuisine }.eachCount(),
        )
    }

    /** Not having cooked yet today does not break a streak that was alive yesterday. */
    private fun currentStreak(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minusDays(1)
        var streak = 0
        while (day in days) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    private fun longestStreak(days: List<LocalDate>): Int {
        var best = 0
        var run = 0
        days.forEachIndexed { i, day ->
            run = if (i > 0 && days[i - 1].plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
        }
        return best
    }

    private fun achievements(diary: List<DiaryEntry>, longestStreak: Int) = buildSet {
        if (diary.isNotEmpty()) add(Achievement.FIRST_DISH)
        if (diary.count { it.photoPath != null } >= 3) add(Achievement.PHOTOGRAPHER)
        if (diary.size >= 5) add(Achievement.FIVE_DISHES)
        if (diary.map { it.cuisine }.distinct().size >= 4) add(Achievement.WORLD_TRAVELER)
        if (longestStreak >= 3) add(Achievement.STREAK_3)
        if (longestStreak >= 7) add(Achievement.STREAK_7)
        if (diary.count { it.rating == 5 } >= 3) add(Achievement.PERFECTIONIST)
        if (diary.count { it.costEur > 0 && it.costEur / it.servings.coerceAtLeast(1) < 1.5 } >= 3) add(Achievement.THRIFTY)
    }
}

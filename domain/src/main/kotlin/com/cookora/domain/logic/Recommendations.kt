package com.cookora.domain.logic

import com.cookora.domain.model.CookingSkill
import com.cookora.domain.model.Difficulty
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.NutritionGoal
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.PlannedMeal
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.model.UserPreferences
import java.time.LocalDate

data class RecipeFilter(
    val query: String = "",
    val categories: Set<RecipeCategory> = emptySet(),
    val maxMinutes: Int? = null,
    val maxCostPerServingEur: Double? = null,
    val favoritesOnly: Boolean = false,
    val hideAllergens: Boolean = true,
)

object Recommender {
    /** Allergens are a hard filter: a recipe that contains one is never recommended. */
    fun isSafe(recipe: Recipe, preferences: UserPreferences): Boolean =
        recipe.allergens.none { it in preferences.allergens }

    fun recommend(
        recipes: List<Recipe>,
        preferences: UserPreferences,
        pantry: List<PantryItem>,
        today: LocalDate,
    ): List<Recipe> {
        val matches = PantryMatcher.match(recipes, pantry, today).associateBy { it.recipe.id }
        return recipes.filter { isSafe(it, preferences) }
            .sortedByDescending { score(it, preferences, matches.getValue(it.id)) }
    }

    fun filter(
        recipes: List<Recipe>,
        filter: RecipeFilter,
        favorites: Set<String>,
        preferences: UserPreferences,
    ): List<Recipe> {
        val query = filter.query.trim()
        return recipes.filter { recipe ->
            (query.isEmpty() || recipe.title.contains(query, true) || recipe.description.contains(query, true) ||
                recipe.ingredients.any { it.ingredient.name.contains(query, true) }) &&
                recipe.categories.containsAll(filter.categories) &&
                (filter.maxMinutes == null || recipe.totalMinutes <= filter.maxMinutes) &&
                (filter.maxCostPerServingEur == null ||
                    BudgetCalculator.estimate(recipe, emptyList(), preferences.country).perServing <= filter.maxCostPerServingEur) &&
                (!filter.favoritesOnly || recipe.id in favorites) &&
                (!filter.hideAllergens || isSafe(recipe, preferences))
        }
    }

    private fun score(recipe: Recipe, preferences: UserPreferences, match: RecipeMatch): Double {
        val nutrition = recipe.nutritionPerServing
        val goal = when (preferences.goal) {
            NutritionGoal.GAIN_MUSCLE -> nutrition.protein / 15
            NutritionGoal.LOSE_WEIGHT -> (800 - nutrition.kcal) / 200
            NutritionGoal.SAVE_MONEY ->
                3 - BudgetCalculator.estimate(recipe, emptyList(), preferences.country).perServing
            NutritionGoal.BALANCED -> if (nutrition.kcal in 350.0..750.0) 1.0 else 0.0
        }
        val cuisine = if (recipe.cuisine in preferences.cuisines) 1.5 else 0.0
        val skill = if (preferences.skill == CookingSkill.BEGINNER && recipe.difficulty != Difficulty.EASY) -1.0 else 0.0
        val equipment = if (preferences.equipment.containsAll(recipe.equipment)) 0.0 else -2.0
        val pantry = match.ratio * 2 + if (match.usesExpiring) 1.0 else 0.0
        return goal + cuisine + skill + equipment + pantry
    }
}

object MealPlanner {
    /**
     * Fills a week, avoiding repeats until every suitable recipe has been used. Each meal gets an equal share of
     * what is left of the budget. When nothing fits into the share, the cheapest dish is taken.
     */
    fun generate(
        start: LocalDate,
        recipes: List<Recipe>,
        preferences: UserPreferences,
        pantry: List<PantryItem>,
        days: Int = 7,
    ): List<PlannedMeal> {
        val ranked = Recommender.recommend(recipes, preferences, pantry, start)
        val costs = ranked.associate { recipe ->
            recipe.id to BudgetCalculator.estimate(recipe, emptyList(), preferences.country).perServing * preferences.servings
        }
        val used = mutableMapOf<String, Int>()
        var budget = preferences.weeklyBudgetEur * days / 7
        var mealsLeft = days * MealSlot.entries.count { slot -> ranked.any { RecipeCategory.valueOf(slot.name) in it.categories } }
        return (0 until days).flatMap { day ->
            MealSlot.entries.mapNotNull { slot ->
                val category = RecipeCategory.valueOf(slot.name)
                val suitable = ranked.filter { category in it.categories }
                if (suitable.isEmpty()) return@mapNotNull null
                val share = budget / mealsLeft--
                val pick = suitable.filter { costs.getValue(it.id) <= share }.minByOrNull { used[it.id] ?: 0 }
                    ?: suitable.minBy { costs.getValue(it.id) }
                budget -= costs.getValue(pick.id)
                used.merge(pick.id, 1, Int::plus)
                PlannedMeal(start.plusDays(day.toLong()), slot, pick.id, preferences.servings)
            }
        }
    }
}

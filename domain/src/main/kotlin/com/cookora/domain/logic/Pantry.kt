package com.cookora.domain.logic

import com.cookora.domain.model.Country
import com.cookora.domain.model.MeasureUnit
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeIngredient
import com.cookora.domain.model.ShoppingItem
import java.time.LocalDate

data class RecipeMatch(val recipe: Recipe, val available: Int, val total: Int, val usesExpiring: Boolean) {
    val ratio: Double get() = if (total == 0) 0.0 else available.toDouble() / total
}

object PantryMatcher {
    private const val EXPIRING_SOON_DAYS = 3

    fun stock(pantry: List<PantryItem>): Map<String, Double> =
        pantry.filter { it.ingredientId != null }.groupBy { it.ingredientId!! }.mapValues { (_, v) -> v.sumOf { it.grams } }

    /** What is still needed, in grams, after using up the pantry. */
    fun missing(recipe: Recipe, pantry: List<PantryItem>): List<RecipeIngredient> {
        val stock = stock(pantry)
        return recipe.ingredients.mapNotNull { item ->
            val lack = item.grams - (stock[item.ingredient.id] ?: 0.0)
            if (lack <= 0.01) null else item.copy(amount = lack, unit = MeasureUnit.GRAM)
        }
    }

    fun match(recipes: List<Recipe>, pantry: List<PantryItem>, today: LocalDate): List<RecipeMatch> {
        val stock = stock(pantry)
        val expiring = pantry.filter { (it.daysLeft(today) ?: Long.MAX_VALUE) in 0..EXPIRING_SOON_DAYS }
            .mapNotNullTo(mutableSetOf()) { it.ingredientId }
        return recipes.map { recipe ->
            RecipeMatch(
                recipe = recipe,
                available = recipe.ingredients.count { (stock[it.ingredient.id] ?: 0.0) >= it.grams - 0.01 },
                total = recipe.ingredients.size,
                usesExpiring = recipe.ingredients.any { it.ingredient.id in expiring },
            )
        }.sortedWith(compareByDescending<RecipeMatch> { it.ratio }.thenByDescending { it.usesExpiring })
    }

    /** Uses items that expire first. Emptied items come back with zero grams. */
    fun consume(pantry: List<PantryItem>, recipe: Recipe): List<PantryItem> {
        val remaining = pantry.associateBy { it.id }.toMutableMap()
        recipe.ingredients.forEach { need ->
            var grams = need.grams
            pantry.filter { it.ingredientId == need.ingredient.id }
                .sortedBy { it.expiresOn ?: LocalDate.MAX }
                .forEach { item ->
                    val current = remaining.getValue(item.id)
                    val used = minOf(grams, current.grams)
                    remaining[item.id] = current.copy(grams = current.grams - used)
                    grams -= used
                }
        }
        return pantry.map { remaining.getValue(it.id) }
    }
}

object ShoppingListBuilder {
    /**
     * Merges several recipes into one list. Needs are summed before the pantry and the
     * existing list are subtracted, so nothing is counted as available twice.
     */
    fun build(
        recipes: List<Recipe>,
        pantry: List<PantryItem>,
        existing: List<ShoppingItem>,
        country: Country,
    ): List<ShoppingItem> {
        val stock = PantryMatcher.stock(pantry)
        val listed = existing.filter { it.ingredientId != null }
            .groupBy { it.ingredientId!! }.mapValues { (_, v) -> v.sumOf { it.grams } }
        return recipes.flatMap { it.ingredients }
            .groupBy { it.ingredient.id }
            .mapNotNull { (id, uses) ->
                val ingredient = uses.first().ingredient
                val needed = uses.sumOf { it.grams } - (stock[id] ?: 0.0) - (listed[id] ?: 0.0)
                if (needed <= 0.01) return@mapNotNull null
                ShoppingItem(
                    ingredientId = id,
                    name = ingredient.name,
                    emoji = ingredient.emoji,
                    category = ingredient.category,
                    grams = needed,
                    estimatedPriceEur = if (ingredient.hasPrice) {
                        BudgetCalculator.packCost(ingredient, needed) * country.priceLevel
                    } else {
                        null
                    },
                )
            }
            .sortedWith(compareBy({ it.category }, { it.name }))
    }
}

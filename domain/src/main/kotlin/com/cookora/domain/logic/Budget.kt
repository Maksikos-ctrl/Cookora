package com.cookora.domain.logic

import com.cookora.domain.model.Country
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeIngredient
import kotlin.math.ceil

/** All values are EUR estimates for the whole recipe, not live shelf prices. */
data class CostEstimate(
    val usedMin: Double,
    val usedAverage: Double,
    val usedMax: Double,
    /** What you pay at the till: whole packs of everything missing from the pantry. */
    val packsToBuy: Double,
    val servings: Int,
    /** Ingredients without reference prices. They are excluded from the totals. */
    val unpriced: List<String>,
) {
    val perServing: Double get() = usedAverage / servings.coerceAtLeast(1)
}

data class CheaperSwap(val original: Ingredient, val replacement: Ingredient, val savingEur: Double)

object BudgetCalculator {
    private const val MIN_FACTOR = 0.8
    private const val MAX_FACTOR = 1.35
    private const val MIN_SWAP_SAVING = 0.2

    fun estimate(recipe: Recipe, pantry: List<PantryItem>, country: Country): CostEstimate {
        val priced = recipe.ingredients.filter { it.ingredient.hasPrice }
        val used = priced.sumOf { usedCost(it.ingredient, it.grams) } * country.priceLevel
        val missing = PantryMatcher.missing(recipe, pantry)
        val packs = missing.filter { it.ingredient.hasPrice }.sumOf { packCost(it.ingredient, it.grams) }
        return CostEstimate(
            usedMin = used * MIN_FACTOR,
            usedAverage = used,
            usedMax = used * MAX_FACTOR,
            packsToBuy = packs * country.priceLevel,
            servings = recipe.servings,
            unpriced = recipe.ingredients.filterNot { it.ingredient.hasPrice }.map { it.ingredient.name },
        )
    }

    fun packCost(ingredient: Ingredient, grams: Double): Double =
        if (!ingredient.hasPrice || grams <= 0) 0.0
        else ceil(grams / ingredient.packGrams - 1e-6) * ingredient.packPriceEur

    fun cheaperSwaps(recipe: Recipe, catalog: Map<String, Ingredient>, country: Country): List<CheaperSwap> =
        recipe.ingredients.mapNotNull { item -> cheapestSwap(item, catalog, country) }
            .sortedByDescending { it.savingEur }

    private fun cheapestSwap(item: RecipeIngredient, catalog: Map<String, Ingredient>, country: Country): CheaperSwap? {
        if (!item.ingredient.hasPrice) return null
        val current = usedCost(item.ingredient, item.grams)
        return item.ingredient.substituteIds
            .mapNotNull(catalog::get)
            .filter { it.hasPrice }
            .map { CheaperSwap(item.ingredient, it, (current - usedCost(it, item.grams)) * country.priceLevel) }
            .filter { it.savingEur >= MIN_SWAP_SAVING }
            .maxByOrNull { it.savingEur }
    }

    private fun usedCost(ingredient: Ingredient, grams: Double) =
        grams / ingredient.packGrams * ingredient.packPriceEur
}

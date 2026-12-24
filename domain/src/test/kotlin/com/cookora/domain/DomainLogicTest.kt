package com.cookora.domain

import com.cookora.domain.logic.Achievement
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.logic.ChefLevel
import com.cookora.domain.logic.DailyQuest
import com.cookora.domain.logic.MealPlanner
import com.cookora.domain.logic.PantryMatcher
import com.cookora.domain.logic.ProgressCalculator
import com.cookora.domain.logic.RecipeFilter
import com.cookora.domain.logic.Recommender
import com.cookora.domain.logic.ShoppingListBuilder
import com.cookora.domain.logic.VoiceCommand
import com.cookora.domain.logic.VoiceCommandParser
import com.cookora.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {
    private val today = LocalDate.of(2026, 1, 10)

    private val pasta = Ingredient("pasta", "Pasta", "", IngredientCategory.GRAINS, Nutrition(360.0, 12.0, 1.5, 72.0), 1.0, 500.0, allergens = setOf(Allergen.GLUTEN))
    private val salmon = Ingredient("salmon", "Salmon", "", IngredientCategory.MEAT_FISH, Nutrition(200.0, 20.0, 13.0, 0.0), 8.0, 300.0, allergens = setOf(Allergen.FISH), substituteIds = listOf("chicken"))
    private val chicken = Ingredient("chicken", "Chicken", "", IngredientCategory.MEAT_FISH, Nutrition(110.0, 23.0, 2.0, 0.0), 5.0, 500.0)
    private val egg = Ingredient("egg", "Egg", "", IngredientCategory.DAIRY, Nutrition(143.0, 12.0, 9.0, 1.0), 2.5, 550.0, gramsPerPiece = 55.0)

    private fun recipe(id: String, vararg items: RecipeIngredient, categories: Set<RecipeCategory> = setOf(RecipeCategory.DINNER)) =
        Recipe(id, id, "", Cuisine.ITALIAN, categories, Difficulty.EASY, 10, 10, 2, items.toList(), emptyList())

    private val pastaDish = recipe("pasta_dish", RecipeIngredient(pasta, 200.0, MeasureUnit.GRAM), RecipeIngredient(egg, 2.0, MeasureUnit.PIECE))
    private val salmonDish = recipe("salmon_dish", RecipeIngredient(salmon, 300.0, MeasureUnit.GRAM))

    private fun stock(ingredient: Ingredient, grams: Double, expires: LocalDate? = null, id: Long = 0) =
        PantryItem(id, ingredient.id, ingredient.name, "", grams, expires)

    @Test fun `scaling changes amounts but not nutrition per serving`() {
        val scaled = pastaDish.scaledTo(6)
        assertEquals(600.0, scaled.ingredients[0].amount, 0.001)
        assertEquals(6.0, scaled.ingredients[1].amount, 0.001)
        assertEquals(pastaDish.nutritionPerServing.kcal, scaled.nutritionPerServing.kcal, 0.001)
    }

    @Test fun `cost separates used ingredients from whole packs`() {
        val cost = BudgetCalculator.estimate(pastaDish, emptyList(), Country.SK)
        assertEquals(0.4 + 0.5, cost.usedAverage, 0.001)
        assertEquals(3.5, cost.packsToBuy, 0.001)
        assertTrue(cost.usedMin < cost.usedAverage && cost.usedAverage < cost.usedMax)
    }

    @Test fun `pantry reduces packs to buy but not the value used`() {
        val cost = BudgetCalculator.estimate(pastaDish, listOf(stock(pasta, 500.0)), Country.SK)
        assertEquals(0.9, cost.usedAverage, 0.001)
        assertEquals(2.5, cost.packsToBuy, 0.001)
    }

    @Test fun `ingredients without a price are reported instead of invented`() {
        val mystery = Ingredient("x", "Mystery", "", IngredientCategory.OTHER)
        val cost = BudgetCalculator.estimate(recipe("r", RecipeIngredient(mystery, 100.0, MeasureUnit.GRAM)), emptyList(), Country.SK)
        assertEquals(listOf("Mystery"), cost.unpriced)
        assertEquals(0.0, cost.usedAverage, 0.0)
    }

    @Test fun `cheaper swap is offered only when it saves money`() {
        val catalog = listOf(pasta, salmon, chicken, egg).associateBy { it.id }
        val swap = BudgetCalculator.cheaperSwaps(salmonDish, catalog, Country.SK).single()
        assertEquals("chicken", swap.replacement.id)
        assertEquals(5.0, swap.savingEur, 0.001)
        assertTrue(BudgetCalculator.cheaperSwaps(pastaDish, catalog, Country.SK).isEmpty())
    }

    @Test fun `shopping list merges recipes and subtracts pantry once`() {
        val list = ShoppingListBuilder.build(listOf(pastaDish, pastaDish), listOf(stock(pasta, 150.0)), emptyList(), Country.SK)
        assertEquals(250.0, list.first { it.ingredientId == "pasta" }.grams, 0.001)
        assertEquals(220.0, list.first { it.ingredientId == "egg" }.grams, 0.001)
    }

    @Test fun `adding the same recipe twice does not duplicate the list`() {
        val first = ShoppingListBuilder.build(listOf(pastaDish), emptyList(), emptyList(), Country.SK)
        assertTrue(ShoppingListBuilder.build(listOf(pastaDish), emptyList(), first, Country.SK).isEmpty())
    }

    @Test fun `cooking uses the earliest expiring stock first`() {
        val old = stock(pasta, 150.0, today.plusDays(1), 1)
        val fresh = stock(pasta, 500.0, today.plusDays(90), 2)
        val left = PantryMatcher.consume(listOf(fresh, old), pastaDish).associateBy { it.id }
        assertEquals(0.0, left.getValue(1).grams, 0.001)
        assertEquals(450.0, left.getValue(2).grams, 0.001)
    }

    @Test fun `allergens are never recommended`() {
        val prefs = UserPreferences(allergens = setOf(Allergen.FISH))
        val result = Recommender.recommend(listOf(pastaDish, salmonDish), prefs, emptyList(), today)
        assertEquals(listOf("pasta_dish"), result.map { it.id })
    }

    @Test fun `filter searches ingredient names`() {
        val found = Recommender.filter(listOf(pastaDish, salmonDish), RecipeFilter(query = "egg"), emptySet(), UserPreferences())
        assertEquals(listOf("pasta_dish"), found.map { it.id })
    }

    @Test fun `meal plan rotates recipes and respects slots`() {
        val plan = MealPlanner.generate(today, listOf(pastaDish, salmonDish), UserPreferences(weeklyBudgetEur = 300.0), emptyList())
        assertEquals(7, plan.size)
        assertTrue(plan.all { it.slot == MealSlot.DINNER })
        assertTrue(plan.zipWithNext().all { (a, b) -> a.recipeId != b.recipeId })
    }

    @Test fun `meal plan takes the cheapest dish when the budget is tight`() {
        fun cost(recipe: Recipe) = BudgetCalculator.estimate(recipe, emptyList(), UserPreferences().country).perServing
        val cheapest = listOf(pastaDish, salmonDish).minBy(::cost)
        val plan = MealPlanner.generate(today, listOf(pastaDish, salmonDish), UserPreferences(weeklyBudgetEur = 0.0), emptyList())
        assertEquals(setOf(cheapest.id), plan.map { it.recipeId }.toSet())
    }

    private fun entry(day: LocalDate, id: String = "r", photo: String? = null) =
        DiaryEntry(recipeId = id, recipeTitle = id, cookedAt = day.atTime(12, 0).toInstant(ZoneOffset.UTC), rating = 5, photoPath = photo, costEur = 5.0, servings = 2)

    @Test fun `streak survives until the end of the following day`() {
        val diary = listOf(entry(today.minusDays(2)), entry(today.minusDays(1)))
        assertEquals(2, ProgressCalculator.calculate(diary, today, ZoneOffset.UTC).streakDays)
        assertEquals(0, ProgressCalculator.calculate(diary, today.plusDays(1), ZoneOffset.UTC).streakDays)
    }

    @Test fun `progress starts empty and grows with the diary`() {
        val empty = ProgressCalculator.calculate(emptyList(), today, ZoneOffset.UTC)
        assertEquals(0, empty.xp)
        assertEquals(ChefLevel.KITCHEN_BEGINNER, empty.level)
        val one = ProgressCalculator.calculate(listOf(entry(today, photo = "p.jpg")), today, ZoneOffset.UTC)
        assertEquals(50 + 20 + 30 + 40, one.xp)
        assertEquals(setOf(Achievement.FIRST_DISH), one.achievements)
        assertEquals(DailyQuest.entries.toSet(), one.questsDone)
        val veteran = ProgressCalculator.calculate((0L..69).map { entry(today.minusDays(it), "r$it") }, today, ZoneOffset.UTC)
        assertEquals(ChefLevel.LEGENDARY_CHEF, veteran.level)
        assertEquals(1f, veteran.levelFraction)
    }

    @Test fun `timer counts down, rounds up and never goes negative`() {
        val now = Instant.parse("2026-01-10T12:00:00Z")
        val timer = CookingTimer(1, "Pasta", 60, now.plusMillis(1500), null)
        assertEquals(2, timer.secondsLeft(now))
        assertEquals(0, timer.secondsLeft(now.plusSeconds(10)))
        assertFalse(timer.copy(endsAt = null, remainingSeconds = 30).isRunning)
    }

    @Test fun `voice commands work in the app language and in English`() {
        assertEquals(VoiceCommand.NEXT, VoiceCommandParser.parse("Следующий шаг", "ru"))
        assertEquals(VoiceCommand.NEXT, VoiceCommandParser.parse("ďalší krok", "sk-SK"))
        assertEquals(VoiceCommand.STOP_TIMER, VoiceCommandParser.parse("stop timer", "en"))
        assertEquals(VoiceCommand.PREVIOUS, VoiceCommandParser.parse("go back", "hu"))
        assertNull(VoiceCommandParser.parse("lovely weather", "de"))
    }
}

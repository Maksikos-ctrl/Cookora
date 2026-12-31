package com.cookora.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cookora.R
import com.cookora.domain.logic.Achievement
import com.cookora.domain.logic.ChefLevel
import com.cookora.domain.logic.DailyQuest
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.CookingSkill
import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.Currency
import com.cookora.domain.model.Difficulty
import com.cookora.domain.model.Equipment
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.MeasureUnit
import com.cookora.domain.model.NutritionGoal
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.model.RecipeIngredient
import com.cookora.domain.model.ThemeMode
import com.cookora.domain.model.UnitSystem
import com.cookora.ui.theme.LocalPreferences
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val RecipeCategory.label @StringRes get() = when (this) {
    RecipeCategory.FESTIVE -> R.string.category_festive
    RecipeCategory.BREAKFAST -> R.string.category_breakfast
    RecipeCategory.LUNCH -> R.string.category_lunch
    RecipeCategory.DINNER -> R.string.category_dinner
    RecipeCategory.DESSERT -> R.string.category_dessert
    RecipeCategory.QUICK -> R.string.category_quick
    RecipeCategory.BUDGET -> R.string.category_budget
    RecipeCategory.HIGH_PROTEIN -> R.string.category_high_protein
    RecipeCategory.VEGETARIAN -> R.string.category_vegetarian
}

val RecipeCategory.emoji get() = when (this) {
    RecipeCategory.FESTIVE -> "🎄"
    RecipeCategory.BREAKFAST -> "🍳"
    RecipeCategory.LUNCH -> "🥗"
    RecipeCategory.DINNER -> "🍝"
    RecipeCategory.DESSERT -> "🍰"
    RecipeCategory.QUICK -> "⚡"
    RecipeCategory.BUDGET -> "💰"
    RecipeCategory.HIGH_PROTEIN -> "💪"
    RecipeCategory.VEGETARIAN -> "🥦"
}

val MealSlot.label @StringRes get() = when (this) {
    MealSlot.BREAKFAST -> R.string.category_breakfast
    MealSlot.LUNCH -> R.string.category_lunch
    MealSlot.DINNER -> R.string.category_dinner
}

val Difficulty.label @StringRes get() = when (this) {
    Difficulty.EASY -> R.string.difficulty_easy
    Difficulty.MEDIUM -> R.string.difficulty_medium
    Difficulty.HARD -> R.string.difficulty_hard
}

val Allergen.label @StringRes get() = when (this) {
    Allergen.GLUTEN -> R.string.allergen_gluten
    Allergen.MILK -> R.string.allergen_milk
    Allergen.EGGS -> R.string.allergen_eggs
    Allergen.FISH -> R.string.allergen_fish
    Allergen.SOY -> R.string.allergen_soy
    Allergen.SESAME -> R.string.allergen_sesame
    Allergen.NUTS -> R.string.allergen_nuts
    Allergen.SHELLFISH -> R.string.allergen_shellfish
}

val Cuisine.label @StringRes get() = when (this) {
    Cuisine.ITALIAN -> R.string.cuisine_italian
    Cuisine.ASIAN -> R.string.cuisine_asian
    Cuisine.AMERICAN -> R.string.cuisine_american
    Cuisine.SLOVAK -> R.string.cuisine_slovak
    Cuisine.UKRAINIAN -> R.string.cuisine_ukrainian
    Cuisine.FRENCH -> R.string.cuisine_french
    Cuisine.GREEK -> R.string.cuisine_greek
    Cuisine.TURKISH -> R.string.cuisine_turkish
    Cuisine.OTHER -> R.string.cuisine_other
}

val Equipment.label @StringRes get() = when (this) {
    Equipment.POT -> R.string.equipment_pot
    Equipment.PAN -> R.string.equipment_pan
    Equipment.OVEN -> R.string.equipment_oven
    Equipment.BLENDER -> R.string.equipment_blender
    Equipment.GRATER -> R.string.equipment_grater
    Equipment.MICROWAVE -> R.string.equipment_microwave
    Equipment.AIR_FRYER -> R.string.equipment_air_fryer
}

val NutritionGoal.label @StringRes get() = when (this) {
    NutritionGoal.BALANCED -> R.string.goal_balanced
    NutritionGoal.GAIN_MUSCLE -> R.string.goal_gain_muscle
    NutritionGoal.LOSE_WEIGHT -> R.string.goal_lose_weight
    NutritionGoal.SAVE_MONEY -> R.string.goal_save_money
}

val NutritionGoal.emoji get() = when (this) {
    NutritionGoal.BALANCED -> "🥗"
    NutritionGoal.GAIN_MUSCLE -> "💪"
    NutritionGoal.LOSE_WEIGHT -> "🏃"
    NutritionGoal.SAVE_MONEY -> "💰"
}

val CookingSkill.label @StringRes get() = when (this) {
    CookingSkill.BEGINNER -> R.string.skill_beginner
    CookingSkill.HOME_COOK -> R.string.skill_home_cook
    CookingSkill.ADVANCED -> R.string.skill_advanced
}

val ThemeMode.label @StringRes get() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

val UnitSystem.label @StringRes get() = when (this) {
    UnitSystem.METRIC -> R.string.units_metric
    UnitSystem.IMPERIAL -> R.string.units_imperial
}

val IngredientCategory.label @StringRes get() = when (this) {
    IngredientCategory.VEGETABLES -> R.string.aisle_vegetables
    IngredientCategory.FRUIT -> R.string.aisle_fruit
    IngredientCategory.MEAT_FISH -> R.string.aisle_meat_fish
    IngredientCategory.DAIRY -> R.string.aisle_dairy
    IngredientCategory.GRAINS -> R.string.aisle_grains
    IngredientCategory.HERBS -> R.string.aisle_herbs
    IngredientCategory.PANTRY -> R.string.aisle_pantry
    IngredientCategory.OTHER -> R.string.aisle_other
}

val ChefLevel.label @StringRes get() = when (this) {
    ChefLevel.KITCHEN_BEGINNER -> R.string.level_kitchen_beginner
    ChefLevel.HOME_COOK -> R.string.level_home_cook
    ChefLevel.LINE_COOK -> R.string.level_line_cook
    ChefLevel.SOUS_CHEF -> R.string.level_sous_chef
    ChefLevel.HEAD_CHEF -> R.string.level_head_chef
    ChefLevel.LEGENDARY_CHEF -> R.string.level_legendary_chef
}

val Achievement.label @StringRes get() = when (this) {
    Achievement.FIRST_DISH -> R.string.ach_first_dish
    Achievement.PHOTOGRAPHER -> R.string.ach_photographer
    Achievement.FIVE_DISHES -> R.string.ach_five_dishes
    Achievement.WORLD_TRAVELER -> R.string.ach_world_traveler
    Achievement.STREAK_3 -> R.string.ach_streak_3
    Achievement.STREAK_7 -> R.string.ach_streak_7
    Achievement.PERFECTIONIST -> R.string.ach_perfectionist
    Achievement.THRIFTY -> R.string.ach_thrifty
}

val Achievement.emoji get() = when (this) {
    Achievement.FIRST_DISH -> "🍽️"
    Achievement.PHOTOGRAPHER -> "📸"
    Achievement.FIVE_DISHES -> "👨‍🍳"
    Achievement.WORLD_TRAVELER -> "🌍"
    Achievement.STREAK_3 -> "🔥"
    Achievement.STREAK_7 -> "🏆"
    Achievement.PERFECTIONIST -> "⭐"
    Achievement.THRIFTY -> "💰"
}

val DailyQuest.label @StringRes get() = when (this) {
    DailyQuest.COOK_TODAY -> R.string.quest_cook_today
    DailyQuest.ADD_PHOTO -> R.string.quest_add_photo
    DailyQuest.NEW_RECIPE -> R.string.quest_new_recipe
}

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

fun formatMoney(eur: Double, currency: Currency, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = java.util.Currency.getInstance(currency.name)
        // Estimates look falsely precise with cents once the numbers are large.
        maximumFractionDigits = if (eur * currency.perEur >= 100) 0 else 2
        minimumFractionDigits = maximumFractionDigits
    }.format(eur * currency.perEur)

@Composable
fun money(eur: Double): String = formatMoney(eur, LocalPreferences.current.currency, currentLocale())

fun formatNumber(value: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = if (value < 10) 1 else 0 }.format(value)

private val fractions = listOf(0.0 to "", 0.25 to "¼", 1 / 3.0 to "⅓", 0.5 to "½", 2 / 3.0 to "⅔", 0.75 to "¾", 1.0 to "")

/** "½ onion" is easier to follow than "0.5 onion". */
fun fraction(value: Double, locale: Locale): String {
    if (value < 0.2) return formatNumber(value, locale)
    val (part, sign) = fractions.minBy { abs(it.first - value % 1) }
    val whole = value.toInt() + if (part == 1.0) 1 else 0
    return if (whole == 0) sign else formatNumber(whole.toDouble(), locale) + sign
}

@Composable
fun weight(grams: Double): String {
    val locale = currentLocale()
    if (LocalPreferences.current.units == UnitSystem.IMPERIAL) {
        val ounces = grams / 28.3495
        return if (ounces >= 16) "${formatNumber(ounces / 16, locale)} lb" else "${formatNumber(ounces, locale)} oz"
    }
    return if (grams >= 1000) {
        "${formatNumber(grams / 1000, locale)} ${stringResource(R.string.unit_kg)}"
    } else {
        "${grams.roundToInt()} ${stringResource(R.string.unit_g)}"
    }
}

@Composable
fun amount(item: RecipeIngredient): String {
    val locale = currentLocale()
    val imperial = LocalPreferences.current.units == UnitSystem.IMPERIAL
    return when (item.unit) {
        MeasureUnit.GRAM -> weight(item.amount)
        MeasureUnit.ML ->
            if (imperial) "${formatNumber(item.amount / 29.5735, locale)} fl oz"
            else "${item.amount.roundToInt()} ${stringResource(R.string.unit_ml)}"
        MeasureUnit.PIECE -> "${fraction(item.amount, locale)} ${stringResource(R.string.unit_pcs)}"
        MeasureUnit.TBSP -> "${fraction(item.amount, locale)} ${stringResource(R.string.unit_tbsp)}"
        MeasureUnit.TSP -> "${fraction(item.amount, locale)} ${stringResource(R.string.unit_tsp)}"
    }
}

@Composable
fun temperature(celsius: Int): String =
    if (LocalPreferences.current.units == UnitSystem.IMPERIAL) "${(celsius * 9 / 5.0 + 32).roundToInt()} °F" else "$celsius °C"

fun clock(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

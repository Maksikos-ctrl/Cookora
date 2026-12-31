package com.cookora.domain.model

enum class IngredientCategory { VEGETABLES, FRUIT, MEAT_FISH, DAIRY, GRAINS, HERBS, PANTRY, OTHER }

enum class Allergen { GLUTEN, MILK, EGGS, FISH, SOY, SESAME, NUTS, SHELLFISH }

enum class MeasureUnit { GRAM, ML, PIECE, TBSP, TSP }

enum class Difficulty { EASY, MEDIUM, HARD }

enum class RecipeCategory { FESTIVE, BREAKFAST, LUNCH, DINNER, DESSERT, QUICK, BUDGET, HIGH_PROTEIN, VEGETARIAN }

enum class Cuisine { ITALIAN, ASIAN, AMERICAN, SLOVAK, UKRAINIAN, FRENCH, GREEK, TURKISH, OTHER }

enum class Equipment { POT, PAN, OVEN, BLENDER, GRATER, MICROWAVE, AIR_FRYER }

enum class StepAction { CHOP, MIX, BOIL, SIMMER, FRY, BAKE, REST, SERVE }

enum class RecipeOrigin { BUILT_IN, AI_GENERATED }

/** Nutrition values are per 100 g; prices are regional estimates expressed in EUR for a typical pack. */
data class Ingredient(
    val id: String,
    val name: String,
    val emoji: String,
    val category: IngredientCategory,
    val nutritionPer100g: Nutrition = Nutrition.ZERO,
    val packPriceEur: Double = 0.0,
    val packGrams: Double = 0.0,
    val gramsPerPiece: Double = 0.0,
    val allergens: Set<Allergen> = emptySet(),
    val substituteIds: List<String> = emptyList(),
) {
    val hasPrice: Boolean get() = packPriceEur > 0 && packGrams > 0
}

data class Nutrition(
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
) {
    operator fun plus(other: Nutrition) =
        Nutrition(kcal + other.kcal, protein + other.protein, fat + other.fat, carbs + other.carbs)

    operator fun times(factor: Double) =
        Nutrition(kcal * factor, protein * factor, fat * factor, carbs * factor)

    companion object {
        val ZERO = Nutrition(0.0, 0.0, 0.0, 0.0)
    }
}

data class RecipeIngredient(
    val ingredient: Ingredient,
    val amount: Double,
    val unit: MeasureUnit,
) {
    /** Weight used for nutrition, cost and stock checks. 1 ml is treated as 1 g. */
    val grams: Double
        get() = toGrams(amount, unit, ingredient)

    companion object {
        fun toGrams(amount: Double, unit: MeasureUnit, ingredient: Ingredient): Double = when (unit) {
            MeasureUnit.GRAM, MeasureUnit.ML -> amount
            MeasureUnit.TBSP -> amount * 15
            MeasureUnit.TSP -> amount * 5
            MeasureUnit.PIECE -> amount * (ingredient.gramsPerPiece.takeIf { it > 0 } ?: 100.0)
        }
    }
}

data class RecipeStep(
    val text: String,
    val action: StepAction,
    val tip: String? = null,
    val doneWhen: String? = null,
    val temperatureC: Int? = null,
    val timerSeconds: Int? = null,
    val ingredientIds: List<String> = emptyList(),
)

data class Recipe(
    val id: String,
    val title: String,
    val description: String,
    val cuisine: Cuisine,
    val categories: Set<RecipeCategory>,
    val difficulty: Difficulty,
    val prepMinutes: Int,
    val cookMinutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<RecipeStep>,
    val equipment: Set<Equipment> = emptySet(),
    val model: String? = null,
    val origin: RecipeOrigin = RecipeOrigin.BUILT_IN,
) {
    val totalMinutes: Int get() = prepMinutes + cookMinutes

    val allergens: Set<Allergen> get() = ingredients.flatMapTo(mutableSetOf()) { it.ingredient.allergens }

    val nutritionPerServing: Nutrition
        get() = ingredients
            .fold(Nutrition.ZERO) { sum, item -> sum + item.ingredient.nutritionPer100g * (item.grams / 100) } *
            (1.0 / servings.coerceAtLeast(1))

    fun scaledTo(newServings: Int): Recipe {
        require(newServings > 0) { "servings must be positive" }
        if (newServings == servings) return this
        val factor = newServings.toDouble() / servings
        return copy(
            servings = newServings,
            ingredients = ingredients.map { it.copy(amount = it.amount * factor) },
        )
    }
}

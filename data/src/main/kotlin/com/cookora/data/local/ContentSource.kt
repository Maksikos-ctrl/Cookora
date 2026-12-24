package com.cookora.data.local

import android.content.Context
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.Difficulty
import com.cookora.domain.model.Equipment
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.model.MeasureUnit
import com.cookora.domain.model.Nutrition
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.model.RecipeIngredient
import com.cookora.domain.model.RecipeStep
import com.cookora.domain.model.StepAction
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Content(val ingredients: Map<String, Ingredient>, val recipes: List<Recipe>)

/** Built-in recipes: one language-neutral catalog plus one text file per language. Works offline. */
@Singleton
class ContentSource @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(languageTag: String): Content {
        val language = languageTag.substringBefore('-').lowercase().takeIf { it in LANGUAGES } ?: "en"
        val catalog = json.decodeFromString<Catalog>(read("catalog.json"))
        val texts = json.decodeFromString<Texts>(read("$language.json"))
        val ingredients = catalog.ingredients.associate { it.id to it.toDomain(texts.ingredients.getValue(it.id)) }
        return Content(ingredients, catalog.recipes.map { it.toDomain(texts.recipes.getValue(it.id), ingredients) })
    }

    private fun read(name: String) = context.assets.open("content/$name").bufferedReader().use { it.readText() }

    companion object {
        val LANGUAGES = listOf("en", "sk", "cs", "ru", "uk", "pl", "de", "fr", "es", "it", "pt", "hu")
    }
}

@Serializable
private data class Catalog(val ingredients: List<IngredientDto>, val recipes: List<CatalogRecipe>)

@Serializable
private data class IngredientDto(
    val id: String,
    val emoji: String,
    val category: IngredientCategory,
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val packPriceEur: Double,
    val packGrams: Double,
    val gramsPerPiece: Double,
    val allergens: Set<Allergen>,
    val substitutes: List<String>,
) {
    fun toDomain(name: String) = Ingredient(
        id, name, emoji, category, Nutrition(kcal, protein, fat, carbs), packPriceEur, packGrams, gramsPerPiece,
        allergens, substitutes,
    )
}

@Serializable
private data class CatalogRecipe(
    val id: String,
    val cuisine: Cuisine,
    val categories: Set<RecipeCategory>,
    val difficulty: Difficulty,
    val prepMinutes: Int,
    val cookMinutes: Int,
    val servings: Int,
    val equipment: Set<Equipment>,
    val model: String? = null,
    val ingredients: List<AmountDto>,
    val steps: List<CatalogStep>,
) {
    fun toDomain(text: RecipeText, ingredients: Map<String, Ingredient>) = Recipe(
        id = id,
        title = text.title,
        description = text.description,
        cuisine = cuisine,
        categories = categories,
        difficulty = difficulty,
        prepMinutes = prepMinutes,
        cookMinutes = cookMinutes,
        servings = servings,
        ingredients = this.ingredients.map { RecipeIngredient(ingredients.getValue(it.id), it.amount, it.unit) },
        steps = steps.zip(text.steps) { step, words ->
            RecipeStep(
                text = words.text,
                action = step.action,
                tip = words.tip,
                doneWhen = words.done,
                temperatureC = step.temperatureC,
                timerSeconds = step.timerSeconds,
                ingredientIds = step.ingredients,
            )
        },
        equipment = equipment,
        model = model,
    )
}

@Serializable
private data class AmountDto(val id: String, val amount: Double, val unit: MeasureUnit)

@Serializable
private data class CatalogStep(
    val action: StepAction,
    val temperatureC: Int? = null,
    val timerSeconds: Int? = null,
    val ingredients: List<String> = emptyList(),
)

@Serializable
private data class Texts(val ingredients: Map<String, String>, val recipes: Map<String, RecipeText>)

@Serializable
private data class RecipeText(val title: String, val description: String, val steps: List<StepText>)

@Serializable
private data class StepText(val text: String, val tip: String? = null, val done: String? = null)

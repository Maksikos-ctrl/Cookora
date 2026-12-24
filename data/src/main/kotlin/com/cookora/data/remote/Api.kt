package com.cookora.data.remote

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
import com.cookora.domain.model.RecipeOrigin
import com.cookora.domain.model.RecipeStep
import com.cookora.domain.model.StepAction
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** Cookora's own backend. It holds every provider key, so none of them ship in the app. */
interface CookoraApi {
    @POST("v1/chef/recipe")
    suspend fun generateRecipe(@Body body: RecipeRequestDto): GeneratedRecipeDto

    @POST("v1/vision/ingredients")
    suspend fun detectIngredients(@Body body: VisionRequestDto): DetectedIngredientsDto

    @POST("v1/vision/dish")
    suspend fun reviewDish(@Body body: VisionRequestDto): DishReviewDto

    @POST("v1/stores/nearby")
    suspend fun nearbyStores(@Body body: NearbyRequestDto): List<StoreDto>

    @POST("v1/stores/route")
    suspend fun route(@Body body: RouteRequestDto): RouteDto

    @GET("v1/sync")
    suspend fun pull(): SnapshotDto

    @PUT("v1/sync")
    suspend fun push(@Body body: PushDto): SnapshotDto

    @DELETE("v1/account")
    suspend fun deleteAccount(): Response<Unit>
}

/** Open Food Facts: a free, open product database. */
interface ProductApi {
    @GET("api/v2/product/{barcode}.json?fields=product_name,product_quantity,categories_tags")
    suspend fun product(@Path("barcode") barcode: String): ProductResponseDto
}

@Serializable
data class ImageDto(val data: String, @SerialName("media_type") val mediaType: String = "image/jpeg")

@Serializable
data class ChatTurnDto(val role: String, val text: String, val image: ImageDto? = null)

@Serializable
data class ContextDto(
    val language: String,
    val recipe: String? = null,
    val step: String? = null,
    val pantry: List<String> = emptyList(),
    val allergens: List<String> = emptyList(),
    val goal: String? = null,
    val skill: String? = null,
    val catalog: Map<String, String> = emptyMap(),
)

@Serializable
data class ChatRequestDto(val turns: List<ChatTurnDto>, val context: ContextDto)

@Serializable
data class DeltaDto(val text: String = "")

@Serializable
data class RecipeRequestDto(
    val wishes: String,
    val servings: Int,
    @SerialName("max_minutes") val maxMinutes: Int?,
    @SerialName("max_budget_eur") val maxBudgetEur: Double?,
    @SerialName("known_ingredients") val knownIngredients: List<String>,
    val context: ContextDto,
)

@Serializable
data class VisionRequestDto(
    val image: ImageDto,
    val language: String,
    @SerialName("known_ingredients") val knownIngredients: List<String> = emptyList(),
    val recipe: String? = null,
)

@Serializable
data class GeneratedRecipeDto(
    val title: String,
    val description: String,
    val cuisine: Cuisine,
    val categories: List<RecipeCategory>,
    val difficulty: Difficulty,
    @SerialName("prep_minutes") val prepMinutes: Int,
    @SerialName("cook_minutes") val cookMinutes: Int,
    val servings: Int,
    val ingredients: List<GeneratedIngredientDto>,
    val steps: List<GeneratedStepDto>,
    val equipment: List<Equipment>,
) {
    /** Known ingredients come from the local catalog, because only those have reference prices. */
    fun toDomain(id: String, catalog: Map<String, Ingredient>) = Recipe(
        id = id,
        title = title,
        description = description,
        cuisine = cuisine,
        categories = categories.toSet(),
        difficulty = difficulty,
        prepMinutes = prepMinutes.coerceAtLeast(0),
        cookMinutes = cookMinutes.coerceAtLeast(0),
        servings = servings.coerceAtLeast(1),
        ingredients = ingredients.mapIndexed { index, item ->
            val known = item.id?.let(catalog::get)
            RecipeIngredient(known ?: item.toIngredient("$id-$index"), item.amount.coerceAtLeast(0.0), item.unit)
        },
        steps = steps.map {
            RecipeStep(
                it.text, it.action, it.tip, it.doneWhen, it.temperatureC?.takeIf { t -> t > 0 },
                it.timerSeconds?.takeIf { s -> s > 0 },
            )
        },
        equipment = equipment.toSet(),
        origin = RecipeOrigin.AI_GENERATED,
    )
}

@Serializable
data class GeneratedIngredientDto(
    val id: String? = null,
    val name: String,
    val emoji: String,
    val amount: Double,
    val unit: MeasureUnit,
    @SerialName("grams_per_piece") val gramsPerPiece: Double,
    val category: IngredientCategory,
    @SerialName("kcal_per_100g") val kcal: Double,
    @SerialName("protein_per_100g") val protein: Double,
    @SerialName("fat_per_100g") val fat: Double,
    @SerialName("carbs_per_100g") val carbs: Double,
    val allergens: List<Allergen>,
) {
    fun toIngredient(newId: String) = Ingredient(
        newId, name, emoji, category, Nutrition(kcal, protein, fat, carbs),
        gramsPerPiece = gramsPerPiece, allergens = allergens.toSet(),
    )
}

@Serializable
data class GeneratedStepDto(
    val text: String,
    val action: StepAction,
    val tip: String? = null,
    @SerialName("done_when") val doneWhen: String? = null,
    @SerialName("temperature_c") val temperatureC: Int? = null,
    @SerialName("timer_seconds") val timerSeconds: Int? = null,
)

@Serializable
data class DetectedIngredientsDto(val ingredients: List<DetectedIngredientDto>)

@Serializable
data class DetectedIngredientDto(
    val id: String? = null,
    val name: String,
    val emoji: String,
    @SerialName("estimated_grams") val estimatedGrams: Double,
    val confidence: Double,
)

@Serializable
data class DishReviewDto(
    @SerialName("is_food") val isFood: Boolean,
    val summary: String,
    val appearance: Int,
    val color: Int,
    val texture: Int,
    val presentation: Int,
    val improvements: List<String>,
)

@Serializable
data class NearbyRequestDto(val latitude: Double, val longitude: Double, val language: String)

@Serializable
data class StoreDto(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("distance_m") val distanceMeters: Int,
    val rating: Double? = null,
    @SerialName("open_now") val openNow: Boolean? = null,
    @SerialName("hours_today") val hoursToday: String? = null,
    @SerialName("price_level") val priceLevel: Double? = null,
)

@Serializable
data class RouteRequestDto(
    @SerialName("from_latitude") val fromLatitude: Double,
    @SerialName("from_longitude") val fromLongitude: Double,
    @SerialName("to_latitude") val toLatitude: Double,
    @SerialName("to_longitude") val toLongitude: Double,
)

@Serializable
data class RouteDto(
    @SerialName("distance_m") val distanceMeters: Int,
    @SerialName("duration_s") val durationSeconds: Int,
    val polyline: String,
)

@Serializable
data class SnapshotDto(val version: Int, val data: KitchenSnapshot)

@Serializable
data class PushDto(@SerialName("base_version") val baseVersion: Int, val data: KitchenSnapshot)

@Serializable
data class ProductResponseDto(val status: Int = 0, val product: ProductDto? = null)

@Serializable
data class ProductDto(
    @SerialName("product_name") val name: String = "",
    @SerialName("product_quantity") val quantity: kotlinx.serialization.json.JsonPrimitive? = null,
    @SerialName("categories_tags") val categories: List<String> = emptyList(),
)

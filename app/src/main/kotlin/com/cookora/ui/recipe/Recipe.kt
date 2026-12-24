package com.cookora.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.logic.CheaperSwap
import com.cookora.domain.logic.CostEstimate
import com.cookora.domain.logic.PantryMatcher
import com.cookora.domain.logic.ShoppingListBuilder
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.Nutrition
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeIngredient
import com.cookora.domain.model.RecipeOrigin
import com.cookora.domain.model.RecipeStep
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.domain.repository.ShoppingRepository
import com.cookora.ui.LocalSnackbar
import com.cookora.ui.amount
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.FavoriteButton
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.ProgressRing
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.SectionTitle
import com.cookora.ui.components.Skeleton
import com.cookora.ui.components.Stepper
import com.cookora.ui.components.Tag
import com.cookora.ui.components.TopBar
import com.cookora.ui.components.dishBrush
import com.cookora.ui.components.dishDrawable
import com.cookora.ui.components.dishPhoto
import com.cookora.ui.components.sharedDish
import com.cookora.ui.label
import com.cookora.ui.money
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.theme.LocalMotion
import com.cookora.ui.three.Dish3d
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class RecipeState(
    val recipe: Recipe,
    val favorite: Boolean,
    val missingIds: Set<String>,
    val cost: CostEstimate,
    val swaps: List<CheaperSwap>,
    val catalog: Map<String, Ingredient>,
    val warnings: Set<Allergen>,
)

private data class Kitchen(val preferences: UserPreferences, val pantry: List<PantryItem>, val catalog: Map<String, Ingredient>)

@HiltViewModel
class RecipeViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val pantry: PantryRepository,
    private val shopping: ShoppingRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val servings = MutableStateFlow<Int?>(null)
    private val addedChannel = Channel<Int>(Channel.CONFLATED)

    /** Number of products that were put on the shopping list. */
    val added = addedChannel.receiveAsFlow()

    private val kitchen = combine(preferences.preferences, pantry.items, recipes.ingredients()) { prefs, items, ingredients ->
        Kitchen(prefs, items, ingredients.associateBy { it.id })
    }

    val state = combine(recipes.recipe(id), recipes.favoriteIds, servings, kitchen) { recipe, favorites, chosen, kitchen ->
        recipe?.scaledTo(chosen ?: kitchen.preferences.servings)?.let { scaled ->
            RecipeState(
                recipe = scaled,
                favorite = id in favorites,
                missingIds = PantryMatcher.missing(scaled, kitchen.pantry).map { it.ingredient.id }.toSet(),
                cost = BudgetCalculator.estimate(scaled, kitchen.pantry, kitchen.preferences.country),
                swaps = BudgetCalculator.cheaperSwaps(scaled, kitchen.catalog, kitchen.preferences.country).take(3),
                catalog = kitchen.catalog,
                warnings = scaled.allergens intersect kitchen.preferences.allergens,
            )
        }
    }.stateWhileVisible<RecipeState?>(this, null)

    fun setServings(value: Int) {
        servings.value = value
    }

    fun toggleFavorite() {
        viewModelScope.launch { recipes.toggleFavorite(id) }
    }

    fun addMissing() {
        val recipe = state.value?.recipe ?: return
        viewModelScope.launch {
            val items = ShoppingListBuilder.build(
                listOf(recipe), pantry.items.first(), shopping.items.first(), preferences.preferences.first().country,
            )
            shopping.add(items)
            addedChannel.send(items.size)
        }
    }
}

@Composable
fun RecipeScreen(
    onBack: () -> Unit,
    onCook: (String, Int) -> Unit,
    onAskChef: () -> Unit,
    viewModel: RecipeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.added.collect { count ->
            snackbar.showSnackbar(
                if (count == 0) context.getString(R.string.nothing_missing) else context.getString(R.string.added_to_list, count),
            )
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(state?.recipe?.cuisine?.let { stringResource(it.label) }.orEmpty(), onBack) {
            state?.let { FavoriteButton(it.favorite, viewModel::toggleFavorite) }
        }
        val ready = state
        if (ready == null) {
            Skeleton(Modifier.padding(20.dp).fillMaxWidth().height(320.dp))
            return@Column
        }
        RecipeContent(ready, viewModel, onAskChef, Modifier.weight(1f).widthIn(max = 760.dp))
        PrimaryButton(
            stringResource(R.string.start_cooking),
            { onCook(ready.recipe.id, ready.recipe.servings) },
            Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).navigationBarsPadding(),
            Icons.Rounded.PlayArrow,
        )
    }
}

@Composable
private fun RecipeContent(state: RecipeState, viewModel: RecipeViewModel, onAskChef: () -> Unit, modifier: Modifier) {
    val recipe = state.recipe
    LazyColumn(modifier, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item("dish") { DishStage(recipe) }
        item("title") { Header(state) }
        item("nutrition") { NutritionRings(recipe.nutritionPerServing) }
        item("ingredients") { Ingredients(state, viewModel::setServings, viewModel::addMissing) }
        item("cost") { CostCard(state) }
        item("steps") {
            SectionTitle(stringResource(R.string.steps), action = stringResource(R.string.ask_chef), onAction = onAskChef)
        }
        itemsIndexed(recipe.steps) { index, step -> StepRow(index + 1, step) }
    }
}

/** The still flies in first; the live 3D model takes over when the transition is finished, or on request if there is a photo. */
@Composable
private fun DishStage(recipe: Recipe) {
    val photo = dishPhoto(recipe.id)
    val model = recipe.model
    val still = dishDrawable(model)
    var settled by rememberSaveable { mutableStateOf(false) }
    var showModel by rememberSaveable { mutableStateOf(photo == null) }
    LaunchedEffect(Unit) {
        delay(450)
        settled = true
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(310.dp).clip(MaterialTheme.shapes.extraLarge).background(dishBrush(recipe)),
            contentAlignment = Alignment.Center,
        ) {
            if (settled && showModel && model != null && still != null) {
                Dish3d(model, still, recipe.title, Modifier.fillMaxSize())
            } else {
                DishImage(recipe, (if (photo != null) Modifier.fillMaxSize() else Modifier.size(300.dp)).sharedDish(recipe.id))
            }
            if (photo != null && still != null && LocalMotion.current.use3d) {
                val label = stringResource(if (showModel) R.string.show_photo else R.string.show_3d)
                Pill(label, false, { showModel = !showModel }, Modifier.align(Alignment.BottomEnd).padding(12.dp))
            }
        }
        if (photo != null && !showModel) {
            val uri = LocalUriHandler.current
            Caption(stringResource(R.string.photo_credit, photo.author), Modifier.clickable(role = Role.Button) { uri.openUri(photo.url) })
        } else if (LocalMotion.current.use3d && still != null) {
            Caption(stringResource(R.string.rotate_hint))
        }
    }
}

@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(top = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(state: RecipeState) {
    val recipe = state.recipe
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(recipe.title, style = MaterialTheme.typography.displaySmall)
        Text(recipe.description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag(stringResource(R.string.minutes_short, recipe.totalMinutes), icon = Icons.Rounded.Schedule)
            Tag(stringResource(recipe.difficulty.label))
            recipe.equipment.forEach { Tag(stringResource(it.label)) }
        }
        if (recipe.origin == RecipeOrigin.AI_GENERATED) Notice("✨", stringResource(R.string.ai_recipe))
        if (recipe.allergens.isNotEmpty()) {
            val names = recipe.allergens.sorted().map { stringResource(it.label) }.joinToString()
            val text = stringResource(R.string.contains_allergens, names)
            if (state.warnings.isEmpty()) {
                Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                Notice("⚠️", text)
            }
        }
    }
}

@Composable
private fun Notice(emoji: String, text: String) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(emoji)
        Text(text, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.titleSmall)
    }
}

/** Daily reference intake of an adult in the EU (Regulation 1169/2011). A dish is compared with a third of it. */
private val DAILY = Nutrition(kcal = 2000.0, protein = 50.0, fat = 70.0, carbs = 260.0)

@Composable
fun NutritionRings(nutrition: Nutrition, modifier: Modifier = Modifier, daily: Boolean = false) {
    val grams = stringResource(R.string.unit_g)
    val reference = if (daily) DAILY else DAILY * (1.0 / 3)
    GlassCard(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ring(R.string.kcal, nutrition.kcal, reference.kcal, "", Brand.Apricot, Modifier.weight(1f))
            Ring(R.string.protein, nutrition.protein, reference.protein, grams, Brand.Forest, Modifier.weight(1f))
            Ring(R.string.fat, nutrition.fat, reference.fat, grams, Brand.Sage, Modifier.weight(1f))
            Ring(R.string.carbs, nutrition.carbs, reference.carbs, grams, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        if (!daily) {
            Text(
                stringResource(R.string.per_serving), Modifier.fillMaxWidth().padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Ring(label: Int, value: Double, reference: Double, unit: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ProgressRing((value / reference).toFloat(), Modifier.size(66.dp), color, 6.dp) { Text("${value.roundToInt()} $unit".trim(), style = MaterialTheme.typography.labelMedium) }
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
private fun Ingredients(state: RecipeState, onServings: (Int) -> Unit, onAddMissing: () -> Unit) {
    val recipe = state.recipe
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.ingredients))
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.servings)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Stepper(recipe.servings, onServings, 1..20, label)
        }
        recipe.ingredients.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            IngredientRow(item, item.ingredient.id !in state.missingIds, state.catalog)
        }
        if (state.missingIds.isEmpty()) {
            Text(stringResource(R.string.nothing_missing), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        } else {
            SecondaryButton(
                stringResource(R.string.add_missing), onAddMissing, Modifier.fillMaxWidth().padding(top = 12.dp), Icons.Rounded.ShoppingBasket,
            )
        }
    }
}

/** Tapping a product shows what can replace it. */
@Composable
private fun IngredientRow(item: RecipeIngredient, available: Boolean, catalog: Map<String, Ingredient>) {
    val substitutes = item.ingredient.substituteIds.mapNotNull { catalog[it]?.name }
    var open by rememberSaveable(item.ingredient.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = substitutes.isNotEmpty()) { open = !open }
            .padding(vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(item.ingredient.emoji, style = MaterialTheme.typography.titleLarge)
            Text(item.ingredient.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(amount(item), style = MaterialTheme.typography.titleSmall)
            if (available) {
                Icon(Icons.Rounded.CheckCircle, stringResource(R.string.in_pantry), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (open) {
            Text(
                stringResource(R.string.substitutes, substitutes.joinToString()), Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CostCard(state: RecipeState) {
    val cost = state.cost
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.cost))
        Text(
            stringResource(R.string.price_estimate_note), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CostColumn(R.string.cost_min, cost.usedMin, false, Modifier.weight(1f))
            CostColumn(R.string.cost_avg, cost.usedAverage, true, Modifier.weight(1f))
            CostColumn(R.string.cost_max, cost.usedMax, false, Modifier.weight(1f))
        }
        CostLine(stringResource(R.string.cost_used), "${money(cost.usedAverage)} (${money(cost.perServing)} ${stringResource(R.string.per_serving)})")
        CostLine(stringResource(R.string.cost_packs), money(cost.packsToBuy))
        if (cost.unpriced.isNotEmpty()) {
            Text(stringResource(R.string.cost_unpriced, cost.unpriced.joinToString()), style = MaterialTheme.typography.bodySmall)
        }
        if (state.swaps.isNotEmpty()) {
            Text(stringResource(R.string.cheaper_swaps), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            state.swaps.forEach { swap ->
                Text(
                    "${swap.replacement.emoji} " +
                        stringResource(R.string.swap_saving, swap.replacement.name, swap.original.name, money(swap.savingEur)),
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun CostColumn(label: Int, value: Double, main: Boolean, modifier: Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (main) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
        Text(money(value), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CostLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
    }
}

@Composable
private fun StepRow(number: Int, step: RecipeStep) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(number.toString(), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleSmall) }
        Column(Modifier.weight(1f).padding(top = 5.dp)) {
            Text(step.text, style = MaterialTheme.typography.bodyLarge)
            step.timerSeconds?.let {
                Text(
                    "⏱️ " + stringResource(R.string.minutes_short, (it / 60).coerceAtLeast(1)),
                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

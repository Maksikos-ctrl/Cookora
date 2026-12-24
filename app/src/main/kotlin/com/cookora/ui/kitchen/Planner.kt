package com.cookora.ui.kitchen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.logic.MealPlanner
import com.cookora.domain.logic.Recommender
import com.cookora.domain.logic.ShoppingListBuilder
import com.cookora.domain.model.MealSlot
import com.cookora.domain.model.Nutrition
import com.cookora.domain.model.PlannedMeal
import com.cookora.domain.model.Recipe
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.domain.repository.ShoppingRepository
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.ProgressLine
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.TopBar
import com.cookora.ui.components.dishBrush
import com.cookora.ui.currentLocale
import com.cookora.ui.label
import com.cookora.ui.money
import com.cookora.ui.recipe.NutritionRings
import com.cookora.ui.stateWhileVisible
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class Meal(val plan: PlannedMeal, val recipe: Recipe)

data class PlannerState(
    val days: List<LocalDate>,
    val meals: Map<Pair<LocalDate, MealSlot>, Meal>,
    /** Suitable dishes only: nothing with the user's allergens. */
    val choices: List<Recipe>,
    val costEur: Double,
    val budgetEur: Double,
    val perDay: Nutrition,
)

@HiltViewModel
class PlannerViewModel @Inject constructor(
    private val journey: JourneyRepository,
    private val recipes: RecipeRepository,
    private val pantry: PantryRepository,
    private val shopping: ShoppingRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    private val start = LocalDate.now()
    private val days = List(7) { start.plusDays(it.toLong()) }
    private val listReadyChannel = Channel<Unit>(Channel.CONFLATED)

    /** Fires when the week's products are on the shopping list. */
    val listReady = listReadyChannel.receiveAsFlow()

    val state = combine(journey.plan(days.first(), days.last()), recipes.recipes, preferences.preferences) { plan, all, prefs ->
        val byId = all.associateBy { it.id }
        val meals = plan.mapNotNull { meal -> byId[meal.recipeId]?.let { Meal(meal, it.scaledTo(meal.servings)) } }
        val daysWithMeals = meals.map { it.plan.date }.distinct().size.coerceAtLeast(1)
        PlannerState(
            days = days,
            meals = meals.associateBy { it.plan.date to it.plan.slot },
            choices = Recommender.recommend(all, prefs, emptyList(), start),
            costEur = meals.sumOf { BudgetCalculator.estimate(it.recipe, emptyList(), prefs.country).usedAverage },
            budgetEur = prefs.weeklyBudgetEur,
            perDay = meals.fold(Nutrition.ZERO) { sum, meal -> sum + meal.recipe.nutritionPerServing } * (1.0 / daysWithMeals),
        )
    }.stateWhileVisible<PlannerState?>(this, null)

    /** Keeps what the user has already chosen and fills only the gaps. */
    fun fill() {
        val taken = state.value?.meals?.keys ?: return
        viewModelScope.launch {
            MealPlanner.generate(start, recipes.recipes.first(), preferences.preferences.first(), pantry.items.first())
                .filter { (it.date to it.slot) !in taken }
                .forEach { journey.setMeal(it) }
        }
    }

    fun set(date: LocalDate, slot: MealSlot, recipe: Recipe) {
        viewModelScope.launch { journey.setMeal(PlannedMeal(date, slot, recipe.id, preferences.preferences.first().servings)) }
    }

    fun remove(meal: PlannedMeal) {
        viewModelScope.launch { journey.removeMeal(meal.date, meal.slot) }
    }

    fun buildList() {
        val planned = state.value?.meals?.values?.map { it.recipe } ?: return
        viewModelScope.launch {
            shopping.add(
                ShoppingListBuilder.build(planned, pantry.items.first(), shopping.items.first(), preferences.preferences.first().country),
            )
            listReadyChannel.send(Unit)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    onBack: () -> Unit,
    onRecipe: (String) -> Unit,
    onShopping: () -> Unit,
    viewModel: PlannerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf<Pair<LocalDate, MealSlot>?>(null) }
    LaunchedEffect(viewModel) { viewModel.listReady.collect { onShopping() } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.planner_title), onBack)
        val ready = state ?: return@Column
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item("summary") { Summary(ready) }
            item("fill") {
                PrimaryButton(stringResource(R.string.planner_fill), viewModel::fill, Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome)
            }
            items(ready.days) { day ->
                DayCard(day, ready.meals, { choosing = day to it }, viewModel::remove, onRecipe)
            }
        }
        if (ready.meals.isNotEmpty()) {
            SecondaryButton(
                stringResource(R.string.planner_shop), viewModel::buildList,
                Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).navigationBarsPadding(),
                Icons.Rounded.ShoppingBasket,
            )
        }
    }
    choosing?.let { (date, slot) ->
        ModalBottomSheet({ choosing = null }) {
            Text(stringResource(slot.label), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineMedium)
            LazyColumn(contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state?.choices.orEmpty()) { recipe ->
                    MealRow(recipe, {
                        viewModel.set(date, slot, recipe)
                        choosing = null
                    })
                }
            }
        }
    }
}

@Composable
private fun Summary(state: PlannerState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.weekly_budget), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.planner_budget, money(state.costEur), money(state.budgetEur)), style = MaterialTheme.typography.headlineMedium)
            val over = state.costEur > state.budgetEur
            ProgressLine(
                (state.costEur / state.budgetEur.coerceAtLeast(1.0)).toFloat(), Modifier.padding(vertical = 10.dp).height(10.dp),
                if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.price_estimate_note), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (state.meals.isNotEmpty()) {
            Text(stringResource(R.string.planner_per_day), style = MaterialTheme.typography.titleSmall)
            NutritionRings(state.perDay, daily = true)
        }
    }
}

@Composable
private fun DayCard(
    day: LocalDate,
    meals: Map<Pair<LocalDate, MealSlot>, Meal>,
    onChoose: (MealSlot) -> Unit,
    onRemove: (PlannedMeal) -> Unit,
    onRecipe: (String) -> Unit,
) {
    val locale = currentLocale()
    val name = remember(day, locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(day)
            .replaceFirstChar { it.titlecase(locale) }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        MealSlot.entries.forEachIndexed { index, slot ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Text(
                stringResource(slot.label), Modifier.padding(top = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
            )
            val meal = meals[day to slot]
            if (meal == null) {
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { onChoose(slot) }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.add), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MealRow(meal.recipe, { onRecipe(meal.recipe.id) }, Modifier.weight(1f))
                    IconButton({ onRemove(meal.plan) }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) }
                }
            }
        }
    }
}

@Composable
private fun MealRow(recipe: Recipe, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DishImage(recipe, Modifier.clip(MaterialTheme.shapes.small).background(dishBrush(recipe)).size(58.dp).padding(4.dp))
        Column {
            Text(recipe.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.minutes_short, recipe.totalMinutes), style = MaterialTheme.typography.bodySmall)
        }
    }
}

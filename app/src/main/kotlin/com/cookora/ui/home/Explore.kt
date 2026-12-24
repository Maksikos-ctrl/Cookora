package com.cookora.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.logic.RecipeFilter
import com.cookora.domain.logic.Recommender
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.ui.components.EmptyState
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.RecipeCard
import com.cookora.ui.components.Skeleton
import com.cookora.ui.emoji
import com.cookora.ui.label
import com.cookora.ui.money
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreState(val recipes: List<Recipe>, val favorites: Set<String>)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: RecipeRepository,
    preferences: PreferencesRepository,
) : ViewModel() {
    private val mutableFilter = MutableStateFlow(
        RecipeFilter(
            categories = saved.get<String>("category")?.let { setOf(RecipeCategory.valueOf(it)) }.orEmpty(),
            favoritesOnly = saved.get<Boolean>("favorites") == true,
        ),
    )
    val filter = mutableFilter.asStateFlow()

    val state = combine(repository.recipes, repository.favoriteIds, preferences.preferences, filter) { recipes, favorites, prefs, filter ->
        ExploreState(Recommender.filter(recipes, filter, favorites, prefs), favorites)
    }.stateWhileVisible<ExploreState?>(this, null)

    fun change(transform: (RecipeFilter) -> RecipeFilter) = mutableFilter.update(transform)

    fun toggleFavorite(id: String) {
        viewModelScope.launch { repository.toggleFavorite(id) }
    }
}

private const val QUICK_MINUTES = 30
private const val CHEAP_SERVING_EUR = 2.0

@Composable
fun ExploreScreen(onRecipe: (String) -> Unit, onGenerate: () -> Unit, viewModel: ExploreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        GridCells.Adaptive(164.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Filters(filter, viewModel::change) }
        val ready = state
        when {
            ready == null -> items(4) { Skeleton(Modifier.height(230.dp)) }
            ready.recipes.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    EmptyState(stringResource(R.string.explore_empty)) { Mascot(MascotMood.THINKING, Modifier.size(200.dp)) }
                    PrimaryButton(stringResource(R.string.home_generate), onGenerate, Modifier.fillMaxWidth())
                }
            }
            else -> items(ready.recipes, key = { it.id }) { recipe ->
                RecipeCard(
                    recipe, recipe.id in ready.favorites, { onRecipe(recipe.id) }, { viewModel.toggleFavorite(recipe.id) },
                    Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun Filters(filter: RecipeFilter, change: ((RecipeFilter) -> RecipeFilter) -> Unit) {
    Column(Modifier.statusBarsPadding().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.nav_explore), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
        OutlinedTextField(
            filter.query,
            { text -> change { it.copy(query = text) } },
            Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = if (filter.query.isEmpty()) null else {
                { IconButton({ change { it.copy(query = "") } }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) } }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = Color.Transparent,
            ),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Pill(
                    stringResource(R.string.favorites), filter.favoritesOnly,
                    { change { it.copy(favoritesOnly = !it.favoritesOnly) } }, emoji = "❤️",
                )
            }
            item {
                val time = stringResource(R.string.minutes_short, QUICK_MINUTES)
                Pill(
                    stringResource(R.string.filter_up_to, time), filter.maxMinutes != null,
                    { change { it.copy(maxMinutes = if (it.maxMinutes == null) QUICK_MINUTES else null) } }, emoji = "⏱️",
                )
            }
            item {
                Pill(
                    stringResource(R.string.filter_up_to, money(CHEAP_SERVING_EUR)), filter.maxCostPerServingEur != null,
                    { change { it.copy(maxCostPerServingEur = if (it.maxCostPerServingEur == null) CHEAP_SERVING_EUR else null) } },
                    emoji = "💶",
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(RecipeCategory.entries) { category ->
                Pill(
                    stringResource(category.label), category in filter.categories,
                    { change { it.copy(categories = it.categories.toggle(category)) } }, emoji = category.emoji,
                )
            }
        }
    }
}

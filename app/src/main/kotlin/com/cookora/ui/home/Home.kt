package com.cookora.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.cookora.domain.logic.PantryMatcher
import com.cookora.domain.logic.RecipeMatch
import com.cookora.domain.logic.Recommender
import com.cookora.domain.model.CookingSession
import com.cookora.domain.model.PantryItem
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.FavoriteButton
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.RecipeCard
import com.cookora.ui.components.SectionTitle
import com.cookora.ui.components.Skeleton
import com.cookora.ui.components.Tag
import com.cookora.ui.components.dishPhoto
import com.cookora.ui.components.sharedDish
import com.cookora.ui.emoji
import com.cookora.ui.label
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.theme.LocalMotion
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class HomeState(
    val name: String,
    val hero: Recipe?,
    val fromPantry: List<RecipeMatch>,
    val forYou: List<Recipe>,
    val favorites: Set<String>,
    val expiring: Int,
    val session: CookingSession?,
    val sessionRecipe: Recipe?,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val recipes: RecipeRepository,
    preferences: PreferencesRepository,
    pantry: PantryRepository,
    cooking: CookingRepository,
) : ViewModel() {
    val state = combine(
        recipes.recipes, preferences.preferences, pantry.items, recipes.favoriteIds, cooking.session, ::buildState,
    ).flowOn(Dispatchers.Default).stateWhileVisible<HomeState?>(this, null)

    fun toggleFavorite(id: String) {
        viewModelScope.launch { recipes.toggleFavorite(id) }
    }
}

/** A dish appears in one section only: the shared element transition needs a single starting point. */
private fun buildState(
    recipes: List<Recipe>, preferences: UserPreferences, pantry: List<PantryItem>, favorites: Set<String>, session: CookingSession?,
): HomeState {
    val today = LocalDate.now()
    val ranked = Recommender.recommend(recipes, preferences, pantry, today)
    val hero = ranked.firstOrNull()
    val matches = PantryMatcher.match(ranked.drop(1), pantry, today).filter { it.ratio >= 0.3 }.take(4)
    val used = matches.map { it.recipe.id }.toSet()
    return HomeState(
        name = preferences.name,
        hero = hero,
        fromPantry = matches,
        forYou = ranked.drop(1).filter { it.id !in used }.take(6),
        favorites = favorites,
        expiring = pantry.count { (it.daysLeft(today) ?: Long.MAX_VALUE) in 0..3 },
        session = session,
        sessionRecipe = recipes.firstOrNull { it.id == session?.recipeId },
    )
}

@Composable
fun HomeScreen(
    onRecipe: (String) -> Unit,
    onExplore: (RecipeCategory?) -> Unit,
    onGenerate: () -> Unit,
    onPantry: () -> Unit,
    onPlanner: () -> Unit,
    onContinue: (String, Int) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 760.dp),
            list,
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item("greeting") { Greeting(state?.name.orEmpty(), onExplore) }
            val ready = state
            if (ready == null) {
                item("skeleton") { HomeSkeleton() }
                return@LazyColumn
            }
            val session = ready.session
            val cooking = ready.sessionRecipe
            if (session != null && cooking != null) {
                item("continue") { ContinueCard(cooking, session) { onContinue(session.recipeId, session.servings) } }
            }
            ready.hero?.let { hero ->
                item("hero") { HeroCard(hero, hero.id in ready.favorites, list, { onRecipe(hero.id) }) { viewModel.toggleFavorite(hero.id) } }
            }
            item("categories") {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(RecipeCategory.entries) { Pill(stringResource(it.label), false, { onExplore(it) }, emoji = it.emoji) }
                }
            }
            item("bento") { Bento(ready.expiring, onPantry, onPlanner, onGenerate) }
            if (ready.fromPantry.isNotEmpty()) {
                item("pantry") {
                    RecipeRow(
                        stringResource(R.string.home_from_pantry), ready.fromPantry.map { it.recipe }, ready.favorites,
                        onRecipe, viewModel::toggleFavorite, footers = ready.fromPantry.map { "${it.available}/${it.total}" },
                    )
                }
            }
            item("for_you") {
                RecipeRow(
                    stringResource(R.string.home_for_you), ready.forYou, ready.favorites, onRecipe, viewModel::toggleFavorite,
                    onSeeAll = { onExplore(null) },
                )
            }
        }
    }
}

@Composable
private fun Greeting(name: String, onExplore: (RecipeCategory?) -> Unit) {
    Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.home_greeting, name.ifBlank { stringResource(R.string.home_default_name) }),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.home_question), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
            }
            Mascot(MascotMood.GREETING, Modifier.size(116.dp))
        }
        Row(
            Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(role = Role.Button) { onExplore(null) }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.search_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The dish moves a little slower than the card while scrolling. */
@Composable
private fun HeroCard(recipe: Recipe, favorite: Boolean, list: LazyListState, onClick: () -> Unit, onFavorite: () -> Unit) {
    val parallax = !LocalMotion.current.reduced
    // A photo has no empty edges like a render, so it is smaller to stay clear of the title.
    val photo = dishPhoto(recipe.id) != null
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brand.action)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        DishImage(
            recipe,
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 74.dp)
                .size(if (photo) 230.dp else 260.dp)
                .graphicsLayer {
                    val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hero" }
                    translationY = if (parallax && item != null) (item.offset - 500) * 0.06f else 0f
                }
                .sharedDish(recipe.id)
                .then(if (photo) Modifier.clip(CircleShape) else Modifier),
        )
        Column(
            Modifier.heightIn(min = 250.dp).fillMaxWidth(0.6f).padding(start = 22.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.home_for_you), color = Brand.Apricot, style = MaterialTheme.typography.labelLarge)
            Text(
                recipe.title, color = Color.White, style = MaterialTheme.typography.headlineMedium,
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            Tag(stringResource(R.string.minutes_short, recipe.totalMinutes), icon = Icons.Rounded.Schedule)
        }
        FavoriteButton(favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(12.dp))
    }
}

@Composable
private fun ContinueCard(recipe: Recipe, session: CookingSession, onClick: () -> Unit) {
    GlassCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), onClick, PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DishImage(recipe, Modifier.size(64.dp).clip(MaterialTheme.shapes.small))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_continue), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                Text(recipe.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.step_of, session.stepIndex + 1, recipe.steps.size), style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Bento(expiring: Int, onPantry: () -> Unit, onPlanner: () -> Unit, onGenerate: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(role = Role.Button, onClick = onGenerate)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Mascot(MascotMood.THINKING, Modifier.fillMaxWidth().height(130.dp))
            Text(
                stringResource(R.string.home_generate), color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCard(Modifier.fillMaxWidth(), onPantry) {
                Text("🧺", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.home_pantry), style = MaterialTheme.typography.titleMedium)
                if (expiring > 0) {
                    Text(
                        stringResource(R.string.home_expiring, expiring), color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            GlassCard(Modifier.fillMaxWidth(), onPlanner) {
                Text("🗓️", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.home_planner), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun RecipeRow(
    title: String,
    recipes: List<Recipe>,
    favorites: Set<String>,
    onRecipe: (String) -> Unit,
    onFavorite: (String) -> Unit,
    footers: List<String>? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(
            title, Modifier.padding(start = 20.dp, end = 8.dp),
            action = onSeeAll?.let { stringResource(R.string.see_all) }, onAction = { onSeeAll?.invoke() },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(recipes, key = { it.id }) { recipe ->
                RecipeCard(
                    recipe, recipe.id in favorites, { onRecipe(recipe.id) }, { onFavorite(recipe.id) }, Modifier.width(190.dp),
                    footers?.get(recipes.indexOf(recipe))?.let { "🧺 $it" },
                )
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Skeleton(Modifier.fillMaxWidth().height(250.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) { Skeleton(Modifier.weight(1f).height(190.dp)) }
        }
    }
}

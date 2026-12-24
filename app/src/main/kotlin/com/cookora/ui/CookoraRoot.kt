package com.cookora.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cookora.R
import com.cookora.domain.model.RecipeCategory
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.ui.camera.CameraScreen
import com.cookora.ui.chef.ChefScreen
import com.cookora.ui.components.ChefNavButton
import com.cookora.ui.components.LocalAnimatedScope
import com.cookora.ui.components.LocalSharedScope
import com.cookora.ui.components.OrganicBackground
import com.cookora.ui.cook.CookScreen
import com.cookora.ui.cook.FinishScreen
import com.cookora.ui.home.ExploreScreen
import com.cookora.ui.home.HomeScreen
import com.cookora.ui.home.OnboardingScreen
import com.cookora.ui.kitchen.PantryScreen
import com.cookora.ui.kitchen.PlannerScreen
import com.cookora.ui.kitchen.ShoppingScreen
import com.cookora.ui.kitchen.StoresScreen
import com.cookora.ui.profile.ProfileScreen
import com.cookora.ui.profile.SettingsScreen
import com.cookora.ui.recipe.GeneratorScreen
import com.cookora.ui.recipe.RecipeScreen
import com.cookora.ui.theme.CookoraTheme
import com.cookora.ui.theme.LocalMotion
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class ExploreRoute(val category: String? = null, val favorites: Boolean = false)
@Serializable data class ChefRoute(val photo: String? = null)
@Serializable data object ShoppingRoute
@Serializable data object ProfileRoute
@Serializable data class RecipeRoute(val id: String)
@Serializable data class CookRoute(val id: String, val servings: Int)
@Serializable data class FinishRoute(val id: String, val servings: Int)
@Serializable data object GeneratorRoute
@Serializable data object PantryRoute
@Serializable data object PlannerRoute
@Serializable data object StoresRoute
@Serializable data object SettingsRoute
@Serializable data class CameraRoute(val barcode: Boolean = false)

private const val PHOTO_RESULT = "camera_photo"
private const val BARCODE_RESULT = "camera_barcode"

@HiltViewModel
class RootViewModel @Inject constructor(repository: PreferencesRepository) : ViewModel() {
    /** Null until the settings are read, so that onboarding never flashes for a returning user. */
    val preferences = repository.preferences.stateWhileVisible<UserPreferences?>(this, null)
}

@Composable
fun CookoraRoot(viewModel: RootViewModel = hiltViewModel()) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    CookoraTheme(preferences ?: UserPreferences()) {
        val snackbar = remember { SnackbarHostState() }
        CompositionLocalProvider(LocalSnackbar provides snackbar) {
            OrganicBackground {
                when (preferences?.onboarded) {
                    null -> Unit
                    false -> OnboardingScreen()
                    true -> CookoraNavigation(snackbar)
                }
            }
        }
    }
}

private data class Tab(val route: Any, val type: KClass<*>, val label: Int, val icon: ImageVector?)

private val tabs = listOf(
    Tab(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Rounded.Home),
    Tab(ExploreRoute(), ExploreRoute::class, R.string.nav_explore, Icons.Rounded.Explore),
    Tab(ChefRoute(), ChefRoute::class, R.string.nav_chef, null),
    Tab(ShoppingRoute, ShoppingRoute::class, R.string.nav_shopping, Icons.Rounded.ShoppingBasket),
    Tab(ProfileRoute, ProfileRoute::class, R.string.nav_profile, Icons.Rounded.Person),
)

@Composable
private fun CookoraNavigation(snackbar: SnackbarHostState) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = tabs.firstOrNull { entry?.destination?.hasRoute(it.type) == true }
    val wide = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp
    val select: (Tab) -> Unit = { tab ->
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Row {
        if (wide && current != null) SideBar(current, select)
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
            bottomBar = { if (!wide && current != null) BottomBar(current, select) },
        ) { padding ->
            Destinations(nav, Modifier.padding(padding).consumeWindowInsets(padding))
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        val shape = RoundedCornerShape(32.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                if (tab.icon == null) Box(Modifier.weight(1f)) else TabItem(tab, tab == current, onSelect, Modifier.weight(1f))
            }
        }
        val chef = tabs.first { it.icon == null }
        ChefNavButton(
            current == chef, stringResource(chef.label), { onSelect(chef) },
            Modifier.align(Alignment.TopCenter).offset(y = (-12).dp),
        )
    }
}

@Composable
private fun SideBar(current: Tab, onSelect: (Tab) -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(104.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)).systemBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tabs.forEach { tab ->
            if (tab.icon == null) {
                ChefNavButton(current == tab, stringResource(tab.label), { onSelect(tab) })
            } else {
                TabItem(tab, tab == current, onSelect, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .selectable(selected, role = Role.Tab) { onSelect(tab) }
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon ?: return@Column, null, Modifier.size(24.dp), tint = color)
        Text(
            stringResource(tab.label), color = color, style = MaterialTheme.typography.labelSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Destinations(nav: NavHostController, modifier: Modifier) {
    val reduced = LocalMotion.current.reduced
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
        { if (reduced) EnterTransition.None else fadeIn(tween(260)) + scaleIn(tween(260), 0.97f) }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
        { if (reduced) ExitTransition.None else fadeOut(tween(180)) }
    SharedTransitionLayout(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedScope provides this) {
            NavHost(
                nav, HomeRoute, Modifier.fillMaxSize(),
                enterTransition = enter, exitTransition = exit, popEnterTransition = enter, popExitTransition = exit,
            ) {
                browseScreens(nav)
                cookingScreens(nav)
                kitchenScreens(nav)
                screen<ProfileRoute> {
                    ProfileScreen(
                        onSettings = { nav.navigate(SettingsRoute) },
                        onFavorites = { nav.navigate(ExploreRoute(favorites = true)) },
                        onRecipe = { nav.navigate(RecipeRoute(it)) },
                    )
                }
                screen<SettingsRoute> { SettingsScreen(onBack = nav::popBackStack) }
                screen<CameraRoute> { entry ->
                    CameraScreen(
                        barcode = entry.arguments?.getBoolean("barcode") == true,
                        onBack = nav::popBackStack,
                        onPhoto = { nav.returnResult(PHOTO_RESULT, it.path) },
                        onBarcode = { nav.returnResult(BARCODE_RESULT, it) },
                    )
                }
            }
        }
    }
}

private fun NavGraphBuilder.browseScreens(nav: NavHostController) {
    val openRecipe: (String) -> Unit = { nav.navigate(RecipeRoute(it)) }
    screen<HomeRoute> {
        HomeScreen(
            onRecipe = openRecipe,
            onExplore = { category: RecipeCategory? -> nav.navigate(ExploreRoute(category?.name)) },
            onGenerate = { nav.navigate(GeneratorRoute) },
            onPantry = { nav.navigate(PantryRoute) },
            onPlanner = { nav.navigate(PlannerRoute) },
            onContinue = { id, servings -> nav.navigate(CookRoute(id, servings)) },
        )
    }
    screen<ExploreRoute> { ExploreScreen(onRecipe = openRecipe, onGenerate = { nav.navigate(GeneratorRoute) }) }
    screen<RecipeRoute> {
        RecipeScreen(
            onBack = nav::popBackStack,
            onCook = { id, servings -> nav.navigate(CookRoute(id, servings)) },
            onAskChef = { nav.navigate(ChefRoute()) },
        )
    }
    screen<GeneratorRoute> {
        GeneratorScreen(
            onBack = nav::popBackStack,
            onRecipe = { nav.navigate(RecipeRoute(it)) { popUpTo<GeneratorRoute> { inclusive = true } } },
        )
    }
}

private fun NavGraphBuilder.cookingScreens(nav: NavHostController) {
    screen<ChefRoute> { entry ->
        ChefScreen(
            photo = entry.result(PHOTO_RESULT),
            onPhotoTaken = { entry.savedStateHandle.set<String?>(PHOTO_RESULT, null) },
            onCamera = { nav.navigate(CameraRoute()) },
            onRecipe = { nav.navigate(RecipeRoute(it)) },
            onGenerate = { nav.navigate(GeneratorRoute) },
        )
    }
    screen<CookRoute> { entry ->
        CookScreen(
            photo = entry.result(PHOTO_RESULT),
            onPhotoTaken = { path ->
                entry.savedStateHandle.set<String?>(PHOTO_RESULT, null)
                nav.navigate(ChefRoute(path))
            },
            onBack = nav::popBackStack,
            onAskChef = { nav.navigate(ChefRoute()) },
            onCamera = { nav.navigate(CameraRoute()) },
            onFinish = { id, servings -> nav.navigate(FinishRoute(id, servings)) { popUpTo<CookRoute> { inclusive = true } } },
        )
    }
    screen<FinishRoute> { entry ->
        FinishScreen(
            photo = entry.result(PHOTO_RESULT),
            onCamera = { nav.navigate(CameraRoute()) },
            onDone = { nav.navigate(ProfileRoute) { popUpTo<HomeRoute>() } },
        )
    }
}

private fun NavGraphBuilder.kitchenScreens(nav: NavHostController) {
    screen<PantryRoute> { entry ->
        PantryScreen(
            photo = entry.result(PHOTO_RESULT),
            barcode = entry.result(BARCODE_RESULT),
            onResultsUsed = {
                entry.savedStateHandle.set<String?>(PHOTO_RESULT, null)
                entry.savedStateHandle.set<String?>(BARCODE_RESULT, null)
            },
            onBack = nav::popBackStack,
            onPhoto = { nav.navigate(CameraRoute()) },
            onScan = { nav.navigate(CameraRoute(barcode = true)) },
        )
    }
    screen<ShoppingRoute> { ShoppingScreen(onStores = { nav.navigate(StoresRoute) }) }
    screen<StoresRoute> { StoresScreen(onBack = nav::popBackStack) }
    screen<PlannerRoute> {
        PlannerScreen(
            onBack = nav::popBackStack,
            onRecipe = { nav.navigate(RecipeRoute(it)) },
            onShopping = { nav.navigate(ShoppingRoute) },
        )
    }
}

private inline fun <reified T : Any> NavGraphBuilder.screen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry -> CompositionLocalProvider(LocalAnimatedScope provides this) { content(entry) } }
}

@Composable
private fun NavBackStackEntry.result(key: String): String? =
    savedStateHandle.getStateFlow<String?>(key, null).collectAsStateWithLifecycle().value

private fun NavHostController.returnResult(key: String, value: String) {
    previousBackStackEntry?.savedStateHandle?.set(key, value)
    popBackStack()
}

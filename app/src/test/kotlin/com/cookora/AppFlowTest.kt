package com.cookora

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.ui.components.dishDrawable
import com.cookora.ui.components.dishPhoto
import com.github.takahirom.roborazzi.captureRoboImage
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Runs the real application in Demo Mode: real navigation, database and settings, no fakes.
 * Pictures of the screens are written with -Proborazzi.test.record=true.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = HiltTestApplication::class, qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class AppFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var preferences: PreferencesRepository
    @Inject lateinit var cooking: CookingRepository
    @Inject lateinit var journey: JourneyRepository
    @Inject lateinit var recipes: RecipeRepository

    private var scenario: ActivityScenario<MainActivity>? = null

    /** Pictures are decoded in place, because the test does not wait for background threads. */
    @OptIn(DelicateCoilApi::class)
    @Before fun prepare() {
        hilt.inject()
        SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).coroutineContext(Dispatchers.Unconfined).build() }
    }

    @After fun close() {
        scenario?.close()
    }

    /** Stills instead of 3D and no endless animations: Robolectric has no GPU and waits for the UI to be idle. */
    private fun launch(settings: (UserPreferences) -> UserPreferences) {
        runBlocking { preferences.update { settings(it.copy(liteGraphics = true, reducedMotion = true)) } }
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun waitFor(text: String) = waitFor(hasText(text))

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png")

    private fun tab(name: String) = compose.onNode(hasText(name) and hasClickAction()).performClick()

    @Test fun `a new user finishes onboarding and lands on the home screen`() {
        launch { it.copy(onboarded = false) }
        waitFor("From Inspiration to Your Plate")
        shot("01-welcome")
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("Test")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Gain muscle").performClick()
        shot("02-goal")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Nuts").performClick()
        compose.onNodeWithText("Next").performClick()
        shot("03-kitchen")
        compose.onNodeWithText("Get started").performClick()
        waitFor("Hi, Test!")
        val saved = runBlocking { preferences.preferences.first() }
        assertEquals(setOf(Allergen.NUTS), saved.allergens)
        shot("04-home")
    }

    @Test fun `a dish is found, cooked to the end and saved to the diary`() {
        launch { it.copy(onboarded = true) }
        waitFor("What shall we cook today?")
        tab("Explore")
        waitFor(hasSetTextAction())
        shot("05-explore")
        compose.onNode(hasSetTextAction()).performTextInput("borscht")
        waitFor(hasText("borscht", substring = true, ignoreCase = true) and hasClickAction() and !hasSetTextAction())
        compose.onAllNodes(hasText("borscht", substring = true, ignoreCase = true) and hasClickAction() and !hasSetTextAction())
            .onFirst().performClick()
        waitFor("Start cooking")
        compose.mainClock.advanceTimeBy(1_000)
        shot("06-recipe")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add missing to list"))
        shot("07-ingredients")
        compose.onNodeWithText("Add missing to list").performClick()
        compose.onNodeWithText("Start cooking").performClick()
        waitFor(hasText("Step 1 of", substring = true))
        shot("08-cook")
        (2..6).forEach { step ->
            compose.onNodeWithText("Next").performClick()
            waitFor("Step $step of 6")
        }
        compose.onNodeWithText("Finish").performClick()
        waitFor("Save to diary")
        shot("09-finish")
        compose.onNodeWithText("Save to diary").performScrollTo().performClick()
        waitFor("Culinary journey")
        shot("10-profile")
        assertEquals(1, runBlocking { journey.diary.first() }.size)
        assertNull(runBlocking { cooking.session.first() })
        tab("Shopping")
        waitFor("Find a store")
        shot("11-shopping")
        compose.onNodeWithText("Find a store").performClick()
        waitFor(hasText("Demo Mode", substring = true))
        waitFor(hasText("Demo Market", substring = true))
        shot("12-stores")
    }

    @Test fun `every built-in dish has a picture of its own`() {
        val all = runBlocking { recipes.recipes.first { it.isNotEmpty() } }
        assertEquals(emptyList<String>(), all.filter { dishPhoto(it.id) == null && dishDrawable(it.model) == null }.map { it.id })
        val photos = all.mapNotNull { dishPhoto(it.id) }
        assertEquals(photos.size, photos.map { it.image }.toSet().size)
    }

    @Test fun `the demo chef answers and says that it is a demo`() {
        launch { it.copy(onboarded = true) }
        waitFor("What shall we cook today?")
        compose.onNodeWithContentDescription("AI Chef").performClick()
        waitFor(hasText("Demo Mode", substring = true))
        compose.onNodeWithText("It is too salty").performClick()
        waitFor(hasText("Taste after each addition.", substring = true))
        shot("13-chef")
    }

    @Test fun `the week is planned from the home screen`() {
        launch { it.copy(onboarded = true) }
        waitFor("What shall we cook today?")
        waitFor("Picked for you")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Week menu"))
        shot("14-home-bento")
        compose.onNodeWithText("Week menu").performClick()
        waitFor("Plan my week")
        compose.onNodeWithText("Plan my week").performClick()
        waitFor("Shopping list for the week")
        shot("15-planner")
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp-night-420dpi")
    fun `dark theme in Russian`() {
        launch { it.copy(onboarded = true) }
        waitFor("Подобрано для вас")
        shot("16-home-dark-ru")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Умный холодильник"))
        compose.onNodeWithText("Умный холодильник").performClick()
        compose.waitForIdle()
        shot("17-pantry-dark-ru")
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp-420dpi")
    fun `the holiday table is one tap away from the home screen`() {
        launch { it.copy(onboarded = true) }
        waitFor("Подобрано для вас")
        compose.onNodeWithText("Праздничный стол").performClick()
        waitFor("Салат Оливье")
        shot("18-holiday-ru")
        compose.onNode(hasText("Селёдка под шубой") and hasClickAction()).performScrollTo().performClick()
        waitFor("Начать готовить")
        compose.mainClock.advanceTimeBy(1_000)
        shot("19-shuba-ru")
    }
}

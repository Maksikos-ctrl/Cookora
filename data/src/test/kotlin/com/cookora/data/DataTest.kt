package com.cookora.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cookora.data.demo.ChefReplyParser
import com.cookora.data.demo.DemoChef
import com.cookora.data.local.ContentSource
import com.cookora.data.local.CookoraDatabase
import com.cookora.data.local.FavoriteEntity
import com.cookora.data.local.ShoppingEntity
import com.cookora.data.remote.ChatRequestDto
import com.cookora.data.remote.ChefStream
import com.cookora.data.remote.ContextDto
import com.cookora.data.remote.merge
import com.cookora.data.repository.Polyline
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.Country
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.model.UserPreferences
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class DataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val source = ContentSource(context)

    private val phrases = object : DemoPhrases {
        override val overSalted = "salted"
        override val burnt = "burnt"
        override val pantry = "pantry"
        override val fallback = "fallback"
        override fun substitute(ingredient: String, options: String) = "$ingredient -> $options"
        override fun currentStep(number: Int, text: String) = "step $number"
    }

    @Test fun `every language has every recipe, step and ingredient`() {
        ContentSource.LANGUAGES.forEach { language ->
            val content = source.load(language)
            assertEquals(language, 100, content.recipes.size)
            content.recipes.forEach { recipe ->
                assertTrue("$language ${recipe.id}", recipe.steps.size >= 4 && recipe.steps.all { it.text.isNotBlank() })
                assertTrue(recipe.nutritionPerServing.kcal in 150.0..1000.0)
                assertTrue(BudgetCalculator.estimate(recipe, emptyList(), Country.SK).unpriced.isEmpty())
            }
        }
        assertEquals("en", source.load("ja-JP").let { if (it.recipes.first().title == "Creamy Mushroom Pasta") "en" else "?" })
    }

    @Test fun `reply markers are removed, also when only half has arrived`() {
        val reply = ChefReplyParser.parse("Boil it.\n[[timer:300]]\n[[recipe:pasta]]")
        assertEquals("Boil it.", reply.text)
        assertEquals(300, reply.timerSeconds)
        assertEquals(listOf("pasta"), reply.recipeIds)
        assertEquals("Boil it.", ChefReplyParser.parse("Boil it.\n[[tim").text)
        assertEquals("Boil it.", ChefReplyParser.parse("Boil it.\n[[timer:3]").text)
    }

    @Test fun `demo chef understands questions in several languages`() {
        val chef = DemoChef(phrases)
        fun ask(question: String, language: String, preferences: UserPreferences = UserPreferences()) = source.load(language)
            .let { chef.answer(question, ChefContext(languageTag = language, preferences = preferences), it.recipes, it.ingredients) }
        assertEquals("salted", ask("Я пересолил суп", "ru").text)
        assertTrue(ask("Чем заменить сливки?", "ru").text.startsWith("Сливки ->"))
        assertTrue(ask("Náhrada smotany", "sk").text.contains("->"))
        assertEquals(3, ask("What can I cook now?", "en").recipeIds.size)
        val milkFree = ask("Substitute for cream", "en", UserPreferences(allergens = setOf(Allergen.MILK)))
        assertFalse(milkFree.text, milkFree.text.contains("yogurt", ignoreCase = true))
    }

    @Test fun `newest change wins and deletions are not resurrected`() {
        val local = listOf(FavoriteEntity("a", 10), FavoriteEntity("b", 30, deleted = true), FavoriteEntity("old", 1, deleted = true))
        val remote = listOf(FavoriteEntity("a", 20, deleted = true), FavoriteEntity("b", 5), FavoriteEntity("c", 7))
        val merged = merge(local, remote, tombstonesSince = 3).associateBy { it.recipeId }
        assertTrue(merged.getValue("a").deleted)
        assertTrue(merged.getValue("b").deleted)
        assertFalse(merged.getValue("c").deleted)
        assertFalse("old" in merged)
    }

    @Test fun `bought items move into the pantry`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, CookoraDatabase::class.java).build()
        fun row(id: Long, checked: Boolean) = ShoppingEntity(id, "milk", "Milk", "", IngredientCategory.DAIRY, 500.0, 1.0, checked, 1)
        db.kitchen().upsertShopping(listOf(row(1, true), row(2, false)))
        assertEquals(1, db.kitchen().moveCheckedToPantry(5))
        assertEquals(listOf(2L), db.kitchen().shopping().first().map { it.id })
        assertEquals(500.0, db.kitchen().pantry().first().single().grams, 0.0)
        db.close()
    }

    @Test fun `stream delivers text and reports a cut-off answer`() {
        val server = MockWebServer().apply { start() }
        fun respond(body: String) = server.enqueue(
            MockResponse.Builder().addHeader("Content-Type", "text/event-stream").body(body).build(),
        )
        val stream = ChefStream(OkHttpClient(), server.url("/"), Json)
        val request = ChatRequestDto(emptyList(), ContextDto("en"))
        val delta = "event: delta\ndata: {\"text\":\"Hi\"}\n\n"

        respond("$delta${delta}event: done\ndata: {}\n\n")
        assertEquals(listOf("Hi", "Hi"), runBlocking { stream.chat(request).toList() })
        respond(delta)
        assertThrows(IOException::class.java) { runBlocking { stream.chat(request).toList() } }
        server.close()
    }

    @Test fun `polyline from Google's documentation decodes`() {
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].latitude, 1e-6)
        assertEquals(-126.453, points[2].longitude, 1e-6)
    }
}

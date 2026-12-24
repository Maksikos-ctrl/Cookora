package com.cookora.ui.cook

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.cookora.R
import com.cookora.data.LanguageProvider
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.model.DiaryEntry
import com.cookora.domain.model.DishFeedback
import com.cookora.domain.model.Recipe
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.platform.Photos
import com.cookora.ui.MessageEffect
import com.cookora.ui.components.DemoBanner
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.ProgressRing
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.dishBrush
import com.cookora.ui.components.dishPhoto
import com.cookora.ui.messageRes
import com.cookora.ui.theme.Brand
import com.cookora.ui.theme.LocalMotion
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FinishState(
    val recipe: Recipe? = null,
    val photo: String? = null,
    val rating: Int = 5,
    val note: String = "",
    val reviewing: Boolean = false,
    val feedback: DishFeedback? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: Int? = null,
)

@HiltViewModel
class FinishViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val cooking: CookingRepository,
    private val journey: JourneyRepository,
    private val pantry: PantryRepository,
    private val preferences: PreferencesRepository,
    private val chef: ChefRepository,
    private val language: LanguageProvider,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val servings: Int = checkNotNull(saved["servings"])
    private val mutableState = MutableStateFlow(FinishState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val recipe = recipes.recipe(id).first()?.scaledTo(servings)
            mutableState.update { it.copy(recipe = recipe) }
        }
    }

    fun change(transform: (FinishState) -> FinishState) = mutableState.update(transform)

    fun setPhoto(path: String) = mutableState.update { if (it.photo == path) it else it.copy(photo = path, feedback = null) }

    fun review() {
        val current = state.value
        val photo = current.photo ?: return
        mutableState.update { it.copy(reviewing = true) }
        viewModelScope.launch {
            try {
                val feedback = chef.reviewDish(File(photo), current.recipe, language.languageTag())
                mutableState.update { it.copy(reviewing = false, feedback = feedback) }
            } catch (error: Exception) {
                val message = error.messageRes()
                mutableState.update { it.copy(reviewing = false, error = message) }
            }
        }
    }

    fun save() {
        val current = state.value
        val recipe = current.recipe ?: return
        if (current.saving) return
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val now = Instant.now()
            val started = cooking.session.first()?.startedAt
            // A session left open for days says nothing about the real cooking time.
            val minutes = started?.let { Duration.between(it, now).toMinutes().toInt() }
                ?.takeIf { it in 1..recipe.totalMinutes * 3 } ?: recipe.totalMinutes
            journey.add(
                DiaryEntry(
                    recipeId = recipe.id,
                    recipeTitle = recipe.title,
                    cookedAt = now,
                    rating = current.rating,
                    note = current.note.trim(),
                    photoPath = current.photo,
                    costEur = BudgetCalculator.estimate(recipe, emptyList(), preferences.preferences.first().country).usedAverage,
                    servings = recipe.servings,
                    kcalPerServing = recipe.nutritionPerServing.kcal.roundToInt(),
                    minutes = minutes,
                    cuisine = recipe.cuisine,
                ),
            )
            pantry.consume(recipe)
            cooking.saveSession(null)
            mutableState.update { it.copy(saving = false, saved = true) }
        }
    }
}

@Composable
fun FinishScreen(photo: String?, onCamera: () -> Unit, onDone: () -> Unit, viewModel: FinishViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(photo) { photo?.let(viewModel::setPhoto) }
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    MessageEffect(state.error) { viewModel.change { it.copy(error = null) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { viewModel.setPhoto(Photos.import(context, uri).path) }
    }
    val recipe = state.recipe ?: return

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).imePadding().verticalScroll(rememberScrollState()).systemBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Mascot(MascotMood.CELEBRATING, Modifier.size(200.dp))
            Text(stringResource(R.string.finish_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Text(
                stringResource(R.string.finish_text), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            ShareableCard(recipe, state.photo, state.rating, state.feedback?.overall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.take_photo), onCamera, Modifier.weight(1f), Icons.Rounded.PhotoCamera)
                SecondaryButton(
                    stringResource(R.string.pantry_photo),
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.weight(1f), Icons.Rounded.PhotoLibrary,
                )
            }
            if (state.photo != null && state.feedback == null) {
                PrimaryButton(
                    stringResource(R.string.review_dish), viewModel::review, Modifier.fillMaxWidth(), Icons.Rounded.AutoAwesome,
                    loading = state.reviewing,
                )
            }
            state.feedback?.let { Feedback(it) }
            Rating(state.rating) { value -> viewModel.change { it.copy(rating = value) } }
            OutlinedTextField(
                state.note, { text -> viewModel.change { it.copy(note = text.take(1000)) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.note_hint)) }, minLines = 2, shape = MaterialTheme.shapes.medium,
            )
            PrimaryButton(stringResource(R.string.save_to_diary), viewModel::save, Modifier.fillMaxWidth(), loading = state.saving)
        }
        if (!LocalMotion.current.reduced) {
            val confetti by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.confetti))
            LottieAnimation(confetti, Modifier.fillMaxWidth().aspectRatio(1f))
        }
    }
}

/** The card is recorded into a graphics layer, so what is shared is exactly what is on the screen. */
@Composable
fun ShareableCard(recipe: Recipe, photo: String?, rating: Int, score: Int?, modifier: Modifier = Modifier) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val caption = "${recipe.title} · ${stringResource(R.string.cooked_with)}"
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DishCard(
            recipe, photo, rating, score,
            Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
        )
        SecondaryButton(
            stringResource(R.string.share),
            { scope.launch { Photos.share(context, layer.toImageBitmap().asAndroidBitmap(), caption) } },
            Modifier.fillMaxWidth(), Icons.Rounded.Share,
        )
    }
}

@Composable
private fun DishCard(recipe: Recipe, photo: String?, rating: Int, score: Int?, modifier: Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(0.85f).clip(MaterialTheme.shapes.extraLarge).background(Brand.ForestDeep)) {
        Box(Modifier.fillMaxSize().background(dishBrush(recipe)))
        if (photo != null) {
            AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val frame = if (dishPhoto(recipe.id) != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(1f)
            DishImage(recipe, frame, 20.dp)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Brand.Ink.copy(alpha = 0.92f))))
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row { repeat(5) { Icon(if (it < rating) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, tint = Brand.Apricot) } }
            Text(recipe.title, color = Color.White, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.cooked_with), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
        }
        if (score != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(18.dp).size(64.dp).clip(MaterialTheme.shapes.medium).background(Brand.Apricot),
                contentAlignment = Alignment.Center,
            ) { Text(score.toString(), color = Brand.ForestDeep, style = MaterialTheme.typography.headlineMedium) }
        }
    }
}

@Composable
private fun Rating(rating: Int, onRate: (Int) -> Unit) {
    val label = stringResource(R.string.your_rating)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row {
            (1..5).forEach { value ->
                IconButton({ onRate(value) }, Modifier.size(54.dp)) {
                    Icon(
                        if (value <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder, "$label: $value",
                        Modifier.size(38.dp), tint = Brand.Apricot,
                    )
                }
            }
        }
    }
}

@Composable
private fun Feedback(feedback: DishFeedback) {
    GlassCard(Modifier.fillMaxWidth()) {
        if (feedback.isDemo) DemoBanner(stringResource(R.string.demo_vision), Modifier.padding(bottom = 12.dp))
        Text(feedback.summary, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Score(R.string.review_appearance, feedback.appearance, Modifier.weight(1f))
            Score(R.string.review_color, feedback.color, Modifier.weight(1f))
            Score(R.string.review_texture, feedback.texture, Modifier.weight(1f))
            Score(R.string.review_presentation, feedback.presentation, Modifier.weight(1f))
        }
        if (feedback.improvements.isNotEmpty()) {
            Text(stringResource(R.string.review_improve), style = MaterialTheme.typography.titleMedium)
            feedback.improvements.forEach { Text("• $it", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium) }
        }
        Text(
            stringResource(R.string.photo_safety), Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Score(label: Int, value: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ProgressRing(value / 100f, Modifier.size(58.dp), stroke = 6.dp) { Text(value.toString(), style = MaterialTheme.typography.titleSmall) }
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

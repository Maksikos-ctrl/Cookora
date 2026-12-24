package com.cookora.ui.recipe

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.data.LanguageProvider
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.GeneratorRequest
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.ui.MessageEffect
import com.cookora.ui.components.DemoBanner
import com.cookora.ui.components.Pill
import com.cookora.ui.components.Stepper
import com.cookora.ui.components.TopBar
import com.cookora.ui.home.toggle
import com.cookora.ui.messageRes
import com.cookora.ui.money
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GeneratorForm(
    val wishes: String = "",
    val picked: Set<Ingredient> = emptySet(),
    val usePantry: Boolean = true,
    val maxMinutes: Int? = null,
    val maxBudgetEur: Double? = null,
    val servings: Int = 2,
    val working: Boolean = false,
    val error: Int? = null,
    val createdId: String? = null,
)

@HiltViewModel
class GeneratorViewModel @Inject constructor(
    private val chef: ChefRepository,
    private val pantry: PantryRepository,
    private val preferences: PreferencesRepository,
    private val language: LanguageProvider,
    recipes: RecipeRepository,
) : ViewModel() {
    val isDemo = chef.isDemo
    private val mutableForm = MutableStateFlow(GeneratorForm())
    val form = mutableForm.asStateFlow()

    /** Fresh products are what people choose a dish by. Oil and salt are not worth a button. */
    val suggestions = recipes.ingredients()
        .map { all -> all.filter { it.category !in setOf(IngredientCategory.PANTRY, IngredientCategory.HERBS, IngredientCategory.OTHER) } }
        .stateWhileVisible(this, emptyList())

    init {
        viewModelScope.launch {
            val servings = preferences.preferences.first().servings
            mutableForm.update { it.copy(servings = servings) }
        }
    }

    fun change(transform: (GeneratorForm) -> GeneratorForm) = mutableForm.update(transform)

    fun create() {
        val form = mutableForm.value
        if (form.working) return
        mutableForm.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                val recipe = chef.generateRecipe(
                    GeneratorRequest(
                        wishes = (listOf(form.wishes.trim()) + form.picked.map { it.name }).filter { it.isNotEmpty() }.joinToString(),
                        maxMinutes = form.maxMinutes,
                        maxBudgetEur = form.maxBudgetEur,
                        usePantry = form.usePantry,
                        servings = form.servings,
                    ),
                    ChefContext(
                        pantry = pantry.items.first(),
                        preferences = preferences.preferences.first(),
                        languageTag = language.languageTag(),
                    ),
                )
                mutableForm.update { it.copy(working = false, createdId = recipe.id) }
            } catch (error: Exception) {
                val message = error.messageRes()
                mutableForm.update { it.copy(working = false, error = message) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneratorScreen(onBack: () -> Unit, onRecipe: (String) -> Unit, viewModel: GeneratorViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    LaunchedEffect(form.createdId) { form.createdId?.let(onRecipe) }
    MessageEffect(form.error) { viewModel.change { it.copy(error = null) } }

    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.gen_title), onBack)
        if (form.working) {
            Column(Modifier.weight(1f), Arrangement.Center, Alignment.CenterHorizontally) {
                Mascot(MascotMood.COOKING, Modifier.size(300.dp))
                Text(stringResource(R.string.gen_working), style = MaterialTheme.typography.headlineMedium)
            }
            return@Column
        }
        Column(
            Modifier.weight(1f).widthIn(max = 760.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (viewModel.isDemo) DemoBanner(stringResource(R.string.demo_generator))
            Text(stringResource(R.string.gen_wishes), style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                form.wishes, { text -> viewModel.change { it.copy(wishes = text.take(500)) } }, Modifier.fillMaxWidth(),
                minLines = 2, shape = MaterialTheme.shapes.medium, placeholder = { Text(stringResource(R.string.search_hint)) },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { item ->
                    Pill(item.name, item in form.picked, { viewModel.change { it.copy(picked = it.picked.toggle(item)) } }, emoji = item.emoji)
                }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(form.usePantry, role = Role.Switch) { on -> viewModel.change { it.copy(usePantry = on) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.gen_use_pantry), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(form.usePantry, null)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = stringResource(R.string.servings)
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Stepper(form.servings, { value -> viewModel.change { it.copy(servings = value) } }, 1..12, label)
            }
            Text(stringResource(R.string.gen_time), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(20, 40, 60).forEach { minutes ->
                    Pill(
                        stringResource(R.string.minutes_short, minutes), form.maxMinutes == minutes,
                        { viewModel.change { it.copy(maxMinutes = if (it.maxMinutes == minutes) null else minutes) } },
                    )
                }
            }
            Text(stringResource(R.string.gen_budget), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5.0, 10.0, 20.0).forEach { budget ->
                    Pill(
                        money(budget), form.maxBudgetEur == budget,
                        { viewModel.change { it.copy(maxBudgetEur = if (it.maxBudgetEur == budget) null else budget) } },
                    )
                }
            }
        }
        SwipeButton(
            stringResource(R.string.gen_create), viewModel::create,
            Modifier.widthIn(max = 760.dp).padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
        )
    }
}

/** Drag the knob to the end to confirm. A tap or a screen reader click works too. */
@Composable
private fun SwipeButton(text: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val position = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(68.dp).clip(CircleShape).background(Brand.action).clickable(role = Role.Button, onClick = onConfirm),
        contentAlignment = Alignment.CenterStart,
    ) {
        val limit = with(LocalDensity.current) { (maxWidth - 68.dp).toPx() }
        Text(text, Modifier.fillMaxWidth(), color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Box(
            Modifier
                .offset { IntOffset(position.value.roundToInt(), 0) }
                .draggable(
                    rememberDraggableState { delta -> scope.launch { position.snapTo((position.value + delta).coerceIn(0f, limit)) } },
                    Orientation.Horizontal,
                    onDragStopped = {
                        if (position.value > limit * 0.8f) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onConfirm()
                        }
                        position.animateTo(0f)
                    },
                )
                .padding(6.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(Brand.Apricot),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Brand.ForestDeep) }
    }
}

package com.cookora.ui.cook

import android.Manifest
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.logic.VoiceCommand
import com.cookora.domain.logic.VoiceCommandParser
import com.cookora.domain.model.CookingSession
import com.cookora.domain.model.CookingTimer
import com.cookora.domain.model.Recipe
import com.cookora.domain.model.RecipeStep
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.platform.AppLanguage
import com.cookora.platform.Listener
import com.cookora.platform.Speaker
import com.cookora.ui.amount
import com.cookora.ui.components.ProgressLine
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.Skeleton
import com.cookora.ui.components.StepScene
import com.cookora.ui.components.Tag
import com.cookora.ui.components.TopBar
import com.cookora.ui.clock
import com.cookora.ui.rememberWithPermission
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.temperature
import com.cookora.ui.theme.Brand
import com.cookora.ui.theme.LocalMotion
import com.cookora.ui.theme.LocalPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class CookState(val recipe: Recipe, val step: Int, val timers: List<CookingTimer>) {
    val current: RecipeStep get() = recipe.steps[step]
    val isLast: Boolean get() = step == recipe.steps.lastIndex
}

@HiltViewModel
class CookViewModel @Inject constructor(
    saved: SavedStateHandle,
    recipes: RecipeRepository,
    private val cooking: CookingRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val servings: Int = checkNotNull(saved["servings"])

    val state = combine(recipes.recipe(id), cooking.session, cooking.timers) { recipe, session, timers ->
        if (recipe == null || session?.recipeId != id) return@combine null
        val scaled = recipe.scaledTo(session.servings)
        CookState(scaled, session.stepIndex.coerceIn(scaled.steps.indices), timers)
    }.stateWhileVisible<CookState?>(this, null)

    init {
        // An interrupted session of the same dish goes on where it stopped.
        viewModelScope.launch {
            val session = cooking.session.first()
            if (session?.recipeId != id) {
                cooking.saveSession(CookingSession(id, servings, 0, Instant.now()))
            } else if (session.servings != servings) {
                cooking.saveSession(session.copy(servings = servings))
            }
        }
    }

    fun move(by: Int) {
        viewModelScope.launch {
            val steps = state.value?.recipe?.steps ?: return@launch
            val session = cooking.session.first() ?: return@launch
            cooking.saveSession(session.copy(stepIndex = (session.stepIndex + by).coerceIn(steps.indices)))
        }
    }

    fun startTimer() {
        val state = state.value ?: return
        val seconds = state.current.timerSeconds ?: return
        viewModelScope.launch { cooking.startTimer(state.current.text, seconds) }
    }

    fun toggleTimer(timer: CookingTimer) {
        viewModelScope.launch { if (timer.isRunning) cooking.pauseTimer(timer.id) else cooking.resumeTimer(timer.id) }
    }

    fun cancelTimer(timer: CookingTimer) {
        viewModelScope.launch { cooking.cancelTimer(timer.id) }
    }

    fun setReadAloud(on: Boolean) {
        viewModelScope.launch { preferences.update { it.copy(voiceGuidance = on) } }
    }
}

@Composable
fun CookScreen(
    photo: String?,
    onPhotoTaken: (String) -> Unit,
    onBack: () -> Unit,
    onAskChef: () -> Unit,
    onCamera: () -> Unit,
    onFinish: (String, Int) -> Unit,
    viewModel: CookViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(photo) { photo?.let(onPhotoTaken) }
    KeepScreenOn()
    val ready = state
    if (ready == null) {
        Skeleton(Modifier.fillMaxSize().padding(24.dp))
        return
    }
    val readAloud = LocalPreferences.current.voiceGuidance
    val speaker = rememberSpeaker()
    LaunchedEffect(ready.step, readAloud) { if (readAloud) speaker.say(ready.current.text) else speaker.stop() }

    val haptics = LocalHapticFeedback.current
    val next = {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (ready.isLast) onFinish(ready.recipe.id, ready.recipe.servings) else viewModel.move(1)
    }
    val startTimer = rememberTimerStarter(viewModel::startTimer)
    var listening by remember { mutableStateOf(false) }
    val listen = rememberWithPermission(Manifest.permission.RECORD_AUDIO, R.string.microphone_needed) { listening = true }
    VoiceControl(listening, { listening = false }) { command ->
        when (command) {
            VoiceCommand.NEXT -> next()
            VoiceCommand.PREVIOUS -> viewModel.move(-1)
            VoiceCommand.REPEAT -> speaker.say(ready.current.text)
            VoiceCommand.START_TIMER -> viewModel.startTimer()
            VoiceCommand.STOP_TIMER -> ready.timers.lastOrNull()?.let(viewModel::cancelTimer)
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(ready.recipe.title, onBack) {
            RoundIconButton(
                Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.read_aloud), { viewModel.setReadAloud(!readAloud) }, active = readAloud,
            )
            RoundIconButton(
                Icons.Rounded.Mic, stringResource(R.string.voice_control), { if (listening) listening = false else listen() }, active = listening,
            )
        }
        Column(Modifier.weight(1f).widthIn(max = 760.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            StepProgress(ready)
            if (listening) {
                Text(
                    stringResource(R.string.voice_listening), Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall,
                )
            }
            StepPages(ready, startTimer)
            TimerList(ready.timers, viewModel::toggleTimer, viewModel::cancelTimer, Modifier.padding(vertical = 14.dp))
        }
        Controls(ready, { viewModel.move(-1) }, next, onAskChef, onCamera)
    }
}

@Composable
private fun StepProgress(state: CookState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.step_of, state.step + 1, state.recipe.steps.size),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
        )
        ProgressLine((state.step + 1f) / state.recipe.steps.size, Modifier.height(8.dp))
    }
}

@Composable
private fun StepPages(state: CookState, onStartTimer: () -> Unit) {
    val reduced = LocalMotion.current.reduced
    AnimatedContent(
        state.step,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 2 * side } + fadeIn()) togetherWith (slideOutHorizontally { -it / 2 * side } + fadeOut())
            }
        },
        label = "step",
    ) { index ->
        val step = state.recipe.steps[index.coerceIn(state.recipe.steps.indices)]
        val used = state.recipe.ingredients.filter { it.ingredient.id in step.ingredientIds }
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StepScene(
                step.action, used.take(4).map { it.ingredient.emoji },
                Modifier.fillMaxWidth().height(250.dp).clip(MaterialTheme.shapes.extraLarge),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Brand.action), contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Text(step.text, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            }
            if (used.isNotEmpty()) {
                Text(
                    used.map { "${it.ingredient.emoji} ${it.ingredient.name} ${amount(it)}" }.joinToString("   "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            step.temperatureC?.let { Tag("🌡️ " + temperature(it)) }
            step.doneWhen?.let { Hint("👀", stringResource(R.string.done_when), it, MaterialTheme.colorScheme.secondaryContainer) }
            step.tip?.let { Hint("💡", stringResource(R.string.tip), it, MaterialTheme.colorScheme.primaryContainer) }
            val seconds = step.timerSeconds
            if (seconds != null && state.timers.none { it.label == step.text }) {
                SecondaryButton(
                    "${stringResource(R.string.timer_start)} · ${clock(seconds)}", onStartTimer, Modifier.fillMaxWidth(), Icons.Rounded.Timer,
                )
            }
        }
    }
}

@Composable
private fun Hint(emoji: String, title: String, text: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(emoji, style = MaterialTheme.typography.titleLarge)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Controls(state: CookState, onPrevious: () -> Unit, onNext: () -> Unit, onAskChef: () -> Unit, onCamera: () -> Unit) {
    Column(
        Modifier.widthIn(max = 760.dp).padding(horizontal = 20.dp, vertical = 10.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.ask_chef), onAskChef, Modifier.weight(1f), Icons.AutoMirrored.Rounded.Chat)
            SecondaryButton(stringResource(R.string.take_photo), onCamera, Modifier.weight(1f), Icons.Rounded.PhotoCamera)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.previous), onPrevious, Modifier.weight(1f), enabled = state.step > 0)
            Button(
                onNext,
                Modifier.weight(1.5f).heightIn(min = 60.dp),
                colors = ButtonDefaults.buttonColors(Brand.Apricot, Brand.ForestDeep),
            ) {
                Text(
                    stringResource(if (state.isLast) R.string.finish else R.string.next),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.release() } }
    return speaker
}

/** Listens only while the screen is in front. */
@Composable
private fun VoiceControl(active: Boolean, onStopped: () -> Unit, onCommand: (VoiceCommand) -> Unit) {
    val context = LocalContext.current
    val command by rememberUpdatedState(onCommand)
    val stopped by rememberUpdatedState(onStopped)
    LifecycleResumeEffect(active) {
        val listener = Listener(
            context,
            continuous = true,
            onPhrase = { phrase -> VoiceCommandParser.parse(phrase, AppLanguage.locale().toLanguageTag())?.let { command(it) } },
            onStopped = { stopped() },
        )
        if (active && !listener.start()) stopped()
        onPauseOrDispose { listener.stop() }
    }
}

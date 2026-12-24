package com.cookora.ui.chef

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.cookora.R
import com.cookora.data.LanguageProvider
import com.cookora.domain.model.ChatMessage
import com.cookora.domain.model.ChatRole
import com.cookora.domain.model.ChefContext
import com.cookora.domain.model.Recipe
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.platform.Listener
import com.cookora.platform.Photos
import com.cookora.ui.MessageEffect
import com.cookora.ui.clock
import com.cookora.ui.components.DemoBanner
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.Pill
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.Tag
import com.cookora.ui.components.dishBrush
import com.cookora.ui.cook.rememberTimerStarter
import com.cookora.ui.messageRes
import com.cookora.ui.rememberWithPermission
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is being cooked right now, so the chef does not have to ask. */
data class CookingNow(val recipe: Recipe, val step: Int)

data class ChefState(val messages: List<ChatMessage>, val recipes: Map<String, Recipe>, val cooking: CookingNow?)

/** [partial] is null when nothing is being answered and empty while the chef is thinking. */
data class ChefInput(val photo: String? = null, val partial: String? = null, val error: Int? = null)

@HiltViewModel
class ChefViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val chef: ChefRepository,
    private val cooking: CookingRepository,
    private val pantry: PantryRepository,
    private val preferences: PreferencesRepository,
    private val language: LanguageProvider,
    recipes: RecipeRepository,
) : ViewModel() {
    val isDemo = chef.isDemo
    private val mutableInput = MutableStateFlow(ChefInput(photo = saved["photo"]))
    val input = mutableInput.asStateFlow()

    val state = combine(chef.history, recipes.recipes, cooking.session) { messages, all, session ->
        val byId = all.associateBy { it.id }
        val current = session?.let { byId[it.recipeId]?.let { recipe -> CookingNow(recipe.scaledTo(session.servings), session.stepIndex) } }
        ChefState(messages, byId, current)
    }.stateWhileVisible(this, ChefState(emptyList(), emptyMap(), null))

    fun attach(photo: String?) = mutableInput.update { it.copy(photo = photo) }

    fun errorShown() = mutableInput.update { it.copy(error = null) }

    fun send(text: String): Boolean {
        val current = input.value
        if (current.partial != null || (text.isBlank() && current.photo == null)) return false
        mutableInput.update { ChefInput(partial = "") }
        viewModelScope.launch {
            try {
                val now = state.value.cooking
                val context = ChefContext(
                    recipe = now?.recipe,
                    stepIndex = now?.step,
                    pantry = pantry.items.first(),
                    preferences = preferences.preferences.first(),
                    languageTag = language.languageTag(),
                )
                chef.ask(text.trim(), current.photo?.let(::File), context).collect { partial ->
                    mutableInput.update { it.copy(partial = partial) }
                }
                mutableInput.update { it.copy(partial = null) }
            } catch (error: Exception) {
                val message = error.messageRes()
                mutableInput.update { it.copy(partial = null, error = message) }
            }
        }
        return true
    }

    fun startTimer(label: String, seconds: Int) {
        viewModelScope.launch { cooking.startTimer(label, seconds) }
    }

    fun clear() {
        viewModelScope.launch { chef.clearHistory() }
    }
}

@Composable
fun ChefScreen(
    photo: String?,
    onPhotoTaken: () -> Unit,
    onCamera: () -> Unit,
    onRecipe: (String) -> Unit,
    onGenerate: () -> Unit,
    viewModel: ChefViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val input by viewModel.input.collectAsStateWithLifecycle()
    LaunchedEffect(photo) {
        if (photo != null) {
            viewModel.attach(photo)
            onPhotoTaken()
        }
    }
    MessageEffect(input.error, viewModel::errorShown)

    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Header(viewModel, state, input)
        Conversation(state, input, viewModel, onRecipe, Modifier.weight(1f).widthIn(max = 760.dp))
        if (state.messages.isEmpty()) Suggestions(viewModel::send, onGenerate)
        Composer(input, viewModel::attach, viewModel::send, onCamera, Modifier.widthIn(max = 760.dp))
    }
}

@Composable
private fun Header(viewModel: ChefViewModel, state: ChefState, input: ChefInput) {
    Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.messages.isNotEmpty()) {
                Mascot(if (input.partial == null) MascotMood.GREETING else MascotMood.THINKING, Modifier.size(72.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.chef_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                state.cooking?.let {
                    Text(
                        stringResource(R.string.chef_context, it.recipe.title, it.step + 1),
                        color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.messages.isNotEmpty()) {
                RoundIconButton(Icons.Rounded.DeleteSweep, stringResource(R.string.clear_history), viewModel::clear)
            }
        }
        if (viewModel.isDemo) DemoBanner(stringResource(R.string.demo_chef))
    }
}

@Composable
private fun Conversation(state: ChefState, input: ChefInput, viewModel: ChefViewModel, onRecipe: (String) -> Unit, modifier: Modifier) {
    val list = rememberLazyListState()
    val count = state.messages.size + if (input.partial != null) 1 else 0
    LaunchedEffect(count, input.partial?.length) { if (count > 0) list.scrollToItem(count, Int.MAX_VALUE / 2) }
    LazyColumn(modifier, list, PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("hello") {
            if (state.messages.isEmpty()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mascot(if (input.partial == null) MascotMood.GREETING else MascotMood.THINKING, Modifier.size(240.dp))
                    ChefBubble(stringResource(R.string.chef_hello))
                }
            }
        }
        items(state.messages, key = { it.id }) { message ->
            if (message.role == ChatRole.USER) UserBubble(message) else ChefMessage(message, state.recipes, onRecipe, viewModel::startTimer)
        }
        input.partial?.let { partial -> item("partial") { ChefBubble(partial.ifEmpty { "…" }, live = true) } }
    }
}

@Composable
private fun UserBubble(message: ChatMessage) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(24.dp, 24.dp, 6.dp, 24.dp)).background(Brand.action).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            message.imagePath?.let {
                AsyncImage(it, null, Modifier.size(200.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
            }
            if (message.text.isNotEmpty()) Text(message.text, color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ChefBubble(text: String, live: Boolean = false) {
    Text(
        text,
        Modifier
            .widthIn(max = 340.dp)
            .clip(RoundedCornerShape(6.dp, 24.dp, 24.dp, 24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .then(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .padding(16.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun ChefMessage(message: ChatMessage, recipes: Map<String, Recipe>, onRecipe: (String) -> Unit, onTimer: (String, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (message.text.isNotEmpty()) ChefBubble(message.text)
        val shown = message.recipeIds.mapNotNull(recipes::get)
        if (shown.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(shown) { ChatRecipe(it) { onRecipe(it.id) } } }
        }
        message.timerSeconds?.let { seconds ->
            val label = stringResource(R.string.timer)
            val start = rememberTimerStarter { onTimer(label, seconds) }
            SecondaryButton("${stringResource(R.string.timer_start)} · ${clock(seconds)}", start, icon = Icons.Rounded.Timer)
        }
    }
}

@Composable
private fun ChatRecipe(recipe: Recipe, onClick: () -> Unit) {
    Row(
        Modifier.widthIn(max = 290.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DishImage(recipe, Modifier.background(dishBrush(recipe)).size(100.dp).padding(6.dp))
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Tag(stringResource(R.string.minutes_short, recipe.totalMinutes))
        }
    }
}

@Composable
private fun Suggestions(onSend: (String) -> Boolean, onGenerate: () -> Unit) {
    val questions = listOf(R.string.suggest_pantry, R.string.suggest_salty, R.string.suggest_substitute).map { stringResource(it) }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pill(stringResource(R.string.home_generate), false, onGenerate, emoji = "✨") }
        items(questions) { Pill(it, false, { onSend(it) }) }
    }
}

@Composable
private fun Composer(input: ChefInput, onAttach: (String?) -> Unit, onSend: (String) -> Boolean, onCamera: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { onAttach(Photos.import(context, uri).path) }
    }
    var listening by remember { mutableStateOf(false) }
    val listener = remember {
        Listener(context, continuous = false, onPhrase = { text = "$text $it".trim() }, onStopped = { listening = false })
    }
    DisposableEffect(listener) { onDispose { listener.stop() } }
    val speak = rememberWithPermission(Manifest.permission.RECORD_AUDIO, R.string.microphone_needed) { listening = listener.start() }

    Column(modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        input.photo?.let { photo ->
            Box {
                AsyncImage(photo, null, Modifier.size(92.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                RoundIconButton(Icons.Rounded.Close, stringResource(R.string.delete), { onAttach(null) }, Modifier.align(Alignment.TopEnd), size = 32.dp)
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundIconButton(Icons.Rounded.PhotoCamera, stringResource(R.string.take_photo), onCamera)
            RoundIconButton(
                Icons.Rounded.PhotoLibrary, stringResource(R.string.pantry_photo),
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            )
            OutlinedTextField(
                text, { text = it.take(2000) }, Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                maxLines = 4,
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
            if (text.isBlank() && input.photo == null) {
                RoundIconButton(Icons.Rounded.Mic, stringResource(R.string.speak), { if (listening) listener.stop().also { listening = false } else speak() }, active = listening)
            } else {
                RoundIconButton(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), { if (onSend(text)) text = "" }, active = true)
            }
        }
    }
}

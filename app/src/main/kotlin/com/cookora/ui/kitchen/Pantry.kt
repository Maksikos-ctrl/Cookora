package com.cookora.ui.kitchen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.data.LanguageProvider
import com.cookora.domain.model.DetectedIngredient
import com.cookora.domain.model.Ingredient
import com.cookora.domain.model.PantryItem
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.platform.Photos
import com.cookora.ui.MessageEffect
import com.cookora.ui.components.DemoBanner
import com.cookora.ui.components.EmptyState
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.TopBar
import com.cookora.ui.date
import com.cookora.ui.messageRes
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import com.cookora.ui.weight
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PantryWork(
    val busy: Boolean = false,
    /** A product being typed in or corrected. Nothing is stored before the user saves it. */
    val draft: PantryItem? = null,
    val detected: List<DetectedIngredient>? = null,
    val message: Int? = null,
)

@HiltViewModel
class PantryViewModel @Inject constructor(
    private val pantry: PantryRepository,
    private val chef: ChefRepository,
    private val language: LanguageProvider,
    recipes: RecipeRepository,
) : ViewModel() {
    val isDemo = chef.isDemo
    val items = pantry.items.map { all -> all.sortedBy { it.expiresOn ?: LocalDate.MAX } }.stateWhileVisible<List<PantryItem>?>(this, null)
    val catalog = recipes.ingredients().stateWhileVisible(this, emptyList())
    private val mutableWork = MutableStateFlow(PantryWork())
    val work = mutableWork.asStateFlow()

    fun edit(item: PantryItem?) = mutableWork.update { it.copy(draft = item) }

    fun dismissDetected() = mutableWork.update { it.copy(detected = null) }

    fun messageShown() = mutableWork.update { it.copy(message = null) }

    fun save(items: List<PantryItem>) {
        mutableWork.update { it.copy(draft = null, detected = null) }
        viewModelScope.launch { items.forEach { pantry.upsert(it) } }
    }

    fun delete(id: Long) {
        viewModelScope.launch { pantry.delete(id) }
    }

    fun lookup(barcode: String) = work {
        val found = pantry.lookupBarcode(barcode)
        if (found != null) it.copy(draft = found) else it.copy(draft = EMPTY_ITEM, message = R.string.pantry_not_found)
    }

    fun detect(photo: String) = work { state ->
        val file = File(photo)
        try {
            state.copy(detected = chef.detectIngredients(file, language.languageTag()))
        } finally {
            // A fridge photo is only needed for recognition.
            file.delete()
        }
    }

    private fun work(block: suspend (PantryWork) -> PantryWork) {
        mutableWork.update { it.copy(busy = true) }
        viewModelScope.launch {
            mutableWork.value = try {
                block(mutableWork.value).copy(busy = false)
            } catch (error: Exception) {
                PantryWork(message = error.messageRes())
            }
        }
    }

    companion object {
        val EMPTY_ITEM = PantryItem(ingredientId = null, name = "", emoji = "🥫", grams = 0.0)
    }
}

@Composable
fun PantryScreen(
    photo: String?,
    barcode: String?,
    onResultsUsed: () -> Unit,
    onBack: () -> Unit,
    onPhoto: () -> Unit,
    onScan: () -> Unit,
    viewModel: PantryViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    LaunchedEffect(photo, barcode) {
        photo?.let(viewModel::detect)
        barcode?.let(viewModel::lookup)
        if (photo != null || barcode != null) onResultsUsed()
    }
    MessageEffect(work.message, viewModel::messageShown)

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.pantry_title), onBack)
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { AddRow({ viewModel.edit(PantryViewModel.EMPTY_ITEM) }, onScan, onPhoto, viewModel::detect) }
            if (work.busy) item { Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() } }
            if (items?.isEmpty() == true) {
                item { EmptyState(stringResource(R.string.pantry_empty)) { Mascot(MascotMood.EXPLAINING, Modifier.size(220.dp)) } }
            }
            items(items.orEmpty(), key = { it.id }) { item ->
                PantryRow(item, { viewModel.edit(item) }, { viewModel.delete(item.id) }, Modifier.animateItem())
            }
            item { Box(Modifier.navigationBarsPadding()) }
        }
    }
    work.draft?.let { draft -> EditSheet(draft, catalog, { viewModel.edit(null) }) { viewModel.save(listOf(it)) } }
    work.detected?.let { found -> ConfirmSheet(found, viewModel.isDemo, viewModel::dismissDetected, viewModel::save) }
}

@Composable
private fun AddRow(onManual: () -> Unit, onScan: () -> Unit, onCamera: () -> Unit, onPicked: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { onPicked(Photos.import(context, uri).path) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.pantry_manual), onManual, Modifier.weight(1f), Icons.Rounded.Edit)
            SecondaryButton(stringResource(R.string.pantry_scan), onScan, Modifier.weight(1f), Icons.Rounded.QrCodeScanner)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.take_photo), onCamera, Modifier.weight(1f), Icons.Rounded.PhotoCamera)
            SecondaryButton(
                stringResource(R.string.pantry_photo),
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.weight(1f), Icons.Rounded.PhotoLibrary,
            )
        }
    }
}

@Composable
private fun PantryRow(item: PantryItem, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    val days = item.daysLeft(LocalDate.now())
    val status = when {
        days == null -> stringResource(R.string.no_date)
        days < 0 -> stringResource(R.string.expired)
        days == 0L -> stringResource(R.string.expires_today)
        else -> stringResource(R.string.days_left, days.toInt())
    }
    val color = when {
        days == null || days > 3 -> MaterialTheme.colorScheme.onSurfaceVariant
        days < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    GlassCard(modifier.fillMaxWidth(), onEdit, PaddingValues(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(item.emoji, style = MaterialTheme.typography.headlineMedium)
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text(status, color = color, style = MaterialTheme.typography.labelMedium)
            }
            Text(weight(item.grams), style = MaterialTheme.typography.titleSmall)
            RoundIconButton(Icons.Rounded.Delete, stringResource(R.string.delete), onDelete)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(draft: PantryItem, catalog: List<Ingredient>, onDismiss: () -> Unit, onSave: (PantryItem) -> Unit) {
    var item by remember(draft) { mutableStateOf(draft) }
    var grams by remember(draft) { mutableStateOf(draft.grams.takeIf { it > 0 }?.roundToInt()?.toString().orEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                item.name,
                { text -> item = item.withName(text.take(80), catalog) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.product_name)) },
                leadingIcon = { Text(item.emoji) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            val matches = catalog.filter { item.name.isNotBlank() && it.name.contains(item.name.trim(), true) && it.id != item.ingredientId }
            if (matches.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matches.take(8)) { match -> Pill(match.name, false, { item = item.linkedTo(match) }, emoji = match.emoji) }
                }
            }
            OutlinedTextField(
                grams, { text -> grams = text.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.amount)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.best_before), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ pickDate = true }) { Text(item.expiresOn?.let { date(it) } ?: stringResource(R.string.no_date)) }
            }
            PrimaryButton(
                stringResource(R.string.save), { onSave(item.copy(name = item.name.trim(), grams = grams.toDouble())) },
                Modifier.fillMaxWidth().navigationBarsPadding(),
                enabled = item.name.isNotBlank() && (grams.toIntOrNull() ?: 0) > 0,
            )
        }
    }
    if (pickDate) ExpiryPicker(item.expiresOn, { pickDate = false }) { item = item.copy(expiresOn = it) }
}

private fun PantryItem.linkedTo(ingredient: Ingredient) =
    copy(ingredientId = ingredient.id, name = ingredient.name, emoji = ingredient.emoji)

/** A name from the catalog links the product to recipes. Any other name is kept as typed. */
private fun PantryItem.withName(text: String, catalog: List<Ingredient>): PantryItem {
    val known = catalog.firstOrNull { it.name.equals(text.trim(), ignoreCase = true) }
    return if (known != null) linkedTo(known).copy(name = text) else copy(name = text, ingredientId = null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryPicker(selected: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate?) -> Unit) {
    val state = rememberDatePickerState(
        (selected ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
    )
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton({
                onPick(null)
                onDismiss()
            }) { Text(stringResource(R.string.no_date)) }
        },
    ) { DatePicker(state) }
}

/** Recognition is only a suggestion. Uncertain items start unticked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmSheet(found: List<DetectedIngredient>, demo: Boolean, onDismiss: () -> Unit, onSave: (List<PantryItem>) -> Unit) {
    var chosen by remember(found) { mutableStateOf(found.indices.filter { found[it].confidence >= 0.6 }.toSet()) }
    var grams by remember(found) { mutableStateOf(found.map { it.estimatedGrams.roundToInt().toString() }) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.pantry_confirm), style = MaterialTheme.typography.headlineMedium)
            if (demo) DemoBanner(stringResource(R.string.demo_vision))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                found.forEachIndexed { index, item ->
                    val toggle = { chosen = if (index in chosen) chosen - index else chosen + index }
                    Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(index in chosen, { toggle() })
                        Text("${item.emoji} ${item.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        OutlinedTextField(
                            grams[index],
                            { text -> grams = grams.toMutableList().also { it[index] = text.filter(Char::isDigit).take(6) } },
                            Modifier.widthIn(max = 110.dp),
                            label = { Text(stringResource(R.string.unit_g)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
            }
            val confirmed = chosen.sorted().mapNotNull { index ->
                val item = found[index]
                val amount = grams[index].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                PantryItem(ingredientId = item.ingredientId, name = item.name, emoji = item.emoji, grams = amount.toDouble())
            }
            PrimaryButton(
                stringResource(R.string.add), { onSave(confirmed) }, Modifier.fillMaxWidth().navigationBarsPadding(),
                enabled = confirmed.isNotEmpty(),
            )
        }
    }
}

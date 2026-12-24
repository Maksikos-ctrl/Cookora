package com.cookora.ui.kitchen

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.logic.BudgetCalculator
import com.cookora.domain.model.IngredientCategory
import com.cookora.domain.model.ShoppingItem
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.domain.repository.ShoppingRepository
import com.cookora.ui.components.EmptyState
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.ProgressLine
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.label
import com.cookora.ui.money
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import com.cookora.ui.weight
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltViewModel
class ShoppingViewModel @Inject constructor(
    private val shopping: ShoppingRepository,
    private val recipes: RecipeRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    val items = shopping.items.stateWhileVisible<List<ShoppingItem>?>(this, null)

    fun setChecked(item: ShoppingItem, checked: Boolean) {
        viewModelScope.launch { shopping.setChecked(item.id, checked) }
    }

    fun delete(item: ShoppingItem) {
        viewModelScope.launch { shopping.delete(item.id) }
    }

    /** A known product gets its usual pack and an estimated price. Everything else is just a note. */
    fun add(name: String) {
        viewModelScope.launch {
            val known = recipes.ingredients().first().firstOrNull { it.name.equals(name, ignoreCase = true) }
            val country = preferences.preferences.first().country
            val item = if (known != null) {
                ShoppingItem(
                    ingredientId = known.id, name = known.name, emoji = known.emoji, category = known.category, grams = known.packGrams,
                    estimatedPriceEur = if (known.hasPrice) BudgetCalculator.packCost(known, known.packGrams) * country.priceLevel else null,
                )
            } else {
                ShoppingItem(
                    ingredientId = null, name = name, emoji = "🛒", category = IngredientCategory.OTHER, grams = 0.0, estimatedPriceEur = null,
                )
            }
            shopping.add(listOf(item))
        }
    }

    fun moveToPantry() {
        viewModelScope.launch { shopping.moveCheckedToPantry() }
    }
}

@Composable
fun ShoppingScreen(onStores: () -> Unit, viewModel: ShoppingViewModel = hiltViewModel()) {
    val state by viewModel.items.collectAsStateWithLifecycle()
    val items = state.orEmpty()
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        ReceiptHeader(items)
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item("add") { AddField(viewModel::add) }
            if (state != null && items.isEmpty()) {
                item("empty") { EmptyState(stringResource(R.string.shopping_empty)) { Mascot(MascotMood.EXPLAINING, Modifier.size(200.dp)) } }
            }
            items.groupBy { it.category }.toSortedMap().forEach { (category, group) ->
                item(category.name) {
                    Text(
                        stringResource(category.label), Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                        color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(group, key = { it.id }) { item ->
                    ShoppingRow(item, { viewModel.setChecked(item, it) }, { viewModel.delete(item) }, Modifier.animateItem())
                }
            }
        }
        if (items.isNotEmpty()) {
            Column(Modifier.widthIn(max = 760.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.any { it.checked }) {
                    SecondaryButton(stringResource(R.string.shopping_to_pantry), viewModel::moveToPantry, Modifier.fillMaxWidth())
                }
                PrimaryButton(stringResource(R.string.find_store), onStores, Modifier.fillMaxWidth(), Icons.Rounded.Map)
            }
        }
    }
}

private const val TEETH = 22

/** A till receipt torn off along its lower edge. */
private val ReceiptShape = GenericShape { size, _ ->
    val tooth = size.width / TEETH
    lineTo(size.width, 0f)
    lineTo(size.width, size.height - tooth / 2)
    for (i in 0 until TEETH) {
        val right = size.width - i * tooth
        lineTo(right - tooth / 2, size.height)
        lineTo(right - tooth, size.height - tooth / 2)
    }
    close()
}

@Composable
private fun ReceiptHeader(items: List<ShoppingItem>) {
    val context = LocalContext.current
    val done = items.count { it.checked }
    val title = stringResource(R.string.shopping_title)
    Column(
        Modifier.fillMaxWidth().clip(ReceiptShape).background(Brand.action).statusBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, color = Color.White, style = MaterialTheme.typography.displaySmall)
            if (items.isNotEmpty()) {
                val text = items.filter { !it.checked }.map { "${it.emoji} ${it.name}" + if (it.grams > 0) " ${weight(it.grams)}" else "" }
                RoundIconButton(Icons.Rounded.Share, stringResource(R.string.share), {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, (listOf(title) + text).joinToString("\n"))
                    context.startActivity(Intent.createChooser(send, null))
                })
            }
        }
        if (items.isNotEmpty()) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.estimated_total), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                    Text(money(items.sumOf { it.estimatedPriceEur ?: 0.0 }), color = Color.White, style = MaterialTheme.typography.headlineLarge)
                }
                Text(stringResource(R.string.shopping_progress, done, items.size), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            ProgressLine(done / items.size.toFloat(), Modifier.height(8.dp), Brand.Apricot)
            Text(stringResource(R.string.price_estimate_note), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AddField(onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit = {
        if (text.isNotBlank()) {
            onAdd(text.trim())
            text = ""
        }
    }
    OutlinedTextField(
        text, { text = it.take(80) }, Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.product_name)) },
        trailingIcon = { IconButton(submit) { Icon(Icons.Rounded.Add, stringResource(R.string.add)) } },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
    )
}

@Composable
private fun ShoppingRow(item: ShoppingItem, onCheck: (Boolean) -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .toggleable(item.checked, role = Role.Checkbox) {
                    haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    onCheck(it)
                }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(item.checked, null)
            Text(item.emoji, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f)) {
                Text(
                    item.name, style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                )
                if (item.grams > 0) {
                    Text(weight(item.grams), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            item.estimatedPriceEur?.let { Text("≈ ${money(it)}", style = MaterialTheme.typography.titleSmall) }
        }
        IconButton(onDelete) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

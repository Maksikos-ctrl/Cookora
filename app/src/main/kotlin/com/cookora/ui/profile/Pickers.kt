package com.cookora.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cookora.R
import com.cookora.data.local.ContentSource
import com.cookora.domain.model.Country
import com.cookora.ui.currentLocale
import com.cookora.ui.money
import java.util.Locale
import kotlin.math.roundToInt

/** A settings line that opens a list with one possible choice. */
@Composable
fun <T> ChoiceRow(title: String, selected: T, options: List<T>, onSelect: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(
            label(selected), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End,
        )
    }
    if (!open) return
    AlertDialog(
        { open = false },
        confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options) { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(option == selected, role = Role.RadioButton) {
                            open = false
                            onSelect(option)
                        }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(option == selected, null)
                        Text(label(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
    )
}

/** Languages are listed by their own names, so that anyone can find theirs. */
@Composable
fun LanguagePicker(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    ChoiceRow("🌐 " + stringResource(R.string.language), selected, listOf(null) + ContentSource.LANGUAGES, onSelect, modifier) { tag ->
        if (tag == null) {
            stringResource(R.string.language_auto)
        } else {
            val locale = Locale.forLanguageTag(tag)
            locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
        }
    }
}

@Composable
fun CountryPicker(selected: Country, modifier: Modifier = Modifier, onSelect: (Country) -> Unit) {
    val locale = currentLocale()
    fun name(country: Country) = Locale.Builder().setRegion(country.name).build().getDisplayCountry(locale)
    ChoiceRow(stringResource(R.string.country), selected, Country.entries.sortedBy(::name), onSelect, modifier) { name(it) }
}

/** Saves only when the finger is lifted, not on every pixel. */
@Composable
fun BudgetSlider(budgetEur: Double, onChange: (Double) -> Unit) {
    var value by remember(budgetEur) { mutableFloatStateOf(budgetEur.toFloat()) }
    val label = stringResource(R.string.weekly_budget)
    Column(Modifier.padding(vertical = 8.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(money(value.toDouble()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value, { value = (it / 5).roundToInt() * 5f }, Modifier.semantics { contentDescription = label },
            valueRange = 10f..300f, onValueChangeFinished = { onChange(value.toDouble()) },
        )
    }
}

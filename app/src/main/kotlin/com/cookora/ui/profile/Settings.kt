package com.cookora.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.model.Account
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.CookingSkill
import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.Currency
import com.cookora.domain.model.Equipment
import com.cookora.domain.model.NutritionGoal
import com.cookora.domain.model.ThemeMode
import com.cookora.domain.model.UnitSystem
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.AuthRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.SyncRepository
import com.cookora.platform.AppLanguage
import com.cookora.ui.MessageEffect
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.SectionTitle
import com.cookora.ui.components.Stepper
import com.cookora.ui.components.TopBar
import com.cookora.ui.home.toggle
import com.cookora.ui.label
import com.cookora.ui.messageRes
import com.cookora.ui.stateWhileVisible
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountWork(val busy: Boolean = false, val message: Int? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: PreferencesRepository,
    private val auth: AuthRepository,
    private val sync: SyncRepository,
) : ViewModel() {
    val preferences = repository.preferences.stateWhileVisible(this, UserPreferences())
    val account = auth.account
    val authAvailable = auth.isConfigured
    private val mutableWork = MutableStateFlow(AccountWork())
    val work = mutableWork.asStateFlow()

    fun update(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { repository.update(transform) }
    }

    fun messageShown() = mutableWork.update { it.copy(message = null) }

    fun signIn(email: String, password: String, create: Boolean) = run(R.string.auth_failed) {
        if (create) auth.signUp(email.trim(), password) else auth.signIn(email.trim(), password)
        syncResult()
    }

    fun signOut() = run { auth.signOut().let { null } }

    fun sync() = run { syncResult() }

    fun deleteAccount() = run { auth.deleteAccount().let { null } }

    private suspend fun syncResult(): Int = if (sync.sync()) R.string.sync_done else R.string.error_generic

    /** [action] returns the message to show, if any. */
    private fun run(failure: Int? = null, action: suspend () -> Int?) {
        if (work.value.busy) return
        mutableWork.value = AccountWork(busy = true)
        viewModelScope.launch {
            val message = try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                error.messageRes()
            } catch (error: Exception) {
                failure ?: error.messageRes()
            }
            mutableWork.value = AccountWork(message = message)
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    MessageEffect(work.message, viewModel::messageShown)
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.settings), onBack)
        Column(
            Modifier.widthIn(max = 760.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Personal(preferences, viewModel::update)
            Kitchen(preferences, viewModel::update)
            Appearance(preferences, viewModel::update)
            AccountCard(account, work.busy, viewModel)
            Section(R.string.privacy) { Text(stringResource(R.string.privacy_text), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(title), Modifier.padding(bottom = 8.dp))
        content()
    }
}

@Composable
private fun Personal(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    // Local text state: writing to disk on every letter must not fight with the keyboard.
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(name) { name?.let { typed -> update { it.copy(name = typed.trim()) } } }
    Section(R.string.nav_profile) {
        OutlinedTextField(
            name ?: preferences.name, { name = it.take(40) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.name_hint)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
        )
        LanguagePicker(AppLanguage.selected(), AppLanguage::select)
        CountryPicker(preferences.country) { country -> update { it.copy(country = country, currency = country.currency) } }
        ChoiceRow(stringResource(R.string.currency), preferences.currency, Currency.entries, { value -> update { it.copy(currency = value) } }) { it.name }
        ChoiceRow(stringResource(R.string.units), preferences.units, UnitSystem.entries, { value -> update { it.copy(units = value) } }) {
            stringResource(it.label)
        }
    }
}

@Composable
private fun Kitchen(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    Section(R.string.onb_kitchen) {
        BudgetSlider(preferences.weeklyBudgetEur) { value -> update { it.copy(weeklyBudgetEur = value) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.servings)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Stepper(preferences.servings, { value -> update { it.copy(servings = value) } }, 1..12, label)
        }
        ChoiceRow(stringResource(R.string.onb_goal), preferences.goal, NutritionGoal.entries, { value -> update { it.copy(goal = value) } }) {
            stringResource(it.label)
        }
        ChoiceRow(stringResource(R.string.skill), preferences.skill, CookingSkill.entries, { value -> update { it.copy(skill = value) } }) {
            stringResource(it.label)
        }
        Pills(R.string.onb_allergies, Allergen.entries, preferences.allergens, { it.label }) { item ->
            update { it.copy(allergens = it.allergens.toggle(item)) }
        }
        Pills(R.string.favorite_cuisines, Cuisine.entries - Cuisine.OTHER, preferences.cuisines, { it.label }) { item ->
            update { it.copy(cuisines = it.cuisines.toggle(item)) }
        }
        Pills(R.string.equipment, Equipment.entries, preferences.equipment, { it.label }) { item ->
            update { it.copy(equipment = it.equipment.toggle(item)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Pills(title: Int, options: List<T>, selected: Set<T>, label: (T) -> Int, onToggle: (T) -> Unit) {
    Text(stringResource(title), Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Pill(stringResource(label(it)), it in selected, { onToggle(it) }) }
    }
}

@Composable
private fun Appearance(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    Section(R.string.theme) {
        ChoiceRow(stringResource(R.string.theme), preferences.theme, ThemeMode.entries, { value -> update { it.copy(theme = value) } }) {
            stringResource(it.label)
        }
        Toggle(R.string.reduced_motion, preferences.reducedMotion) { on -> update { it.copy(reducedMotion = on) } }
        Toggle(R.string.lite_graphics, preferences.liteGraphics) { on -> update { it.copy(liteGraphics = on) } }
        Toggle(R.string.read_aloud, preferences.voiceGuidance) { on -> update { it.copy(voiceGuidance = on) } }
    }
}

@Composable
private fun Toggle(title: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(on, null)
    }
}

@Composable
private fun AccountCard(account: Account?, busy: Boolean, viewModel: SettingsViewModel) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Section(R.string.account) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (account != null && !account.isGuest) {
                Text(account.email.orEmpty(), style = MaterialTheme.typography.titleMedium)
                PrimaryButton(stringResource(R.string.sync_now), viewModel::sync, Modifier.fillMaxWidth(), loading = busy)
                SecondaryButton(stringResource(R.string.sign_out), viewModel::signOut, Modifier.fillMaxWidth(), enabled = !busy)
            } else {
                Text(stringResource(R.string.guest), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.guest_text), style = MaterialTheme.typography.bodyMedium)
                if (viewModel.authAvailable) {
                    SignInForm(busy, viewModel::signIn)
                } else {
                    Text(
                        stringResource(R.string.auth_not_configured), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            TextButton({ confirmDelete = true }, enabled = !busy) {
                Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_account)) },
            text = { Text(stringResource(R.string.delete_account_text)) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    viewModel.deleteAccount()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SignInForm(busy: Boolean, onSubmit: (String, String, Boolean) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    // The password is deliberately not saved across process death.
    var password by remember { mutableStateOf("") }
    val valid = "@" in email && password.length >= 8
    OutlinedTextField(
        email, { email = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.email)) }, singleLine = true,
        shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    )
    OutlinedTextField(
        password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.password)) }, singleLine = true,
        shape = MaterialTheme.shapes.medium, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    PrimaryButton(stringResource(R.string.sign_in), { onSubmit(email, password, false) }, Modifier.fillMaxWidth(), enabled = valid, loading = busy)
    SecondaryButton(stringResource(R.string.sign_up), { onSubmit(email, password, true) }, Modifier.fillMaxWidth(), enabled = valid && !busy)
}

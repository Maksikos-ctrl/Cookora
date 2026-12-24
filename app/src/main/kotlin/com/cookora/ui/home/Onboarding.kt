package com.cookora.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.model.Allergen
import com.cookora.domain.model.CookingSkill
import com.cookora.domain.model.Country
import com.cookora.domain.model.Cuisine
import com.cookora.domain.model.Equipment
import com.cookora.domain.model.NutritionGoal
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.platform.AppLanguage
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.ProgressLine
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.Stepper
import com.cookora.ui.emoji
import com.cookora.ui.label
import com.cookora.ui.profile.BudgetSlider
import com.cookora.ui.profile.CountryPicker
import com.cookora.ui.profile.LanguagePicker
import com.cookora.ui.theme.LocalMotion
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import com.cookora.ui.stateWhileVisible
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val repository: PreferencesRepository) : ViewModel() {
    val preferences = repository.preferences.stateWhileVisible(this, UserPreferences())

    init {
        // Start from the phone's region. The user can change it on the next pages.
        viewModelScope.launch {
            val country = Country.fromCode(Locale.getDefault().country)
            if (country != null && repository.preferences.first() == UserPreferences()) {
                repository.update { it.copy(country = country, currency = country.currency) }
            }
        }
    }

    fun update(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { repository.update(transform) }
    }
}

private const val PAGES = 4

fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel = hiltViewModel()) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    BackHandler(page > 0) { page-- }
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 24.dp, vertical = 16.dp)) {
            ProgressLine((page + 1f) / PAGES, Modifier.height(8.dp))
            val reduced = LocalMotion.current.reduced
            AnimatedContent(
                page,
                Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val side = if (targetState > initialState) 1 else -1
                        (slideInHorizontally { it / 3 * side } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 * side } + fadeOut())
                    }
                },
                label = "onboarding",
            ) { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (shown) {
                        0 -> WelcomePage(name) { name = it }
                        1 -> GoalPage(preferences, viewModel::update)
                        2 -> AllergyPage(preferences, viewModel::update)
                        else -> KitchenPage(preferences, viewModel::update)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (page > 0) SecondaryButton(stringResource(R.string.back), { page-- }, Modifier.weight(1f))
                PrimaryButton(
                    stringResource(if (page == PAGES - 1) R.string.start else R.string.next),
                    { if (page < PAGES - 1) page++ else viewModel.update { it.copy(name = name.trim(), onboarded = true) } },
                    Modifier.weight(if (page > 0) 1.6f else 1f),
                )
            }
        }
    }
}

@Composable
private fun PageTitle(text: String) =
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)

@Composable
private fun WelcomePage(name: String, onName: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Mascot(MascotMood.GREETING, Modifier.size(270.dp))
        Text(stringResource(R.string.app_name), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.displayLarge)
        Text(stringResource(R.string.slogan), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.onb_1_text), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
        )
        OutlinedTextField(
            name, { onName(it.take(40)) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.name_hint)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
        )
        LanguagePicker(AppLanguage.selected(), AppLanguage::select)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalPage(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    PageTitle(stringResource(R.string.onb_goal))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NutritionGoal.entries.forEach { goal ->
            Pill(stringResource(goal.label), preferences.goal == goal, { update { it.copy(goal = goal) } }, emoji = goal.emoji)
        }
    }
    Label(R.string.skill)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CookingSkill.entries.forEach { skill ->
            Pill(stringResource(skill.label), preferences.skill == skill, { update { it.copy(skill = skill) } })
        }
    }
    Label(R.string.favorite_cuisines)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Cuisine.entries.filter { it != Cuisine.OTHER }.forEach { cuisine ->
            Pill(
                stringResource(cuisine.label), cuisine in preferences.cuisines,
                { update { it.copy(cuisines = it.cuisines.toggle(cuisine)) } },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllergyPage(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    PageTitle(stringResource(R.string.onb_allergies))
    Text(stringResource(R.string.onb_allergies_text), style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Allergen.entries.forEach { allergen ->
            Pill(
                stringResource(allergen.label), allergen in preferences.allergens,
                { update { it.copy(allergens = it.allergens.toggle(allergen)) } },
            )
        }
    }
    Mascot(MascotMood.EXPLAINING, Modifier.fillMaxWidth().height(240.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitchenPage(preferences: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    PageTitle(stringResource(R.string.onb_kitchen))
    GlassCard(Modifier.fillMaxWidth()) {
        CountryPicker(preferences.country) { country -> update { it.copy(country = country, currency = country.currency) } }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.servings)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Stepper(preferences.servings, { value -> update { it.copy(servings = value) } }, 1..12, label)
        }
        BudgetSlider(preferences.weeklyBudgetEur) { value -> update { it.copy(weeklyBudgetEur = value) } }
    }
    Label(R.string.equipment)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Equipment.entries.forEach { item ->
            Pill(
                stringResource(item.label), item in preferences.equipment,
                { update { it.copy(equipment = it.equipment.toggle(item)) } },
            )
        }
    }
}

@Composable
private fun Label(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleMedium)

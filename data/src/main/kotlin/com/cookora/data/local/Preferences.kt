package com.cookora.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.cookora.domain.model.Country
import com.cookora.domain.model.UserPreferences
import com.cookora.domain.repository.PreferencesRepository
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Singleton
class DataStorePreferences @Inject constructor(
    private val store: DataStore<Preferences>,
) : PreferencesRepository {

    override val preferences: Flow<UserPreferences> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        store.edit { write(it, transform(read(it))) }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    private fun read(p: Preferences): UserPreferences {
        val country = Country.fromCode(p[COUNTRY]) ?: Country.fromCode(Locale.getDefault().country) ?: Country.SK
        val default = UserPreferences(country = country, currency = country.currency)
        return UserPreferences(
            onboarded = p[ONBOARDED] ?: default.onboarded,
            name = p[NAME] ?: default.name,
            country = country,
            currency = enumOr(p[CURRENCY], default.currency),
            weeklyBudgetEur = p[BUDGET] ?: default.weeklyBudgetEur,
            servings = p[SERVINGS] ?: default.servings,
            skill = enumOr(p[SKILL], default.skill),
            goal = enumOr(p[GOAL], default.goal),
            allergens = enumsOr(p[ALLERGENS], default.allergens),
            cuisines = enumsOr(p[CUISINES], default.cuisines),
            equipment = enumsOr(p[EQUIPMENT], default.equipment),
            theme = enumOr(p[THEME], default.theme),
            units = enumOr(p[UNITS], default.units),
            reducedMotion = p[REDUCED_MOTION] ?: default.reducedMotion,
            liteGraphics = p[LITE_GRAPHICS] ?: default.liteGraphics,
            voiceGuidance = p[VOICE] ?: default.voiceGuidance,
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, value: UserPreferences) {
        p[ONBOARDED] = value.onboarded
        p[NAME] = value.name
        p[COUNTRY] = value.country.name
        p[CURRENCY] = value.currency.name
        p[BUDGET] = value.weeklyBudgetEur
        p[SERVINGS] = value.servings
        p[SKILL] = value.skill.name
        p[GOAL] = value.goal.name
        p[ALLERGENS] = value.allergens.names()
        p[CUISINES] = value.cuisines.names()
        p[EQUIPMENT] = value.equipment.names()
        p[THEME] = value.theme.name
        p[UNITS] = value.units.name
        p[REDUCED_MOTION] = value.reducedMotion
        p[LITE_GRAPHICS] = value.liteGraphics
        p[VOICE] = value.voiceGuidance
    }

    private fun Set<Enum<*>>.names() = mapTo(mutableSetOf()) { it.name }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private inline fun <reified T : Enum<T>> enumsOr(names: Set<String>?, default: Set<T>): Set<T> =
        names?.mapNotNullTo(mutableSetOf()) { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val NAME = stringPreferencesKey("name")
        val COUNTRY = stringPreferencesKey("country")
        val CURRENCY = stringPreferencesKey("currency")
        val BUDGET = doublePreferencesKey("weekly_budget_eur")
        val SERVINGS = intPreferencesKey("servings")
        val SKILL = stringPreferencesKey("skill")
        val GOAL = stringPreferencesKey("goal")
        val ALLERGENS = stringSetPreferencesKey("allergens")
        val CUISINES = stringSetPreferencesKey("cuisines")
        val EQUIPMENT = stringSetPreferencesKey("equipment")
        val THEME = stringPreferencesKey("theme")
        val UNITS = stringPreferencesKey("units")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val LITE_GRAPHICS = booleanPreferencesKey("lite_graphics")
        val VOICE = booleanPreferencesKey("voice_guidance")
    }
}

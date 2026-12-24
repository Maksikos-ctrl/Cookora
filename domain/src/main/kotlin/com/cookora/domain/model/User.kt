package com.cookora.domain.model

enum class NutritionGoal { BALANCED, GAIN_MUSCLE, LOSE_WEIGHT, SAVE_MONEY }

enum class CookingSkill { BEGINNER, HOME_COOK, ADVANCED }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class UnitSystem { METRIC, IMPERIAL }

data class UserPreferences(
    val onboarded: Boolean = false,
    val name: String = "",
    val country: Country = Country.SK,
    val currency: Currency = Currency.EUR,
    val weeklyBudgetEur: Double = 60.0,
    val servings: Int = 2,
    val skill: CookingSkill = CookingSkill.BEGINNER,
    val goal: NutritionGoal = NutritionGoal.BALANCED,
    val allergens: Set<Allergen> = emptySet(),
    val cuisines: Set<Cuisine> = emptySet(),
    val equipment: Set<Equipment> = setOf(Equipment.POT, Equipment.PAN, Equipment.OVEN),
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val units: UnitSystem = UnitSystem.METRIC,
    val reducedMotion: Boolean = false,
    val liteGraphics: Boolean = false,
    val voiceGuidance: Boolean = false,
)

/** Static rates used only to display estimates. They are never presented as live exchange rates. */
enum class Currency(val perEur: Double) {
    EUR(1.0), USD(1.10), GBP(0.86), CZK(25.0), PLN(4.3), HUF(395.0), UAH(46.0), RUB(95.0), CHF(0.95), BRL(6.0),
}

/** [priceLevel] scales the EUR reference basket to a country. These are coarse regional estimates. */
enum class Country(val priceLevel: Double, val currency: Currency) {
    SK(1.0, Currency.EUR), CZ(1.0, Currency.CZK), PL(0.85, Currency.PLN), HU(0.95, Currency.HUF),
    UA(0.65, Currency.UAH), RU(0.75, Currency.RUB), DE(1.1, Currency.EUR), AT(1.2, Currency.EUR),
    CH(1.7, Currency.CHF), FR(1.2, Currency.EUR), ES(0.98, Currency.EUR), IT(1.1, Currency.EUR),
    PT(0.98, Currency.EUR), GB(1.1, Currency.GBP), US(1.3, Currency.USD), BR(0.75, Currency.BRL),
    ;

    companion object {
        fun fromCode(code: String?): Country? = entries.firstOrNull { it.name.equals(code, ignoreCase = true) }
    }
}

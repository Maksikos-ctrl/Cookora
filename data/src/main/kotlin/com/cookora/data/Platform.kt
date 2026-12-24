package com.cookora.data

import com.cookora.domain.model.CookingTimer

/** BCP 47 language tag the app is currently shown in. */
fun interface LanguageProvider {
    fun languageTag(): String
}

/** Rings when a cooking timer ends, even if the app is closed. */
interface TimerAlarms {
    fun schedule(timer: CookingTimer)
    fun cancel(timerId: Long)
}

/** Localized sentences for the demo chef. They live next to all other strings in the app module. */
interface DemoPhrases {
    val overSalted: String
    val burnt: String
    val pantry: String
    val fallback: String
    fun substitute(ingredient: String, options: String): String
    fun currentStep(number: Int, text: String): String
}

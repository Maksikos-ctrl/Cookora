package com.cookora.platform

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.cookora.R
import com.cookora.data.DemoPhrases
import com.cookora.data.LanguageProvider
import com.cookora.data.TimerAlarms
import com.cookora.data.local.ContentSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Locale
import javax.inject.Inject

object AppLanguage {
    /** The chosen language, or null when the app follows the device. */
    fun selected(): String? = AppCompatDelegate.getApplicationLocales()[0]?.language

    fun select(tag: String?) = AppCompatDelegate.setApplicationLocales(
        if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
    )

    /** First language the user understands and the app supports. */
    fun locale(): Locale {
        val chosen = AppCompatDelegate.getApplicationLocales()
        val wanted = if (chosen.isEmpty) LocaleListCompat.getAdjustedDefault() else chosen
        return (0 until wanted.size()).mapNotNull { wanted[it] }
            .firstOrNull { it.language in ContentSource.LANGUAGES } ?: Locale.ENGLISH
    }

    /** Outside of activities the app language is not applied automatically before Android 13. */
    fun localized(context: Context): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale()) })
}

class AppLanguageProvider @Inject constructor() : LanguageProvider {
    override fun languageTag(): String = AppLanguage.locale().toLanguageTag()
}

class ResourceDemoPhrases @Inject constructor(@param:ApplicationContext private val context: Context) : DemoPhrases {
    private val strings get() = AppLanguage.localized(context)

    override val overSalted get() = strings.getString(R.string.demo_salty)
    override val burnt get() = strings.getString(R.string.demo_burnt)
    override val pantry get() = strings.getString(R.string.demo_pantry_reply)
    override val fallback get() = strings.getString(R.string.demo_fallback)
    override fun substitute(ingredient: String, options: String) =
        strings.getString(R.string.demo_substitute_reply, ingredient, options)
    override fun currentStep(number: Int, text: String) = strings.getString(R.string.demo_step_reply, number, text)
}

@Module
@InstallIn(SingletonComponent::class)
interface PlatformModule {
    @Binds fun language(impl: AppLanguageProvider): LanguageProvider
    @Binds fun phrases(impl: ResourceDemoPhrases): DemoPhrases
    @Binds fun alarms(impl: AlarmManagerTimers): TimerAlarms
}

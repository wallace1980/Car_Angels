package com.carangels.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * The languages of the app. To add one: add it here, translate `values/strings.xml` into a new `values-xx` folder, add
 * the language to `localeFilters` in `app/build.gradle.kts`, translate a file of `assets/procedures`, and add its workshop
 * words to `PageSearch`, `CarJob` and the procedures.
 *
 * @param ownName shown in the list, so that everyone finds their own language
 * @param englishName used to tell the assistant which language to write
 * @param country whose pronunciation to use when the phone is set to another language
 */
enum class AppLanguage(val tag: String, val ownName: String, val englishName: String, val country: String) {
    ENGLISH("en", "English", "English", "US"),
    FRENCH("fr", "Français", "French", "FR"),
    SPANISH("es", "Español", "Spanish", "ES"),
    ITALIAN("it", "Italiano", "Italian", "IT"),
    GERMAN("de", "Deutsch", "German", "DE"),
    ;

    companion object {
        fun of(locale: Locale): AppLanguage? = entries.find { it.tag == locale.language }
    }
}

/**
 * Which language the app shows.
 *
 * Android 13 and later store the choice themselves, and also offer it in the phone's settings. On Android 12 the app
 * keeps it, and [wrap] applies it to every screen.
 */
class LanguageSetting(private val app: Context) {
    private val prefs = preferences(app)

    /** The phone's own languages, whatever the app shows. */
    private val phoneLocales: LocaleList
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) app.getSystemService(LocaleManager::class.java).systemLocales
        else Resources.getSystem().configuration.locales

    /** Null until the owner chooses. The app then follows the phone. */
    private val chosen: AppLanguage?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.getSystemService(LocaleManager::class.java).applicationLocales.all().firstNotNullOfOrNull(AppLanguage::of)
        } else {
            stored(prefs)
        }

    /** What the app shows now: the choice, else the first language of the phone that the app knows, else English. */
    val current: AppLanguage
        get() = chosen ?: phoneLocales.all().firstNotNullOfOrNull(AppLanguage::of) ?: AppLanguage.ENGLISH

    /** The language to listen to and to speak, with the phone's own variant of it, such as Canadian French. */
    val speechLocale: Locale
        get() = phoneLocales.all().find { it.language == current.tag && it.country.isNotEmpty() }?.let { Locale.Builder().setLanguage(it.language).setRegion(it.country).build() }
            ?: Locale.Builder().setLanguage(current.tag).setRegion(current.country).build()

    /** The phone's country, a good first guess for where a car is registered. */
    val phoneCountry: String? get() = phoneLocales.all().map { it.country }.firstOrNull { it in Locale.getISOCountries() }

    /** False until the first start has asked for the language. */
    val wasAsked get() = prefs.getBoolean(ASKED, false)

    /** Restarts [activity] in the new language. It keeps its place. */
    fun choose(language: AppLanguage, activity: Activity) {
        prefs.edit { putBoolean(ASKED, true).putString(TAG, language.tag) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.tag)
        } else {
            activity.recreate()
        }
    }

    /** Texts for work outside a screen, such as a generated note. */
    fun resources(): Resources = app.inLanguage(current).resources

    private fun LocaleList.all(): List<Locale> = (0 until size()).map(::get)

    companion object {
        private const val ASKED = "asked"
        private const val TAG = "tag"

        private fun preferences(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

        private fun stored(prefs: SharedPreferences): AppLanguage? =
            prefs.getString(TAG, null)?.let { tag -> AppLanguage.entries.find { it.tag == tag } }

        private fun Context.inLanguage(language: AppLanguage): Context =
            createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(language.tag)) })

        /** For `attachBaseContext` of an activity. Does nothing where Android applies the language itself. */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
            val language = stored(preferences(base)) ?: return base
            // Dates and numbers follow the default locale.
            Locale.setDefault(Locale.forLanguageTag(language.tag))
            return base.inLanguage(language)
        }
    }
}

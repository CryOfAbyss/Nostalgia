package com.swordfish.lemuroid.lib.android

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Nostalgia: app-wide language override. The choice made in the XMB
 * Bahasa page is persisted in a dedicated SharedPreferences file and
 * applied by [RetrogradeComponentActivity.attachBaseContext], so it
 * covers every activity in the app. "system" (or an unset preference)
 * leaves the device locale untouched.
 */
object RetrogradeLocale {
    const val PREFERENCES_FILE = "nostalgia_prefs"
    const val KEY_LANGUAGE = "language"
    const val LANGUAGE_SYSTEM = "system"
    const val LANGUAGE_INDONESIAN = "in"
    const val LANGUAGE_ENGLISH = "en"

    fun readLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM
    }

    fun writeLanguage(
        context: Context,
        language: String,
    ) {
        val prefs = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, language).apply()
    }

    fun wrapContext(base: Context): Context {
        val locale =
            when (readLanguage(base)) {
                LANGUAGE_INDONESIAN -> Locale("in")
                LANGUAGE_ENGLISH -> Locale.ENGLISH
                else -> return base
            }
        val configuration = Configuration(base.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            configuration.setLocale(locale)
            configuration.setLocales(LocaleList(locale))
        } else {
            @Suppress("DEPRECATION")
            configuration.locale = locale
        }
        return base.createConfigurationContext(configuration)
    }
}

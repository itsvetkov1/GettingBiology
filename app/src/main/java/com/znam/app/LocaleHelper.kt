package com.znam.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The app speaks Bulgarian only, whatever the phone's language or an older saved setting say. */
object LocaleHelper {
    private const val LANGUAGE = "bg"

    fun applyLocale(context: Context): Context {
        val locale = Locale(LANGUAGE)
        Locale.setDefault(locale)

        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)

        return context.createConfigurationContext(configuration)
    }
}

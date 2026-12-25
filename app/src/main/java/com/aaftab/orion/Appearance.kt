package com.aaftab.orion

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

// This file never holds command text, session state or online consent.
class Appearance(base: Context) {
    private val prefs = base.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    val language: Language
        get() = Language.entries.firstOrNull { it.name == prefs.getString("language", null) }
            ?: Language.ENGLISH
    val welcomed get() = prefs.getBoolean("welcomed", false)
    var quickAccess: Boolean
        get() = prefs.getBoolean("quickAccess", false)
        set(value) { prefs.edit().putBoolean("quickAccess", value).apply() }
    var reduced: Boolean
        get() = prefs.getBoolean("reduce", false)
        set(value) { prefs.edit().putBoolean("reduce", value).apply() }
    var spoken: Boolean
        get() = prefs.getBoolean("spoken", false)
        set(value) { prefs.edit().putBoolean("spoken", value).apply() }

    fun select(language: Language) {
        prefs.edit().putString("language", language.name).putBoolean("welcomed", true).apply()
    }

    fun reset() = prefs.edit().clear().apply()

    fun localize(base: Context): Context {
        val locale = Locale.forLanguageTag(language.tags.first())
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        })
    }
}

abstract class OrionActivity : Activity() {
    protected lateinit var appearance: Appearance
        private set

    override fun attachBaseContext(base: Context) {
        appearance = Appearance(base)
        super.attachBaseContext(appearance.localize(base))
    }
}

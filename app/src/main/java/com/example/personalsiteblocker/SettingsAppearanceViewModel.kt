package com.example.personalsiteblocker

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsAppearanceViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM_DEFAULT)
    val themeMode = _themeMode.asStateFlow()
    private val _appLanguage = MutableStateFlow(AppLanguage.SYSTEM_DEFAULT)
    val appLanguage = _appLanguage.asStateFlow()

    init {
        val savedOrdinal = prefs.getInt(Constants.Keys.THEME_MODE, ThemeMode.SYSTEM_DEFAULT.ordinal)
        _themeMode.value = ThemeMode.fromOrdinalSafe(savedOrdinal)
        _appLanguage.value = AppLanguage.fromAppLocales(AppCompatDelegate.getApplicationLocales())
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit { putInt(Constants.Keys.THEME_MODE, mode.ordinal) }
        AppCompatDelegate.setDefaultNightMode(mode.nightMode)
    }

    fun setAppLanguage(language: AppLanguage) {
        _appLanguage.value = language
        val locales = if (language.localeTag == null)
            LocaleListCompat.getEmptyLocaleList()
        else
            LocaleListCompat.forLanguageTags(language.localeTag)
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
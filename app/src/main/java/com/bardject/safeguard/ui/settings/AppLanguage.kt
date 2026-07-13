package com.bardject.safeguard.ui.settings

import androidx.core.os.LocaleListCompat

enum class AppLanguage(val localeTag: String?) {
    SYSTEM_DEFAULT(null),
    ENGLISH("en");

    companion object {
        fun fromAppLocales(locales: LocaleListCompat): AppLanguage {
            if (locales.isEmpty)
                return SYSTEM_DEFAULT
            val currentTag = locales[0]?.language
            return entries.find { it.localeTag == currentTag } ?: SYSTEM_DEFAULT
        }
    }
}
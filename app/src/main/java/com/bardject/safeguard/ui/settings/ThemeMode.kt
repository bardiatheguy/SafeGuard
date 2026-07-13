package com.bardject.safeguard.ui.settings

import androidx.appcompat.app.AppCompatDelegate

enum class ThemeMode(val nightMode: Int) {
    SYSTEM_DEFAULT(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
    DARK(AppCompatDelegate.MODE_NIGHT_YES),
    LIGHT(AppCompatDelegate.MODE_NIGHT_NO);

    companion object {
        fun fromOrdinalSafe(ordinal: Int): ThemeMode = entries.getOrElse(ordinal) { SYSTEM_DEFAULT }
    }
}
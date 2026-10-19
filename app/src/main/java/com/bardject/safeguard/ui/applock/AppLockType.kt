package com.bardject.safeguard.ui.applock

enum class AppLockType(val minLength: Int) {
    NONE(0),
    PIN(4),
    PASSWORD(6),
    PATTERN(4);

    companion object {
        fun fromOrdinalSafe(ordinal: Int):
                AppLockType = entries.getOrElse(ordinal) { NONE }
    }
}
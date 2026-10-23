package com.bardject.safeguard.ui.settings.data

import android.app.Application
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.ui.settings.ThemeMode
import com.bardject.safeguard.data.BackupManager
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsDataViewModel(application: Application) : BasePrefsViewModel(application) {

    fun exportBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = BackupManager.createBackupJson(prefs)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray())
                }
                emitUiEvent(str(R.string.toast_backup_saved))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_backup_failed))
            }
        }
    }

    fun importBackup(uri: Uri) {
        if (isListLockActive()) {
            emitUiEvent(str(R.string.toast_restore_blocked))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader().readText()
                } ?: run {
                    emitUiEvent(str(R.string.toast_restore_failed))
                    return@launch
                }

                val success = BackupManager.restoreFromJson(json, prefs)
                if (!success) {
                    emitUiEvent(str(R.string.toast_restore_failed))
                    return@launch
                }

                val themeOrdinal = prefs.getInt(Constants.Keys.THEME_MODE, ThemeMode.SYSTEM_DEFAULT.ordinal)
                withContext(Dispatchers.Main) {
                    AppCompatDelegate.setDefaultNightMode(ThemeMode.fromOrdinalSafe(themeOrdinal).nightMode)
                }
                emitUiEvent(str(R.string.toast_restore_success))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_restore_failed))
            }
        }
    }
}
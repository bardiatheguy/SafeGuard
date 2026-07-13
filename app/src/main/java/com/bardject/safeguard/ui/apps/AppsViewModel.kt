package com.bardject.safeguard.ui.apps

import android.app.Application
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.ui.common.BasePrefsViewModel
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class AppsViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _tempApps = MutableStateFlow<Set<String>>(emptySet())
    private val _permApps = MutableStateFlow<Set<String>>(emptySet())
    private val _isAppBlockerActive = MutableStateFlow(false)
    val isAppBlockerActive = _isAppBlockerActive.asStateFlow()
    private val _selectedTabIndex = MutableStateFlow(0)
    val selectedTabIndex = _selectedTabIndex.asStateFlow()
    val displayedApps: StateFlow<List<String>> = combine(
        _tempApps, _permApps, _selectedTabIndex
    ) { temp, perm, tabIndex ->
        if (tabIndex == 0)
            temp.toList()
        else
            perm.toList()
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        loadApps()
    }

    fun loadApps() {
        _tempApps.value = prefs.getStringSet(Constants.Keys.CUSTOM_TEMP_APPS, emptySet()) ?: emptySet()
        _permApps.value = prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet()) ?: emptySet()
        _isAppBlockerActive.value = prefs.getBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, false)
    }

    fun setTabIndex(index: Int) {
        _selectedTabIndex.value = index
    }

    fun toggleAppBlocker() {
        if (_isAppBlockerActive.value && isListLockActive()) {
            emitUiEvent(str(R.string.toast_list_lock_restricts_disable))
            return
        }
        val newState = !_isAppBlockerActive.value
        _isAppBlockerActive.value = newState
        prefs.edit { putBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, newState) }
    }

    fun addApp(packageName: String, isPermanent: Boolean) {
        if (isPermanent) {
            if (_permApps.value.contains(packageName)) {
                emitUiEvent(str(R.string.toast_already_on_permanent_list, packageName))
                return
            }
            val newSet = _permApps.value.toMutableSet().apply { add(packageName) }
            _permApps.value = newSet
            prefs.edit { putStringSet(Constants.Keys.CUSTOM_PERM_APPS, newSet) }
            emitUiEvent(str(R.string.toast_added_to_permanent_list, packageName))
        }
        else {
            if (_tempApps.value.contains(packageName)) {
                emitUiEvent(str(R.string.toast_already_on_temporary_list, packageName))
                return
            }
            val newSet = _tempApps.value.toMutableSet().apply { add(packageName) }
            _tempApps.value = newSet
            prefs.edit { putStringSet(Constants.Keys.CUSTOM_TEMP_APPS, newSet) }
            emitUiEvent(str(R.string.toast_added_to_temporary_list, packageName))
        }
    }

    fun removeTempApp(packageName: String) {
        if (isListLockActive()) {
            emitUiEvent(str(R.string.toast_cannot_remove_locked))
            return
        }
        val newSet = _tempApps.value.toMutableSet().apply { remove(packageName) }
        _tempApps.value = newSet
        prefs.edit { putStringSet(Constants.Keys.CUSTOM_TEMP_APPS, newSet) }
        emitUiEvent(str(R.string.toast_item_removed, packageName))
    }
}
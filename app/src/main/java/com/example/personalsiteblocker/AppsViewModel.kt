package com.example.personalsiteblocker

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers

class AppsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
    private val _tempApps = MutableStateFlow<Set<String>>(emptySet())
    private val _permApps = MutableStateFlow<Set<String>>(emptySet())
    private val _isAppBlockerActive = MutableStateFlow(false)
    val isAppBlockerActive = _isAppBlockerActive.asStateFlow()
    private val _selectedTabIndex = MutableStateFlow(0)
    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)


    val displayedApps: StateFlow<List<String>> = combine(
        _tempApps, _permApps, _selectedTabIndex
    ) { temp, perm, tabIndex ->
        if (tabIndex == 0)
            temp.toList()
        else perm.toList()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent = _uiEvent.asSharedFlow()

    init {
        _tempApps.value = prefs.getStringSet(Constants.Keys.CUSTOM_TEMP_APPS, emptySet()) ?: emptySet()
        _permApps.value = prefs.getStringSet(Constants.Keys.CUSTOM_PERM_APPS, emptySet()) ?: emptySet()
        _isAppBlockerActive.value = prefs.getBoolean(Constants.Keys.APP_BLOCKER_ACTIVE, false)
    }

    fun setTabIndex(index: Int) {
        _selectedTabIndex.value = index
    }

    fun toggleAppBlocker() {
        val listLockEndTime = prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L)
        if (_isAppBlockerActive.value && listLockEndTime > System.currentTimeMillis()) {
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
            prefs.edit { putStringSet(Constants.Keys.CUSTOM_PERM_APPS, newSet)}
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
        if (prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L) > System.currentTimeMillis()) {
            emitUiEvent(str(R.string.toast_cannot_remove_locked))
            return
        }
        val newSet = _tempApps.value.toMutableSet().apply { remove(packageName) }
        _tempApps.value = newSet
        prefs.edit { putStringSet(Constants.Keys.CUSTOM_TEMP_APPS, newSet) }
        emitUiEvent(str(R.string.toast_item_removed, packageName))
    }

    private fun emitUiEvent(message: String) {
        viewModelScope.launch { _uiEvent.emit(message) }
    }
}
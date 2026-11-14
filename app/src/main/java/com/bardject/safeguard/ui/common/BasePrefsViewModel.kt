package com.bardject.safeguard.ui.common

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bardject.safeguard.Constants
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

abstract class BasePrefsViewModel(application: Application) : AndroidViewModel(application) {
    protected val prefs: SharedPreferences = application.getSharedPreferences(Constants.Prefs.BLOCKER, Context.MODE_PRIVATE)
    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent = _uiEvent.asSharedFlow()

    protected fun str(id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)

    protected fun plural(id: Int, quantity: Int, vararg args: Any): String =
        getApplication<Application>().resources.getQuantityString(id, quantity, *args)

    protected fun emitUiEvent(message: String) {
        viewModelScope.launch { _uiEvent.emit(message) }
    }

    fun isListLockActive(): Boolean =
        prefs.getLong(Constants.Keys.LIST_LOCK_END, 0L) > System.currentTimeMillis()
}
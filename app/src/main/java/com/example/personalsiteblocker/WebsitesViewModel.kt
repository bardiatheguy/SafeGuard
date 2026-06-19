package com.example.personalsiteblocker

import android.app.Application
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class WebsitesViewModel(application: Application) : BasePrefsViewModel(application) {
    private val _masterSites = MutableStateFlow<Set<String>>(emptySet())
    private val _searchQuery = MutableStateFlow("")
    val displayedSites: StateFlow<List<String>> = combine(_masterSites, _searchQuery) { sites, query ->
        if (query.isEmpty())
            sites.toList()
        else
            sites.filter { it.contains(query) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        loadSites()
    }

    private fun loadSites() {
        val savedSites = prefs.getStringSet(Constants.Keys.BLOCKED_SITES, emptySet()) ?: emptySet()
        _masterSites.value = savedSites
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addSite(rawInput: String) {
        val finalUrl = formatUrl(rawInput)

        if (_masterSites.value.contains(finalUrl)) {
            emitUiEvent(str(R.string.toast_site_exists))
            return
        }

        val updatedSet = _masterSites.value.toMutableSet().apply { add(finalUrl) }
        saveSites(updatedSet)
        emitUiEvent(str(R.string.toast_item_added, finalUrl))
    }

    fun removeSite(site: String) {
        if (isListLockActive()) {
            emitUiEvent(str(R.string.toast_cannot_remove_locked))
            return
        }

        val updatedSet = _masterSites.value.toMutableSet().apply { remove(site) }
        saveSites(updatedSet)
        emitUiEvent(str(R.string.toast_item_removed, site))
    }

    private fun saveSites(newSet: Set<String>) {
        _masterSites.value = newSet
        prefs.edit { putStringSet(Constants.Keys.BLOCKED_SITES, newSet) }
    }

    fun importSitesFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val newSites = mutableListOf<String>()
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        reader.forEachLine { line ->
                            val trimmed = line.trim().lowercase()
                            if (trimmed.isNotEmpty() && !_masterSites.value.contains(trimmed)) {
                                newSites.add(trimmed)
                            }
                        }
                    }
                }

                if (newSites.isNotEmpty()) {
                    val updatedSet = _masterSites.value.toMutableSet().apply { addAll(newSites) }
                    saveSites(updatedSet)
                    emitUiEvent(str(R.string.toast_import_success, newSites.size))
                }
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_import_failed))
            }
        }
    }

    fun exportSitesToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    val text = _masterSites.value.joinToString("\n")
                    stream.write(text.toByteArray())
                }
                emitUiEvent(str(R.string.toast_list_saved))
            }
            catch (_: Exception) {
                emitUiEvent(str(R.string.toast_save_failed))
            }
        }
    }

    private fun formatUrl(rawInput: String): String {
        val urlWithScheme = if (!rawInput.startsWith("http://") && !rawInput.startsWith("https://")) {
            "https://$rawInput"
        }
        else
            rawInput

        val uri = urlWithScheme.toUri()
        return uri.host?.removePrefix("www.") ?: rawInput
    }
}
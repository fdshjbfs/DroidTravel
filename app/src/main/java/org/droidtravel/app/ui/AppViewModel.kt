// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.droidtravel.app.BuildConfig
import org.droidtravel.app.data.AppData
import org.droidtravel.app.device.DeviceInfo
import org.droidtravel.app.device.DeviceScanner
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.catalog.DirectoryEntry
import org.droidtravel.core.compat.CompatibilityChecker
import org.droidtravel.core.compat.RomCheck
import org.droidtravel.core.device.DeviceQuery
import org.droidtravel.core.util.JavaHttpFetcher
import org.droidtravel.core.util.NoNetworkFetcher

sealed interface CheckState {
    data object Idle : CheckState
    data class Running(val title: String) : CheckState
    data class Done(val title: String, val results: List<RomCheck>) : CheckState
}

data class UiState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val device: DeviceInfo? = null,
    val directory: DeviceDirectory? = null,
    /** When false, nothing leaves the phone; results come from the bundled data only. */
    val online: Boolean = true,
    val check: CheckState = CheckState.Idle,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var data: AppData? = null
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.Default) { AppData.load(getApplication<Application>()) }
                data = loaded
                val device = DeviceScanner.scan(loaded.skinRules)
                _state.update { it.copy(loading = false, device = device, directory = loaded.directory) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, loadError = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    fun setOnline(online: Boolean) = _state.update { it.copy(online = online) }

    fun checkMyDevice() {
        val device = _state.value.device ?: return
        runCheck(device.displayName, device.toQuery())
    }

    fun checkEntry(entry: DirectoryEntry) =
        runCheck("${entry.name.ifBlank { entry.codename }} (${entry.codename})", DeviceQuery(codename = entry.codename))

    fun checkCodename(codename: String) = runCheck(codename, DeviceQuery(codename = codename))

    private fun runCheck(title: String, query: DeviceQuery) {
        val loaded = data ?: return
        checkJob?.cancel()
        _state.update { it.copy(check = CheckState.Running(title)) }
        checkJob = viewModelScope.launch {
            val fetcher = if (_state.value.online) JavaHttpFetcher(USER_AGENT) else NoNetworkFetcher
            val checker = CompatibilityChecker.create(loaded.catalog.roms, fetcher, loaded.index, loaded.directory)
            val results = checker.check(query)
            _state.update { it.copy(check = CheckState.Done(title, results)) }
        }
    }

    private companion object {
        val USER_AGENT = "DroidTravel/${BuildConfig.VERSION_NAME} (Android; open source, GPL-3.0)"
    }
}

package com.example.myapplication.viewmodel

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.R
import com.example.myapplication.model.ConnectionState
import com.example.myapplication.model.CustomAction
import com.example.myapplication.repository.ComputerControlRepository
import com.example.myapplication.ssh.SecurityHelper
import com.example.myapplication.ssh.SshConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SnackbarEvent(
    val message: String,
    val isError: Boolean = false,
    val retry: (() -> Unit)? = null
)

class ControlViewModel(
    private val repository: ComputerControlRepository,
    private val securityHelper: SecurityHelper,
    private val appContext: Context
) : ViewModel() {

    private val _sshConfig = MutableStateFlow(securityHelper.getConfig())
    val sshConfig: StateFlow<SshConfig> = _sshConfig

    private val _connectionState = MutableStateFlow<ConnectionState>(
        if (_sshConfig.value.isConfigured()) ConnectionState.Idle else ConnectionState.NotConfigured
    )
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _volumePercent = MutableStateFlow(20)
    val volumePercent: StateFlow<Int> = _volumePercent

    private val _isSettingVolume = MutableStateFlow(false)
    val isSettingVolume: StateFlow<Boolean> = _isSettingVolume

    private val _firefoxRunning = MutableStateFlow<Boolean?>(null)
    val firefoxRunning: StateFlow<Boolean?> = _firefoxRunning

    private val _firefoxBusy = MutableStateFlow(false)
    val firefoxBusy: StateFlow<Boolean> = _firefoxBusy

    private var volumeSyncJob: Job? = null

    private val _snackbarEvents = Channel<SnackbarEvent>(Channel.CONFLATED)
    val snackbarEvents = _snackbarEvents.receiveAsFlow()

    private var lastNotificationMessage: String? = null
    private var lastNotificationAt = 0L

    private fun notify(message: String, isError: Boolean = false, retry: (() -> Unit)? = null) {
        val now = SystemClock.elapsedRealtime()
        // Rapid repeated taps produce the same message many times. Keep only
        // one notification per short window so snackbars do not queue up.
        if (message == lastNotificationMessage && now - lastNotificationAt < 1500L) {
            return
        }
        lastNotificationMessage = message
        lastNotificationAt = now
        _snackbarEvents.trySend(SnackbarEvent(message, isError, retry))
    }

    val actions: StateFlow<List<CustomAction>> = repository.allActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.initializeDefaults()
        }
    }

    fun getHostKeyFingerprint(host: String, port: Int): String? =
        securityHelper.getHostKeyFingerprint(host, port)

    fun importPrivateKey(contentResolver: ContentResolver, uri: Uri): Result<String> =
        securityHelper.importPrivateKey(contentResolver, uri)

    fun resetHostKey(host: String, port: Int) {
        securityHelper.clearHostKeyFingerprint(host, port)
        viewModelScope.launch {
            repository.disconnect()
        }
    }

    fun updateConfig(newConfig: SshConfig) {
        _sshConfig.value = newConfig
        securityHelper.saveConfig(newConfig)
        if (!newConfig.isConfigured()) {
            _connectionState.value = ConnectionState.NotConfigured
            _firefoxRunning.value = null
        } else if (_connectionState.value is ConnectionState.NotConfigured ||
            _connectionState.value is ConnectionState.Error
        ) {
            _connectionState.value = ConnectionState.Idle
        }
    }

    private fun ensureConfigured(): Boolean {
        if (_sshConfig.value.isConfigured()) return true
        _connectionState.value = ConnectionState.NotConfigured
        _firefoxRunning.value = null
        return false
    }

    fun addAction(
        name: String,
        command: String,
        icon: String,
        requiresSudo: Boolean,
        requiresConfirmation: Boolean = false,
        colorName: String = "Blue"
    ) {
        viewModelScope.launch {
            repository.addAction(
                CustomAction(
                    name = name,
                    command = command,
                    iconName = icon,
                    requiresSudo = requiresSudo,
                    requiresConfirmation = requiresConfirmation,
                    colorName = colorName
                )
            )
        }
    }

    fun updateAction(action: CustomAction) {
        viewModelScope.launch {
            repository.addAction(action) // Room's OnConflictStrategy.REPLACE will handle the update
        }
    }

    fun reorderActions(actions: List<CustomAction>) {
        viewModelScope.launch {
            repository.reorderActions(actions)
        }
    }

    fun deleteAction(action: CustomAction) {
        viewModelScope.launch {
            repository.deleteAction(action)
        }
    }

    fun executeAction(action: CustomAction) {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            _connectionState.value = ConnectionState.Connecting
            repository.executeAction(action)
            val result = repository.lastResult.value
            if (result?.isSuccess == true) {
                _connectionState.value = ConnectionState.Connected
                notify(appContext.getString(R.string.snackbar_action_completed, action.name))
            } else {
                val message = result?.exceptionOrNull()?.message ?: appContext.getString(R.string.unknown_error)
                _connectionState.value = ConnectionState.Error(message)
                notify(appContext.getString(R.string.snackbar_action_failed, message), isError = true, retry = { executeAction(action) })
            }
        }
    }

    fun testConnection() {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            _connectionState.value = ConnectionState.Connecting
            val result = repository.testConnection()
            if (result.isSuccess) {
                _connectionState.value = ConnectionState.Connected
                notify(appContext.getString(R.string.snackbar_connected))
                refreshVolume()
                refreshFirefoxStatus()
            } else {
                val message = result.exceptionOrNull()?.message ?: appContext.getString(R.string.connection_failed)
                _connectionState.value = ConnectionState.Error(message)
                notify(appContext.getString(R.string.snackbar_connection_failed, message), isError = true, retry = { testConnection() })
            }
        }
    }

    fun refreshVolume() {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            val result = repository.getVolumePercent()
            if (result.isSuccess) {
                _volumePercent.value = result.getOrDefault(_volumePercent.value)
                if (_connectionState.value !is ConnectionState.Error) {
                    _connectionState.value = ConnectionState.Connected
                }
            } else {
                val message = result.exceptionOrNull()?.message ?: appContext.getString(R.string.failed_to_read_volume)
                _connectionState.value = ConnectionState.Error(message)
                notify(appContext.getString(R.string.snackbar_volume_read_failed, message), isError = true, retry = { refreshVolume() })
            }
        }
    }

    fun refreshFirefoxStatus() {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            _firefoxBusy.value = true
            try {
                repository.isFirefoxRunning()
                    .onSuccess { _firefoxRunning.value = it }
                    .onFailure { error ->
                        _firefoxRunning.value = null
                        notify(
                            appContext.getString(
                                R.string.snackbar_firefox_status_failed,
                                error.message ?: appContext.getString(R.string.unknown_error)
                            ),
                            isError = true,
                            retry = { refreshFirefoxStatus() }
                        )
                    }
            } finally {
                _firefoxBusy.value = false
            }
        }
    }

    fun toggleFirefox() {
        if (_firefoxBusy.value || !ensureConfigured()) return
        viewModelScope.launch {
            _firefoxBusy.value = true
            try {
                val current = _firefoxRunning.value ?: repository.isFirefoxRunning().getOrNull()
                if (current == null) {
                    _firefoxRunning.value = null
                    _connectionState.value = ConnectionState.Error(appContext.getString(R.string.firefox_status_unknown))
                    notify(
                        appContext.getString(R.string.failed_to_read_firefox_status),
                        isError = true,
                        retry = { toggleFirefox() }
                    )
                    return@launch
                }
                val target = !current
                val result = repository.setFirefoxRunning(target)
                if (result.isSuccess) {
                    _firefoxRunning.value = target
                    _connectionState.value = ConnectionState.Connected
                    notify(appContext.getString(if (target) R.string.firefox_turn_on else R.string.firefox_turn_off))
                } else {
                    val message = result.exceptionOrNull()?.message ?: appContext.getString(R.string.firefox_change_failed)
                    _connectionState.value = ConnectionState.Error(message)
                    notify(appContext.getString(R.string.snackbar_firefox_toggle_failed, message), isError = true, retry = { toggleFirefox() })
                }
            } finally {
                _firefoxBusy.value = false
            }
        }
    }

    fun onVolumeChange(newPercent: Float) {
        _volumePercent.value = newPercent.toInt().coerceIn(0, 100)
    }

    fun commitVolume(percent: Float) {
        if (!ensureConfigured()) return
        val target = percent.toInt().coerceIn(0, 100)
        _volumePercent.value = target
        volumeSyncJob?.cancel()
        volumeSyncJob = viewModelScope.launch {
            _isSettingVolume.value = true
            val result = repository.setVolumePercent(target)
            _isSettingVolume.value = false
            if (result.isSuccess) {
                _connectionState.value = ConnectionState.Connected
                notify(appContext.getString(R.string.snackbar_volume_set, target))
            } else {
                val message = result.exceptionOrNull()?.message ?: appContext.getString(R.string.failed_to_set_volume)
                _connectionState.value = ConnectionState.Error(message)
                notify(appContext.getString(R.string.snackbar_volume_set_failed, message), isError = true, retry = { commitVolume(target.toFloat()) })
            }
        }
    }
}

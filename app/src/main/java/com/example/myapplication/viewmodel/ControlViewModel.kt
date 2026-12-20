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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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

    private val _keyboardLocked = MutableStateFlow<Boolean?>(null)
    val keyboardLocked: StateFlow<Boolean?> = _keyboardLocked

    private val _keyboardLockBusy = MutableStateFlow(false)
    val keyboardLockBusy: StateFlow<Boolean> = _keyboardLockBusy

    private var volumeSyncJob: Job? = null

    private val _snackbarEvents = Channel<SnackbarEvent>(Channel.CONFLATED)
    val snackbarEvents = _snackbarEvents.receiveAsFlow()

    private val _missingInputTools = MutableStateFlow<List<String>?>(null)
    val missingInputTools: StateFlow<List<String>?> = _missingInputTools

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
            _keyboardLocked.value = null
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
        _keyboardLocked.value = null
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

    fun refreshKeyboardLockStatus() {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            _keyboardLockBusy.value = true
            try {
                repository.isKeyboardLocked()
                    .onSuccess { _keyboardLocked.value = it }
                    .onFailure { error ->
                        _keyboardLocked.value = null
                        notify(
                            appContext.getString(
                                R.string.snackbar_keyboard_lock_status_failed,
                                error.message ?: appContext.getString(R.string.unknown_error)
                            ),
                            isError = true,
                            retry = { refreshKeyboardLockStatus() }
                        )
                    }
            } finally {
                _keyboardLockBusy.value = false
            }
        }
    }

    fun toggleKeyboardLock() {
        if (_keyboardLockBusy.value || !ensureConfigured()) return
        viewModelScope.launch {
            _keyboardLockBusy.value = true
            try {
                val current = _keyboardLocked.value ?: repository.isKeyboardLocked().getOrNull()
                if (current == null) {
                    _keyboardLocked.value = null
                    _connectionState.value = ConnectionState.Error(
                        appContext.getString(R.string.keyboard_lock_status_unknown)
                    )
                    notify(
                        appContext.getString(R.string.failed_to_read_keyboard_lock),
                        isError = true,
                        retry = { toggleKeyboardLock() }
                    )
                    return@launch
                }
                val target = !current
                val result = repository.toggleKeyboardLock()
                if (result.isSuccess) {
                    _keyboardLocked.value = target
                    _connectionState.value = ConnectionState.Connected
                    notify(
                        appContext.getString(
                            if (target) R.string.keyboard_lock_enabled
                            else R.string.keyboard_lock_disabled
                        )
                    )
                } else {
                    val message = result.exceptionOrNull()?.message
                        ?: appContext.getString(R.string.keyboard_lock_change_failed)
                    _connectionState.value = ConnectionState.Error(message)
                    notify(
                        appContext.getString(R.string.snackbar_keyboard_lock_toggle_failed, message),
                        isError = true,
                        retry = { toggleKeyboardLock() }
                    )
                }
            } finally {
                _keyboardLockBusy.value = false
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

    // ---------------------------------------------------------------------
    // Remote mouse & keyboard
    // ---------------------------------------------------------------------

    private val pointerBatcher = DeltaBatcher(
        scope = viewModelScope,
        send = { dx, dy -> repository.movePointer(dx, dy) },
        onError = { reportInputFailure(it) }
    )

    // Finger pixels -> wlrctl wheel units (one wheel notch ~ 12 px).
    private val scrollBatcher = DeltaBatcher(
        scope = viewModelScope,
        send = { dy, dx -> repository.scrollPointer(dy, dx) },
        onError = { reportInputFailure(it) }
    )

    private fun reportInputFailure(result: Result<*>) {
        val error = result.exceptionOrNull() ?: return
        val message = error.message ?: appContext.getString(R.string.unknown_error)
        // "wlrctl: command not found" etc. are clearer with the install hint.
        notify(appContext.getString(R.string.snackbar_input_failed, message), isError = true)
    }

    fun refreshInputTools() {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            repository.checkInputTools()
                .onSuccess { _missingInputTools.value = it }
                .onFailure { _missingInputTools.value = null }
        }
    }

    fun movePointer(dxPixels: Float, dyPixels: Float) {
        if (!ensureConfigured()) return
        pointerBatcher.add(dxPixels * POINTER_SCALE, dyPixels * POINTER_SCALE)
    }

    fun scrollPointer(dyPixels: Float, dxPixels: Float = 0f) {
        if (!ensureConfigured()) return
        scrollBatcher.add(dyPixels / SCROLL_PIXELS_PER_UNIT, dxPixels / SCROLL_PIXELS_PER_UNIT)
    }

    fun clickMouse(button: String) {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            reportInputFailure(repository.clickPointer(button))
        }
    }

    /**
     * Sends an edit as backspaces followed by inserted text in one coroutine so
     * a mid-string change cannot arrive at the PC out of order.
     */
    fun sendTextEdit(backspaces: Int, insertedText: String) {
        if (backspaces <= 0 && insertedText.isEmpty()) return
        if (!ensureConfigured()) return
        viewModelScope.launch {
            if (backspaces > 0) {
                val deleteResult = repository.pressKey("BackSpace", backspaces)
                if (deleteResult.isFailure) {
                    reportInputFailure(deleteResult)
                    return@launch
                }
            }
            if (insertedText.isNotEmpty()) {
                reportInputFailure(repository.typeText(insertedText))
            }
        }
    }

    fun pressKey(key: String) {
        if (!ensureConfigured()) return
        viewModelScope.launch {
            reportInputFailure(repository.pressKey(key, 1))
        }
    }

    private companion object {
        // The phone screen is smaller than the PC desktop, so amplify finger
        // movement a little to make crossing the desktop comfortable.
        const val POINTER_SCALE = 1.6f
        const val SCROLL_PIXELS_PER_UNIT = 12f
    }
}

/**
 * Coalesces high-frequency touch deltas and forwards them at ~60 Hz so a fast
 * drag does not open one SSH channel per touch event. Sub-unit remainders are
 * kept until they add up to a whole pixel/scroll unit.
 */
private class DeltaBatcher(
    private val scope: CoroutineScope,
    private val send: suspend (dx: Int, dy: Int) -> Result<*>,
    private val onError: (Result<*>) -> Unit
) {
    private val lock = Any()
    private var pendingX = 0f
    private var pendingY = 0f
    private var running = false

    fun add(dx: Float, dy: Float) {
        synchronized(lock) {
            pendingX += dx
            pendingY += dy
            if (running) return
            running = true
        }
        scope.launch {
            try {
                while (true) {
                    val step = synchronized(lock) {
                        val ix = pendingX.roundToInt()
                        val iy = pendingY.roundToInt()
                        pendingX -= ix
                        pendingY -= iy
                        if (ix == 0 && iy == 0) {
                            running = false
                            return@synchronized null
                        }
                        ix to iy
                    } ?: break
                    val result = send(step.first, step.second)
                    if (result.isFailure) {
                        synchronized(lock) {
                            pendingX = 0f
                            pendingY = 0f
                            running = false
                        }
                        onError(result)
                        break
                    }
                    delay(16)
                }
            } catch (e: CancellationException) {
                synchronized(lock) { running = false }
                throw e
            } catch (e: Exception) {
                synchronized(lock) {
                    pendingX = 0f
                    pendingY = 0f
                    running = false
                }
                onError(Result.failure<Any?>(e))
            }
        }
    }
}

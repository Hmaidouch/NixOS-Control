package com.example.myapplication.repository

import android.util.Base64
import com.example.myapplication.model.ActionDao
import com.example.myapplication.model.CustomAction
import com.example.myapplication.ssh.SecurityHelper
import com.example.myapplication.ssh.SshClientManager
import com.example.myapplication.ssh.SshConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.IOException

class ComputerControlRepository(
    private val actionDao: ActionDao,
    private val securityHelper: SecurityHelper,
    private val sshClientManager: SshClientManager
) {
    private val _lastResult = MutableStateFlow<Result<String>?>(null)
    val lastResult: StateFlow<Result<String>?> = _lastResult

    val allActions: Flow<List<CustomAction>> = actionDao.getAllActions()

    suspend fun initializeDefaults() {
        val actions = actionDao.getAllActionsList()
        
        // Remove old actions that are now handled by dedicated UI controls.
        actions.forEach { action ->
            if (action.name == "Disable Network" || action.name == "Enable Network" ||
                action.name == "Firefox ON" || action.name == "Firefox OFF"
            ) {
                actionDao.deleteAction(action)
            }
        }

        if (actionDao.getCount() == 0 || (actionDao.getCount() == 1 && actions.any { it.name == "Shutdown" })) {
            // Add new defaults if they don't exist
            val currentActions = actionDao.getAllActionsList()
            if (currentActions.none { it.name == "Volume 20%" }) {
                actionDao.insertAction(CustomAction(name = "Volume 20%", command = "wpctl set-volume @DEFAULT_AUDIO_SINK@ 20%", iconName = "Refresh", requiresSudo = false))
            }
            if (currentActions.none { it.name == "Test LS" }) {
                actionDao.insertAction(CustomAction(name = "Test LS", command = "ls", iconName = "Terminal", requiresSudo = false))
            }
            if (currentActions.none { it.name == "Shutdown" }) {
                actionDao.insertAction(
                    CustomAction(
                        name = "Shutdown",
                        command = "shutdown -h now",
                        iconName = "Power",
                        requiresSudo = true,
                        requiresConfirmation = true
                    )
                )
            }
        }
    }

    suspend fun addAction(action: CustomAction) {
        val actionToInsert = if (action.id == 0) {
            action.copy(sortOrder = actionDao.getMaxSortOrder() + 1)
        } else {
            action
        }
        actionDao.insertAction(actionToInsert)
    }

    suspend fun reorderActions(actions: List<CustomAction>) {
        actionDao.updateActions(
            actions.mapIndexed { index, action -> action.copy(sortOrder = index) }
        )
    }

    suspend fun deleteAction(action: CustomAction) = actionDao.deleteAction(action)

    private fun configuredConfig(): SshConfig? =
        securityHelper.getConfig().takeIf { it.isConfigured() }

    private fun <T> notConfiguredResult(): Result<T> =
        Result.failure(IOException("SSH is not configured"))

    suspend fun executeAction(action: CustomAction) {
        val config = configuredConfig()
        if (config == null) {
            _lastResult.value = notConfiguredResult()
            return
        }
        val result = sshClientManager.executeCommand(config, action.command, useSudo = action.requiresSudo)
        _lastResult.value = result
    }

    suspend fun isFirefoxRunning(): Result<Boolean> {
        val config = configuredConfig() ?: return notConfiguredResult()
        // Use the NixOS helper script that reports the state of the isolated Firefox
        // network namespace (it prints "Firefox network: ON" or "... OFF").
        return sshClientManager.executeCommand(config, "firefox-net-status", useSudo = true)
            .map { output ->
                val lastLine = output.trim().lineSequence().lastOrNull().orEmpty()
                lastLine.endsWith("ON", ignoreCase = true)
            }
    }

    suspend fun setFirefoxRunning(running: Boolean): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        val command = if (running) "firefox-net-on" else "firefox-net-off"
        val result = sshClientManager.executeCommand(config, command, useSudo = true)
        _lastResult.value = result
        return result
    }

    suspend fun setVolumePercent(percent: Int): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        val clamped = percent.coerceIn(0, 100)
        val value = String.format(java.util.Locale.US, "%.2f", clamped / 100.0)
        val command = "wpctl set-volume @DEFAULT_AUDIO_SINK@ $value"
        val result = sshClientManager.executeCommand(config, command, useSudo = false)
        _lastResult.value = result
        return result
    }

    suspend fun getVolumePercent(): Result<Int> {
        val config = configuredConfig()
        if (config == null) {
            val error = IOException("SSH is not configured")
            _lastResult.value = Result.failure(error)
            return Result.failure(error)
        }
        val result = sshClientManager.executeCommand(config, "wpctl get-volume @DEFAULT_AUDIO_SINK@", useSudo = false)
        return result.fold(
            onSuccess = { output ->
                val percent = parseWpctlVolumePercent(output)
                if (percent != null) {
                    _lastResult.value = Result.success(output.trim())
                    Result.success(percent)
                } else {
                    val error = IOException("Could not parse volume output: ${output.trim()}")
                    _lastResult.value = Result.failure(error)
                    Result.failure(error)
                }
            },
            onFailure = { error ->
                _lastResult.value = Result.failure(error)
                Result.failure(error)
            }
        )
    }

    suspend fun testConnection(): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        return sshClientManager.executeCommand(config, "whoami")
    }

    // ---------------------------------------------------------------------
    // Remote mouse & keyboard (Wayland / niri via wlrctl + wtype)
    // ---------------------------------------------------------------------

    /**
     * SSH exec channels do not inherit the desktop session environment, so the
     * Wayland client tools need the runtime dir and display socket resolved
     * explicitly. `id -u` keeps this correct for whichever user is configured.
     */
    private val inputEnvPrefix: String = buildString {
        append("export PATH=\"/run/current-system/sw/bin:\$PATH\"; ")
        append("export LC_ALL=C.UTF-8; ")
        append("export XDG_RUNTIME_DIR=\"/run/user/\$(id -u)\"; ")
        append("if [ -z \"\${WAYLAND_DISPLAY:-}\" ]; then ")
        append("WAYLAND_DISPLAY=\$(ls \"\$XDG_RUNTIME_DIR\" 2>/dev/null ")
        append("| grep -E '^wayland-[0-9]+\$' | head -n1); ")
        append("export WAYLAND_DISPLAY; fi; ")
    }

    private suspend fun runInputCommand(command: String): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        return sshClientManager.executeCommand(config, inputEnvPrefix + command)
    }

    /** Moves the cursor by [dx]/[dy] pixels relative to its current position. */
    suspend fun movePointer(dx: Int, dy: Int): Result<String> {
        if (dx == 0 && dy == 0) return Result.success("")
        return runInputCommand("wlrctl pointer move $dx $dy")
    }

    /** Clicks a mouse button: `left`, `right` or `middle`. */
    suspend fun clickPointer(button: String): Result<String> {
        require(button == "left" || button == "right" || button == "middle") {
            "Unsupported mouse button: $button"
        }
        return runInputCommand("wlrctl pointer click $button")
    }

    /** Scrolls the wheel by [dy] vertical and [dx] horizontal units. */
    suspend fun scrollPointer(dy: Int, dx: Int = 0): Result<String> {
        if (dy == 0 && dx == 0) return Result.success("")
        return runInputCommand("wlrctl pointer scroll $dy $dx")
    }

    /**
     * Types arbitrary Unicode text (including Arabic) with wtype. The text is
     * base64-encoded so it never needs shell escaping, and wtype's `-` mode
     * reads it from stdin.
     */
    suspend fun typeText(text: String): Result<String> {
        if (text.isEmpty()) return Result.success("")
        val encoded = Base64.encodeToString(
            text.toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        return runInputCommand("printf %s '$encoded' | base64 -d | wtype -")
    }

    /** Presses [key] [times] times (only allowlisted keysyms are accepted). */
    suspend fun pressKey(key: String, times: Int = 1): Result<String> {
        require(key in ALLOWED_KEYS) { "Unsupported key: $key" }
        var remaining = times
        while (remaining > 0) {
            val batch = minOf(remaining, MAX_KEYS_PER_COMMAND)
            val args = List(batch) { "-k $key" }.joinToString(" ")
            val result = runInputCommand("wtype $args")
            if (result.isFailure) return result
            remaining -= batch
        }
        return Result.success("")
    }

    /** Returns the names of input tools missing on the remote host. */
    suspend fun checkInputTools(): Result<List<String>> {
        val config = configuredConfig() ?: return notConfiguredResult()
        val command = inputEnvPrefix +
            "for tool in wlrctl wtype; do " +
            "command -v \"\$tool\" >/dev/null 2>&1 || echo \"\$tool\"; done"
        return sshClientManager.executeCommand(config, command).map { output ->
            output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }

    // ---------------------------------------------------------------------
    // Keyboard lock (keyboard-lock.service via the keyboard_toggle script)
    // ---------------------------------------------------------------------

    // keyboard_toggle lives in the user's home-manager profile and the tools
    // it calls (systemctl/notify-send) are in the system profile.
    private val desktopToolPrefix: String =
        "export PATH=\"/etc/profiles/per-user/\$(id -un)/bin:/run/current-system/sw/bin:\$PATH\"; "

    /** Reads the keyboard-lock state using the same script as the Waybar button. */
    suspend fun isKeyboardLocked(): Result<Boolean> {
        val config = configuredConfig() ?: return notConfiguredResult()
        return sshClientManager.executeCommand(
            config,
            desktopToolPrefix + "keyboard_toggle status"
        ).map { output ->
            // The script prints JSON with "class":"locked" or "class":"unlocked".
            output.contains("\"class\":\"locked\"")
        }
    }

    /** Toggles keyboard-lock.service through keyboard_toggle (polkit, no sudo). */
    suspend fun toggleKeyboardLock(): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        val result = sshClientManager.executeCommand(
            config,
            desktopToolPrefix + "keyboard_toggle toggle"
        )
        _lastResult.value = result
        return result
    }

    suspend fun disconnect() = sshClientManager.disconnect()

    private companion object {
        const val MAX_KEYS_PER_COMMAND = 32
        val ALLOWED_KEYS = setOf(
            "BackSpace", "Return", "Tab", "Escape", "Delete",
            "Left", "Right", "Up", "Down", "Home", "End", "space"
        )
    }
}

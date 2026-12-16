package com.example.myapplication.repository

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

    private fun parseWpctlVolumePercent(output: String): Int? {
        val match = Regex("([0-9]+(?:\\.[0-9]+)?)").find(output) ?: return null
        val raw = match.value.toFloatOrNull() ?: return null
        val percent = if (raw <= 1.5f) raw * 100f else raw
        return percent.toInt().coerceIn(0, 100)
    }

    suspend fun testConnection(): Result<String> {
        val config = configuredConfig() ?: return notConfiguredResult()
        return sshClientManager.executeCommand(config, "whoami")
    }

    suspend fun disconnect() = sshClientManager.disconnect()
}

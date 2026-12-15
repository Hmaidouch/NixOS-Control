package com.example.myapplication.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.model.ConnectionState
import com.example.myapplication.model.CustomAction
import com.example.myapplication.repository.ComputerControlRepository
import com.example.myapplication.ssh.SecurityHelper
import com.example.myapplication.ssh.SshConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ControlViewModel(
    private val repository: ComputerControlRepository,
    private val securityHelper: SecurityHelper
) : ViewModel() {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _sshConfig = MutableStateFlow(securityHelper.getConfig())
    val sshConfig: StateFlow<SshConfig> = _sshConfig

    private val _volumePercent = MutableStateFlow(20)
    val volumePercent: StateFlow<Int> = _volumePercent

    private val _isSettingVolume = MutableStateFlow(false)
    val isSettingVolume: StateFlow<Boolean> = _isSettingVolume

    private var volumeSyncJob: Job? = null

    val actions: StateFlow<List<CustomAction>> = repository.allActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.initializeDefaults()
        }
    }

    fun updateConfig(newConfig: SshConfig) {
        _sshConfig.value = newConfig
        securityHelper.saveConfig(newConfig)
    }

    fun addAction(name: String, command: String, icon: String, requiresSudo: Boolean) {
        viewModelScope.launch {
            repository.addAction(CustomAction(name = name, command = command, iconName = icon, requiresSudo = requiresSudo))
        }
    }

    fun updateAction(action: CustomAction) {
        viewModelScope.launch {
            repository.addAction(action) // Room's OnConflictStrategy.REPLACE will handle the update
        }
    }

    fun deleteAction(action: CustomAction) {
        viewModelScope.launch {
            repository.deleteAction(action)
        }
    }

    fun executeAction(action: CustomAction) {
        viewModelScope.launch {
            _connectionState.value = ConnectionState.Connecting
            repository.executeAction(action)
            val result = repository.lastResult.value
            if (result?.isSuccess == true) {
                _connectionState.value = ConnectionState.Connected
            } else {
                _connectionState.value = ConnectionState.Error(result?.exceptionOrNull()?.message ?: "Unknown error")
            }
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            _connectionState.value = ConnectionState.Connecting
            val result = repository.testConnection()
            if (result.isSuccess) {
                _connectionState.value = ConnectionState.Connected
                refreshVolume()
            } else {
                _connectionState.value = ConnectionState.Error(result.exceptionOrNull()?.message ?: "Connection failed")
            }
        }
    }

    fun refreshVolume() {
        viewModelScope.launch {
            val result = repository.getVolumePercent()
            if (result.isSuccess) {
                _volumePercent.value = result.getOrDefault(_volumePercent.value)
                if (_connectionState.value !is ConnectionState.Error) {
                    _connectionState.value = ConnectionState.Connected
                }
            } else {
                _connectionState.value = ConnectionState.Error(result.exceptionOrNull()?.message ?: "Failed to read volume")
            }
        }
    }

    fun onVolumeChange(newPercent: Float) {
        _volumePercent.value = newPercent.toInt().coerceIn(0, 100)
    }

    fun commitVolume(percent: Float) {
        val target = percent.toInt().coerceIn(0, 100)
        _volumePercent.value = target
        volumeSyncJob?.cancel()
        volumeSyncJob = viewModelScope.launch {
            _isSettingVolume.value = true
            val result = repository.setVolumePercent(target)
            _isSettingVolume.value = false
            if (result.isSuccess) {
                _connectionState.value = ConnectionState.Connected
            } else {
                _connectionState.value = ConnectionState.Error(result.exceptionOrNull()?.message ?: "Failed to set volume")
            }
        }
    }
}

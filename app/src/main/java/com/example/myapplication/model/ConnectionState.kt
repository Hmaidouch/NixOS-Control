package com.example.myapplication.model

sealed interface ConnectionState {
    object Idle : ConnectionState
    object NotConfigured : ConnectionState
    object Connecting : ConnectionState
    object Connected : ConnectionState
    data class Error(val message: String) : ConnectionState
}

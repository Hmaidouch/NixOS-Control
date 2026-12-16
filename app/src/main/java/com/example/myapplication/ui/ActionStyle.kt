package com.example.myapplication.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

val ACTION_ICON_NAMES = listOf(
    "Terminal",
    "Power",
    "Wifi",
    "WifiOff",
    "Lock",
    "Refresh",
    "Home",
    "Settings",
    "Volume",
    "Play",
    "Stop",
    "Restart",
    "Download",
    "Upload",
    "Computer",
    "Language"
)

val ACTION_COLOR_NAMES = listOf(
    "Blue",
    "Green",
    "Red",
    "Orange",
    "Purple",
    "Teal",
    "Gray"
)

fun getIconForName(name: String): ImageVector {
    return when (name) {
        "Power" -> Icons.Default.PowerSettingsNew
        "Wifi" -> Icons.Default.SignalWifiStatusbar4Bar
        "WifiOff" -> Icons.Default.SignalWifiOff
        "Terminal" -> Icons.Default.Terminal
        "Lock" -> Icons.Default.Lock
        "Refresh" -> Icons.Default.Refresh
        "Home" -> Icons.Default.Home
        "Settings" -> Icons.Default.Settings
        "Volume" -> Icons.Default.VolumeUp
        "Play" -> Icons.Default.PlayArrow
        "Stop" -> Icons.Default.Stop
        "Restart" -> Icons.Default.RestartAlt
        "Download" -> Icons.Default.Download
        "Upload" -> Icons.Default.Upload
        "Computer" -> Icons.Default.Computer
        "Language" -> Icons.Default.Language
        else -> Icons.Default.Code
    }
}

fun getActionColor(name: String): Color {
    return when (name) {
        "Green" -> Color(0xFF16A34A)
        "Red" -> Color(0xFFDC2626)
        "Orange" -> Color(0xFFEA580C)
        "Purple" -> Color(0xFF9333EA)
        "Teal" -> Color(0xFF0D9488)
        "Gray" -> Color(0xFF64748B)
        "Blue" -> Color(0xFF2563EB)
        else -> Color(0xFF2563EB)
    }
}

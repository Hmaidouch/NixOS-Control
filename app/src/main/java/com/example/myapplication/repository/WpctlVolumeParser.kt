package com.example.myapplication.repository

/**
 * Parses `wpctl get-volume @DEFAULT_AUDIO_SINK@` output.
 *
 * Examples:
 * - "Volume: 0.50" -> 50
 * - "Volume: 0.45 [MUTED]" -> 45
 * - "Volume: 75" -> 75
 *
 * Returns null when no numeric volume can be found.
 */
fun parseWpctlVolumePercent(output: String): Int? {
    val match = Regex("([0-9]+(?:\\.[0-9]+)?)").find(output) ?: return null
    val raw = match.value.toFloatOrNull() ?: return null
    val percent = if (raw <= 1.5f) raw * 100f else raw
    return percent.toInt().coerceIn(0, 100)
}

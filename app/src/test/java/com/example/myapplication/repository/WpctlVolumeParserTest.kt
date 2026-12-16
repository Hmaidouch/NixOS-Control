package com.example.myapplication.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WpctlVolumeParserTest {

    @Test
    fun parsesFractionalVolumeAsPercent() {
        assertEquals(50, parseWpctlVolumePercent("Volume: 0.50"))
        assertEquals(45, parseWpctlVolumePercent("Volume: 0.45 [MUTED]"))
    }

    @Test
    fun parsesIntegerPercentOutput() {
        assertEquals(75, parseWpctlVolumePercent("Volume: 75"))
        assertEquals(100, parseWpctlVolumePercent("Volume: 120"))
    }

    @Test
    fun clampsVolumeToValidRange() {
        assertEquals(0, parseWpctlVolumePercent("Volume: 0.00"))
        assertEquals(100, parseWpctlVolumePercent("Volume: 1.25"))
    }

    @Test
    fun returnsNullWhenNoNumberIsPresent() {
        assertNull(parseWpctlVolumePercent(""))
        assertNull(parseWpctlVolumePercent("Volume: unavailable"))
    }
}

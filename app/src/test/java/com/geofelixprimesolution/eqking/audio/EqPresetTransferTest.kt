package com.geofelixprimesolution.eqking.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetTransferTest {

    @Test
    fun graphicEqExportAndImport_roundTripsBandsGainAndSpatial() {
        val bands = listOf(0.8f, 0.6f, 0.2f, 0.0f, -0.1f, 0.1f, 0.3f, 0.4f)
        val exported = EqPresetTransfer.exportAsGraphicEq(
            name = "Sony Reference",
            bands = bands,
            masterGain = -0.2f,
            isSpatialAudioEnabled = true
        )

        val imported = EqPresetTransfer.parseImport(exported).getOrThrow()
        assertEquals("Sony Reference", imported.name)
        assertTrue(imported.isSpatialAudioEnabled)
        assertEquals(-0.2f, imported.masterGain, 0.01f)
        assertEquals(8, imported.bands.size)
        bands.forEachIndexed { idx, expected ->
            assertEquals(expected, imported.bands[idx], 0.01f)
        }
    }

    @Test
    fun jsonExportAndImport_roundTripsCleanly() {
        val bands = listOf(-0.4f, -0.2f, 0f, 0.3f, 0.5f, 0.4f, 0.2f, 0.1f)
        val json = EqPresetTransfer.exportAsJson(
            name = "Studio \"Warm\" Mix",
            bands = bands,
            masterGain = 0.1f,
            isSpatialAudioEnabled = false
        )

        val imported = EqPresetTransfer.parseImport(json).getOrThrow()
        assertEquals("Studio \"Warm\" Mix", imported.name)
        assertFalse(imported.isSpatialAudioEnabled)
        assertEquals(0.1f, imported.masterGain, 0.01f)
        bands.forEachIndexed { idx, expected ->
            assertEquals(expected, imported.bands[idx], 0.01f)
        }
    }

    @Test
    fun autoEqMultiBandImport_usesLogFrequencyInterpolation() {
        // Real-world AutoEQ GraphicEQ snippet with non-matching center frequencies
        val autoEqTxt = """
            Preamp: -3.0 dB
            GraphicEQ: 20 -3.0; 100 0.0; 200 6.0; 1000 0.0; 4000 -4.5; 16000 3.0
        """.trimIndent()

        val imported = EqPresetTransfer.parseImport(autoEqTxt, fallbackName = "HD 650 AutoEQ").getOrThrow()
        assertEquals("HD 650 AutoEQ", imported.name)
        assertEquals(-3.0f / 15f, imported.masterGain, 0.005f)
        // Exact points: 1000 Hz -> 0.0 dB, 4000 Hz -> -4.5 dB
        assertEquals(0f, imported.bands[4], 0.005f)
        assertEquals(-4.5f / 15f, imported.bands[6], 0.005f)
        // 8000 Hz is log-halfway between 4000 Hz (-4.5 dB) and 16000 Hz (+3.0 dB) => -0.75 dB
        assertEquals(-0.75f / 15f, imported.bands[7], 0.01f)
        // 125 Hz is log2(125/100) / log2(2) ≈ 0.3219 of the way from 0 dB to +6 dB => +1.93 dB
        assertEquals(1.93f / 15f, imported.bands[1], 0.01f)
    }

    @Test
    fun equalizerApoParametricImport_parsesFiltersAndPreamp() {
        val apoTxt = """
            Preamp: -4.5 dB
            Filter 1: ON PK Fc 62 Hz Gain 6.0 dB Q 1.41
            Filter 2: ON PK Fc 250 Hz Gain -3.0 dB Q 1.41
            Filter 3: ON PK Fc 1000 Hz Gain 0.0 dB Q 1.41
            Filter 4: ON PK Fc 8000 Hz Gain 4.5 dB Q 1.41
        """.trimIndent()

        val imported = EqPresetTransfer.parseImport(apoTxt, fallbackName = "APO Target").getOrThrow()
        assertEquals("APO Target", imported.name)
        assertEquals("Equalizer APO", imported.sourceFormat)
        assertEquals(-4.5f / 15f, imported.masterGain, 0.005f)
        assertEquals(6.0f / 15f, imported.bands[0], 0.005f)
        assertEquals(-3.0f / 15f, imported.bands[2], 0.005f)
        assertEquals(0.0f, imported.bands[4], 0.005f)
        assertEquals(4.5f / 15f, imported.bands[7], 0.005f)
    }

    @Test
    fun invalidOrEmptyInput_returnsFailure() {
        assertTrue(EqPresetTransfer.parseImport("").isFailure)
        assertTrue(EqPresetTransfer.parseImport("just some random notes").isFailure)
        assertTrue(EqPresetTransfer.parseImport("""{"name":"Bad","bandsDb":[1,2]}""").isFailure)
    }
}

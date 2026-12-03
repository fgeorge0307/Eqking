package com.geofelixprimesolution.eqking.audio

import com.geofelixprimesolution.eqking.audio.EqPresetCatalog.toBandList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetCatalogTest {

    @Test
    fun `all built-in presets have unique case-insensitive names and valid 8-band ranges`() {
        val all = EqPresetCatalog.allBuiltInPresets()
        assertTrue(all.size >= 15)

        val uniqueLower = all.map { it.name.lowercase() }.toSet()
        assertEquals("Preset names must be unique", all.size, uniqueLower.size)

        all.forEach { preset ->
            val bands = preset.toBandList()
            assertEquals("Expected 8 EQ bands for ${preset.name}", 8, bands.size)
            bands.forEach { gain ->
                assertTrue(
                    "Band gain $gain out of [-1f, 1f] for ${preset.name}",
                    gain in -1f..1f
                )
            }
        }
    }

    @Test
    fun `flatPreset has all zero bands and spatial audio disabled`() {
        val flat = EqPresetCatalog.flatPreset
        assertEquals("Flat", flat.name)
        assertEquals(false, flat.isSpatialAudioEnabled)
        assertEquals(List(8) { 0f }, flat.toBandList())
    }

    @Test
    fun `findBuiltInByName resolves case-insensitively and trims whitespace`() {
        val sony = EqPresetCatalog.findBuiltInByName("  sony clear bass ")
        assertNotNull(sony)
        assertEquals("Sony Clear Bass", sony?.name)

        val bass = EqPresetCatalog.findBuiltInByName("BASS BOOST")
        assertNotNull(bass)
        assertEquals("Bass Boost", bass?.name)

        assertNull(EqPresetCatalog.findBuiltInByName("   "))
        assertNull(EqPresetCatalog.findBuiltInByName("Nonexistent Preset"))
    }
}

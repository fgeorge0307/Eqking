package com.geofelixprimesolution.eqking.audio

import com.geofelixprimesolution.eqking.data.EqProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileMemoryTest {

    private val oemPresets = listOf(
        EqProfile(0, "Sony Clear Bass", false, 0.8f, 0.6f, 0.2f, 0.0f, -0.1f, 0.1f, 0.3f, 0.4f),
        EqProfile(0, "B&O Beosonic", true, 0.6f, 0.3f, -0.1f, -0.2f, 0.1f, 0.3f, 0.5f, 0.6f),
        EqProfile(0, "AirPods Max (Adaptive)", true, 0.3f, 0.1f, 0.0f, 0.0f, 0.1f, 0.1f, 0.3f, 0.2f),
        EqProfile(0, "Sonos Cinema", true, 0.7f, 0.5f, 0.2f, 0.0f, 0.2f, 0.4f, 0.6f, 0.5f),
        EqProfile(0, "KEF Audiophile", false, 0.1f, 0.0f, -0.1f, -0.1f, 0.0f, 0.1f, 0.2f, 0.1f),
        EqProfile(0, "Nothing Punch", false, 0.7f, 0.5f, 0.1f, -0.2f, 0.0f, 0.2f, 0.5f, 0.6f),
        EqProfile(0, "Bose Warm Signature", false, 0.5f, 0.4f, 0.1f, 0.0f, 0.1f, 0.2f, 0.1f, -0.1f),
        EqProfile(0, "Sennheiser Natural", false, 0.4f, 0.3f, 0.1f, 0.0f, 0.1f, 0.0f, 0.3f, 0.4f)
    )

    @Test
    fun codecRoundTrip_preservesMultipleDevicesAndSpecialCharacters() {
        val sony = DeviceEqProfile(
            deviceName = "Sony WH-1000XM5",
            presetName = "Late Night\tBass",
            bands = listOf(0.5f, 0.35f, 0.1f, -0.15f, 0.0f, 0.2f, 0.4f, 0.6f),
            masterGain = 0.25f,
            isSpatialAudioEnabled = true,
            isBassTunerEnabled = true,
            bassBoostStrength = 0.72f
        )
        val special = DeviceEqProfile(
            deviceName = "George's DAC \\ Desk\nRig | 24-bit",
            presetName = "Studio \\ Flat",
            bands = listOf(-0.2f, -0.1f, 0f, 0.1f, 0.2f, 0.1f, 0f, -0.1f),
            masterGain = -0.3f,
            isSpatialAudioEnabled = false,
            isBassTunerEnabled = false,
            bassBoostStrength = 0f
        )

        val encoded = DeviceEqProfileCodec.encode(
            mapOf(
                normalizeDeviceKey(sony.deviceName) to sony,
                normalizeDeviceKey(special.deviceName) to special
            )
        )
        val decoded = DeviceEqProfileCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals(sony, decoded[normalizeDeviceKey(sony.deviceName)])
        assertEquals(special, decoded[normalizeDeviceKey(special.deviceName)])
    }

    @Test
    fun codecDecode_handlesCorruptedLinesAndClampsOutOfRangeValues() {
        val raw = listOf(
            "corrupted line without tabs",
            "v2\tFuture\tPreset\t0,0,0,0,0,0,0,0\t0\tfalse\tfalse\t0",
            "v1\tBrokenBands\tCustom\t0.1,0.2\t0\tfalse\tfalse\t0",
            "v1\tFiiO BTR15\tCustom\t5.0,-9.0,NaN,0.1,0.2,0.3,0.4,0.5\t2.5\ttrue\ttrue\t-1.0"
        ).joinToString("\n")

        val decoded = DeviceEqProfileCodec.decode(raw)
        assertEquals(1, decoded.size)
        val profile = decoded["fiio btr15"]
        assertNotNull(profile)
        assertEquals(listOf(1f, -1f, 0f, 0.1f, 0.2f, 0.3f, 0.4f, 0.5f), profile!!.bands)
        assertEquals(1f, profile.masterGain, 0.0001f)
        assertEquals(0f, profile.bassBoostStrength, 0.0001f)
        assertTrue(profile.isSpatialAudioEnabled)
        assertTrue(profile.isBassTunerEnabled)
    }

    @Test
    fun matchesLiveState_detectsChangesAndToleratesTinyFloatDrift() {
        val saved = DeviceEqProfile(
            deviceName = "AirPods Pro",
            presetName = "Vocal Boost",
            bands = listOf(-0.2f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
            masterGain = 0.1f,
            isSpatialAudioEnabled = true,
            isBassTunerEnabled = false,
            bassBoostStrength = 0f
        )

        assertTrue(
            saved.matchesLiveState(
                presetName = "Vocal Boost",
                bands = listOf(-0.201f, -0.1f, 0.1f, 0.402f, 0.6f, 0.5f, 0.2f, 0f),
                masterGain = 0.102f,
                isSpatialAudioEnabled = true,
                isBassTunerEnabled = false,
                bassBoostStrength = 0f
            )
        )

        // Band moved noticeably
        assertFalse(
            saved.matchesLiveState(
                presetName = "Vocal Boost",
                bands = listOf(0.5f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
                masterGain = 0.1f,
                isSpatialAudioEnabled = true,
                isBassTunerEnabled = false,
                bassBoostStrength = 0f
            )
        )

        // Spatial toggle changed
        assertFalse(
            saved.matchesLiveState(
                presetName = "Vocal Boost",
                bands = saved.bands,
                masterGain = saved.masterGain,
                isSpatialAudioEnabled = false,
                isBassTunerEnabled = false,
                bassBoostStrength = 0f
            )
        )
    }

    @Test
    fun resolver_prioritizesSavedDeviceProfileOverOemAndPhoneSpeakerFlat() {
        val customSony = DeviceEqProfile(
            deviceName = "Sony WH-1000XM5",
            presetName = "My Studio Curve",
            bands = listOf(0.1f, 0.1f, 0.0f, 0.0f, 0.2f, 0.3f, 0.2f, 0.1f),
            masterGain = 0.15f,
            isSpatialAudioEnabled = true,
            isBassTunerEnabled = false,
            bassBoostStrength = 0f
        )
        val customSpeaker = DeviceEqProfile(
            deviceName = "Phone Speaker",
            presetName = "Vocal Boost",
            bands = listOf(-0.2f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
            masterGain = 0.2f,
            isSpatialAudioEnabled = false,
            isBassTunerEnabled = false,
            bassBoostStrength = 0f
        )
        val savedMap = mapOf(
            normalizeDeviceKey(customSony.deviceName) to customSony,
            normalizeDeviceKey(customSpeaker.deviceName) to customSpeaker
        )

        // 1. Saved profile wins over Sony OEM preset (even with different casing/whitespace)
        val sonyRes = DeviceAutoEqResolver.resolve("  SONY WH-1000XM5 ", savedMap, oemPresets)
        assertEquals(AutoEqResolution.SavedDevice(customSony), sonyRes)

        // 2. Saved profile wins over Phone Speaker flat reset
        val speakerRes = DeviceAutoEqResolver.resolve("Phone Speaker", savedMap, oemPresets)
        assertEquals(AutoEqResolution.SavedDevice(customSpeaker), speakerRes)

        // 3. Unsaved OEM device falls back to OEM Signature preset
        val boseRes = DeviceAutoEqResolver.resolve("Bose QuietComfort Ultra", savedMap, oemPresets)
        assertTrue(boseRes is AutoEqResolution.OemSignature)
        assertEquals("Bose Warm Signature", (boseRes as AutoEqResolution.OemSignature).preset.name)

        // 4. Unsaved Phone Speaker falls back to Flat
        val defaultSpeakerRes = DeviceAutoEqResolver.resolve("Phone Speaker", emptyMap(), oemPresets)
        assertEquals(AutoEqResolution.PhoneSpeakerFlat, defaultSpeakerRes)

        // 5. Unsaved generic device preserves current EQ
        val genericRes = DeviceAutoEqResolver.resolve("FiiO BTR15 DAC", savedMap, oemPresets)
        assertEquals(AutoEqResolution.NoChange, genericRes)
    }

    @Test
    fun repository_saveApplyAndRemoveDeviceProfileUpdatesStateFlows() {
        val profile = DeviceEqProfile(
            deviceName = "USB-C Hi-Res DAC",
            presetName = "Audiophile Warm",
            bands = listOf(0.3f, 0.2f, 0.1f, 0.0f, 0.1f, 0.2f, 0.15f, 0.05f),
            masterGain = -0.1f,
            isSpatialAudioEnabled = true,
            isBassTunerEnabled = true,
            bassBoostStrength = 0.45f
        )

        EqRepository.saveDeviceProfile(profile)
        assertEquals(profile, EqRepository.getDeviceProfile("usb-c hi-res dac"))

        EqRepository.applyDeviceProfile(profile)
        assertEquals(profile.bands, EqRepository.bands.value)
        assertEquals(profile.masterGain, EqRepository.masterGain.value, 0.0001f)
        assertEquals(profile.isSpatialAudioEnabled, EqRepository.isSpatialAudioEnabled.value)
        assertEquals(profile.isBassTunerEnabled, EqRepository.isBassTunerEnabled.value)
        assertEquals(profile.bassBoostStrength, EqRepository.bassBoostStrength.value, 0.0001f)
        assertEquals(profile.presetName, EqRepository.activePresetName.value)

        EqRepository.removeDeviceProfile("USB-C Hi-Res DAC")
        assertNull(EqRepository.getDeviceProfile("USB-C Hi-Res DAC"))
    }

    @Test
    fun repository_bypassCompareTogglesWithoutMutatingBands() {
        val originalBands = listOf(0.4f, 0.2f, 0f, -0.1f, 0.1f, 0.3f, 0.2f, 0.1f)
        EqRepository.setBands(originalBands)
        EqRepository.setBypassComparing(true)

        assertTrue(EqRepository.isBypassComparing.value)
        assertEquals(originalBands, EqRepository.bands.value)

        EqRepository.setBypassComparing(false)
        assertFalse(EqRepository.isBypassComparing.value)
        assertEquals(originalBands, EqRepository.bands.value)
    }
}

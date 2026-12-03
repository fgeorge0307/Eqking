package com.geofelixprimesolution.eqking.audio

import com.geofelixprimesolution.eqking.data.EqProfile

/**
 * Single source of truth for Eqking's built-in factory and OEM signature EQ presets.
 * Shared across UI ([EqViewModel]) and Android AppFunctions ([BaseEqkingAppFunctionService]).
 */
object EqPresetCatalog {

    val flatPreset = EqProfile(
        id = 0,
        name = "Flat",
        isSpatialAudioEnabled = false,
        band0 = 0f, band1 = 0f, band2 = 0f, band3 = 0f,
        band4 = 0f, band5 = 0f, band6 = 0f, band7 = 0f
    )

    val oemPresets: List<EqProfile> = listOf(
        EqProfile(0, "Sony Clear Bass", false, 0.8f, 0.6f, 0.2f, 0.0f, -0.1f, 0.1f, 0.3f, 0.4f),
        EqProfile(0, "B&O Beosonic", true, 0.6f, 0.3f, -0.1f, -0.2f, 0.1f, 0.3f, 0.5f, 0.6f),
        EqProfile(0, "AirPods Max (Adaptive)", true, 0.3f, 0.1f, 0.0f, 0.0f, 0.1f, 0.1f, 0.3f, 0.2f),
        EqProfile(0, "Sonos Cinema", true, 0.7f, 0.5f, 0.2f, 0.0f, 0.2f, 0.4f, 0.6f, 0.5f),
        EqProfile(0, "KEF Audiophile", false, 0.1f, 0.0f, -0.1f, -0.1f, 0.0f, 0.1f, 0.2f, 0.1f),
        EqProfile(0, "Nothing Punch", false, 0.7f, 0.5f, 0.1f, -0.2f, 0.0f, 0.2f, 0.5f, 0.6f),
        EqProfile(0, "Bose Warm Signature", false, 0.5f, 0.4f, 0.1f, 0.0f, 0.1f, 0.2f, 0.1f, -0.1f),
        EqProfile(0, "Sennheiser Natural", false, 0.4f, 0.3f, 0.1f, 0.0f, 0.1f, 0.0f, 0.3f, 0.4f)
    )

    val factoryPresets: List<EqProfile> = listOf(
        EqProfile(0, "Bass Boost", false, 0.8f, 0.6f, 0.3f, 0f, 0f, 0f, 0.2f, 0.2f),
        EqProfile(0, "Acoustic", false, 0.2f, 0.3f, 0.4f, 0.2f, 0.1f, 0.2f, 0.3f, 0.3f),
        EqProfile(0, "V-Shape (Pop)", true, 0.6f, 0.4f, 0.1f, -0.2f, -0.2f, 0.1f, 0.4f, 0.6f),
        EqProfile(0, "Vocal Boost", false, -0.2f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
        EqProfile(0, "Electronic", true, 0.7f, 0.5f, 0.1f, 0f, -0.1f, 0.2f, 0.4f, 0.5f),
        EqProfile(0, "Rock", false, 0.5f, 0.4f, 0.2f, 0f, -0.1f, 0.2f, 0.3f, 0.4f)
    )

    fun allBuiltInPresets(): List<EqProfile> =
        listOf(flatPreset) + factoryPresets + oemPresets

    fun findBuiltInByName(name: String): EqProfile? {
        val target = name.trim()
        if (target.isEmpty()) return null
        return allBuiltInPresets().firstOrNull { it.name.equals(target, ignoreCase = true) }
    }

    fun EqProfile.toBandList(): List<Float> =
        listOf(band0, band1, band2, band3, band4, band5, band6, band7)
}

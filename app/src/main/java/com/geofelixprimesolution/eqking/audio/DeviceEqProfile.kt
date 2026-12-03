package com.geofelixprimesolution.eqking.audio

import com.geofelixprimesolution.eqking.data.EqProfile
import java.util.Locale
import kotlin.math.abs

/**
 * Snapshot of a user's preferred EQ curve and core DSP settings pinned to a specific
 * audio output device (e.g., Bluetooth headphones, USB-C DAC, Wired Headphones, Phone Speaker).
 */
data class DeviceEqProfile(
    val deviceName: String,
    val presetName: String,
    val bands: List<Float>,
    val masterGain: Float,
    val isSpatialAudioEnabled: Boolean,
    val isBassTunerEnabled: Boolean,
    val bassBoostStrength: Float
) {
    /**
     * Returns true if this saved device snapshot matches the currently active EQ/DSP state
     * within floating-point tolerance.
     */
    fun matchesLiveState(
        presetName: String,
        bands: List<Float>,
        masterGain: Float,
        isSpatialAudioEnabled: Boolean,
        isBassTunerEnabled: Boolean,
        bassBoostStrength: Float
    ): Boolean {
        if (this.presetName != presetName) return false
        if (this.isSpatialAudioEnabled != isSpatialAudioEnabled) return false
        if (this.isBassTunerEnabled != isBassTunerEnabled) return false
        if (abs(this.masterGain - masterGain) > FLOAT_EPSILON) return false
        if (abs(this.bassBoostStrength - bassBoostStrength) > FLOAT_EPSILON) return false
        if (this.bands.size != BAND_COUNT || bands.size != BAND_COUNT) return false
        for (i in 0 until BAND_COUNT) {
            if (abs(this.bands[i] - bands[i]) > FLOAT_EPSILON) return false
        }
        return true
    }

    companion object {
        const val BAND_COUNT = 8
        private const val FLOAT_EPSILON = 0.005f
    }
}

/** Canonical lookup key for audio output device names (case- and whitespace-insensitive). */
fun normalizeDeviceKey(deviceName: String): String =
    deviceName.trim().lowercase(Locale.US)

/**
 * Pure-Kotlin, zero-reflection, R8-safe and JVM-unit-test-safe serializer for per-device EQ profiles.
 *
 * Avoids `org.json.JSONObject` (stubbed in Android local JVM tests) and Gson reflection
 * (vulnerable to R8 field stripping in release builds).
 */
object DeviceEqProfileCodec {
    private const val VERSION_TAG = "v1"
    private const val FIELD_SEPARATOR = '\t'
    private const val RECORD_SEPARATOR = '\n'
    private const val BAND_SEPARATOR = ','
    private const val EXPECTED_FIELDS = 8

    fun encode(profiles: Map<String, DeviceEqProfile>): String {
        if (profiles.isEmpty()) return ""
        return profiles.values
            .filter { it.deviceName.isNotBlank() }
            .sortedBy { normalizeDeviceKey(it.deviceName) }
            .joinToString(separator = RECORD_SEPARATOR.toString()) { profile ->
                val sanitizedBands = List(DeviceEqProfile.BAND_COUNT) { index ->
                    sanitizeFloat(profile.bands.getOrElse(index) { 0f }, -1f)
                }
                val encodedBands = sanitizedBands.joinToString(separator = BAND_SEPARATOR.toString())
                val sanitizedGain = sanitizeFloat(profile.masterGain, -1f)
                val sanitizedBass = sanitizeFloat(profile.bassBoostStrength, 0f)
                listOf(
                    VERSION_TAG,
                    escape(profile.deviceName.trim()),
                    escape(profile.presetName.trim().ifEmpty { "Custom" }),
                    encodedBands,
                    sanitizedGain.toString(),
                    profile.isSpatialAudioEnabled.toString(),
                    profile.isBassTunerEnabled.toString(),
                    sanitizedBass.toString()
                ).joinToString(separator = FIELD_SEPARATOR.toString())
            }
    }

    fun decode(raw: String?): Map<String, DeviceEqProfile> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, DeviceEqProfile>()
        raw.split(RECORD_SEPARATOR).forEach { line ->
            if (line.isBlank()) return@forEach
            val fields = line.split(FIELD_SEPARATOR)
            if (fields.size != EXPECTED_FIELDS || fields[0] != VERSION_TAG) return@forEach

            val deviceName = unescape(fields[1]).trim()
            if (deviceName.isEmpty()) return@forEach

            val presetName = unescape(fields[2]).trim().ifEmpty { "Custom" }
            val bandTokens = fields[3].split(BAND_SEPARATOR)
            if (bandTokens.size != DeviceEqProfile.BAND_COUNT) return@forEach

            val bands = bandTokens.map { token ->
                val parsed = token.toFloatOrNull() ?: return@forEach
                sanitizeFloat(parsed, -1f)
            }
            val masterGain = fields[4].toFloatOrNull()?.let { sanitizeFloat(it, -1f) } ?: return@forEach
            val spatial = fields[5].toBooleanStrictOrNull() ?: return@forEach
            val bassEnabled = fields[6].toBooleanStrictOrNull() ?: return@forEach
            val bassStrength = fields[7].toFloatOrNull()?.let { sanitizeFloat(it, 0f) } ?: return@forEach

            val profile = DeviceEqProfile(
                deviceName = deviceName,
                presetName = presetName,
                bands = bands,
                masterGain = masterGain,
                isSpatialAudioEnabled = spatial,
                isBassTunerEnabled = bassEnabled,
                bassBoostStrength = bassStrength
            )
            result[normalizeDeviceKey(deviceName)] = profile
        }
        return result
    }

    private fun sanitizeFloat(value: Float, min: Float): Float =
        if (value.isFinite()) value.coerceIn(min, 1f) else 0f

    private fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}

/** Result of resolving which EQ profile should auto-load for a connected output device. */
sealed interface AutoEqResolution {
    data class SavedDevice(val profile: DeviceEqProfile) : AutoEqResolution
    data class OemSignature(val preset: EqProfile) : AutoEqResolution
    data object PhoneSpeakerFlat : AutoEqResolution
    data object NoChange : AutoEqResolution
}

/**
 * Pure priority resolver for AutoEq device switching:
 * 1. User's remembered profile for the exact connected device (highest priority).
 * 2. Matching OEM signature sound preset (Sony, AirPods Max, B&O, Sonos, KEF, Nothing, Bose, Sennheiser).
 * 3. Clean Flat pass-through for internal "Phone Speaker" (if no custom speaker profile is saved).
 * 4. Preserve current EQ for unrecognized external devices without a saved profile.
 */
object DeviceAutoEqResolver {
    fun resolve(
        deviceName: String,
        savedProfiles: Map<String, DeviceEqProfile>,
        oemPresets: List<EqProfile>
    ): AutoEqResolution {
        val key = normalizeDeviceKey(deviceName)
        savedProfiles[key]?.let { return AutoEqResolution.SavedDevice(it) }

        val matchingPreset = oemPresets.firstOrNull { preset ->
            val presetName = preset.name.lowercase(Locale.US)
            when {
                presetName.contains("sony") && (key.contains("wh-") || key.contains("wf-") || key.contains("linkbuds")) -> true
                presetName.contains("airpods max") && key.contains("airpods max") -> true
                presetName.contains("b&o") && (key.contains("beoplay") || key.contains("h95") || key.contains("portal") || key.contains("hx")) -> true
                presetName.contains("sonos") && key.contains("sonos") -> true
                presetName.contains("kef") && (key.contains("mu7") || key.contains("kef")) -> true
                presetName.contains("nothing") && key.contains("nothing") -> true
                presetName.contains("bose") && (key.contains("quietcomfort") || key.contains("bose") || key.contains("qc")) -> true
                presetName.contains("sennheiser") && key.contains("momentum") -> true
                else -> false
            }
        }

        return when {
            matchingPreset != null -> AutoEqResolution.OemSignature(matchingPreset)
            key == "phone speaker" -> AutoEqResolution.PhoneSpeakerFlat
            else -> AutoEqResolution.NoChange
        }
    }
}

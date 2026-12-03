package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Singleton repository to bridge the Jetpack Compose ViewModel (UI)
 * and the Foreground Service (AudioEngine).
 *
 * EQ settings are persisted via SharedPreferences so that user-tuned
 * bands survive app restarts and process death.
 */
object EqRepository {
    private const val PREFS_NAME = "eqking_eq_prefs"
    private const val KEY_BAND_PREFIX = "band_"
    private const val KEY_MASTER_GAIN = "master_gain"
    private const val KEY_SPATIAL = "spatial_enabled"
    private const val KEY_PRESET_NAME = "active_preset_name"
    private const val KEY_STARTUP_PRESET = "startup_preset_name"  // null = none pinned
    private const val KEY_GLOBAL_EQ = "global_eq_enabled"
    private const val KEY_AUTO_EQ = "auto_eq_enabled"
    private const val KEY_THEME = "theme_preference"  // "system" | "dark" | "light"
    private const val KEY_REFRESH_RATE = "refresh_rate_preference" // "120hz" | "185hz"
    private const val KEY_GRAPHIC_EQ = "graphic_eq_enabled"
    private const val KEY_BASS_ENABLED = "bass_enabled"
    private const val KEY_BASS_STRENGTH = "bass_strength"
    private const val KEY_REVERB_ENABLED = "reverb_enabled"
    private const val KEY_REVERB_PRESET = "reverb_preset"
    private const val KEY_LIMITER_ENABLED = "limiter_enabled"
    private const val KEY_LIMITER_THRESHOLD = "limiter_threshold"
    private const val KEY_CHANNEL_BALANCE = "channel_balance"
    private const val KEY_DEVICE_PROFILES = "device_eq_profiles_v1"

    private var prefs: SharedPreferences? = null

    /** Call once from Application.onCreate() or EqService.onCreate() */
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Restore persisted values into StateFlows on startup
        val savedBands = (0..7).map { i ->
            prefs!!.getFloat("$KEY_BAND_PREFIX$i", 0f)
        }
        _bands.value = savedBands
        _masterGain.value = prefs!!.getFloat(KEY_MASTER_GAIN, 0f)
        _isSpatialAudioEnabled.value = prefs!!.getBoolean(KEY_SPATIAL, false)
        _activePresetName.value = prefs!!.getString(KEY_PRESET_NAME, "Flat") ?: "Flat"
        // Expose startup preset name so EqService can auto-load it
        _startupPresetName.value = prefs!!.getString(KEY_STARTUP_PRESET, null)
        _isGlobalEqEnabled.value = prefs!!.getBoolean(KEY_GLOBAL_EQ, true)
        _isAutoEqEnabled.value = prefs!!.getBoolean(KEY_AUTO_EQ, false)
        _isGraphicEqEnabled.value = prefs!!.getBoolean(KEY_GRAPHIC_EQ, true)
        _isBassTunerEnabled.value = prefs!!.getBoolean(KEY_BASS_ENABLED, false)
        _bassBoostStrength.value = prefs!!.getFloat(KEY_BASS_STRENGTH, 0f)
        _isReverbEnabled.value = prefs!!.getBoolean(KEY_REVERB_ENABLED, false)
        _reverbPreset.value = prefs!!.getInt(KEY_REVERB_PRESET, 0).toShort()
        _isLimiterEnabled.value = prefs!!.getBoolean(KEY_LIMITER_ENABLED, false)
        _limiterThreshold.value = prefs!!.getFloat(KEY_LIMITER_THRESHOLD, -6f)
        _channelBalance.value = prefs!!.getFloat(KEY_CHANNEL_BALANCE, 0f)
        _themePreference.value = prefs!!.getString(KEY_THEME, "system") ?: "system"
        val rawRate = prefs!!.getString(KEY_REFRESH_RATE, "120hz") ?: "120hz"
        _refreshRatePreference.value = if (rawRate == "185hz") "185hz" else "120hz"
        _deviceProfiles.value = DeviceEqProfileCodec.decode(
            prefs!!.getString(KEY_DEVICE_PROFILES, null)
        )
    }

    // 8-Band Equalizer Values (-1f to 1f)
    private val _bands = MutableStateFlow(List(8) { 0f })
    val bands: StateFlow<List<Float>> = _bands

    // Spatial Audio Status
    private val _isSpatialAudioEnabled = MutableStateFlow(false)
    val isSpatialAudioEnabled: StateFlow<Boolean> = _isSpatialAudioEnabled

    // Master Gain Status (-1f to 1f) mapping to (-15dB to +15dB)
    private val _masterGain = MutableStateFlow(0f)
    val masterGain: StateFlow<Float> = _masterGain

    // Used for external widgets and UI badge
    private val _activePresetName = MutableStateFlow("Flat")
    val activePresetName: StateFlow<String> = _activePresetName

    // Name of the preset the user wants to auto-load every time the app starts (null = none)
    private val _startupPresetName = MutableStateFlow<String?>(null)
    val startupPresetName: StateFlow<String?> = _startupPresetName

    // Theme preference: "system" | "dark" | "light"
    private val _themePreference = MutableStateFlow("system")
    val themePreference: StateFlow<String> = _themePreference

    // Refresh rate preference: "120hz" (default) | "185hz" (max)
    private val _refreshRatePreference = MutableStateFlow("120hz")
    val refreshRatePreference: StateFlow<String> = _refreshRatePreference

    private val _isGlobalEqEnabled = MutableStateFlow(true)
    val isGlobalEqEnabled: StateFlow<Boolean> = _isGlobalEqEnabled

    private val _isAutoEqEnabled = MutableStateFlow(false)
    val isAutoEqEnabled: StateFlow<Boolean> = _isAutoEqEnabled

    private val _isGraphicEqEnabled = MutableStateFlow(true)
    val isGraphicEqEnabled: StateFlow<Boolean> = _isGraphicEqEnabled

    private val _isBassTunerEnabled = MutableStateFlow(false)
    val isBassTunerEnabled: StateFlow<Boolean> = _isBassTunerEnabled

    private val _bassBoostStrength = MutableStateFlow(0f)
    val bassBoostStrength: StateFlow<Float> = _bassBoostStrength

    private val _isReverbEnabled = MutableStateFlow(false)
    val isReverbEnabled: StateFlow<Boolean> = _isReverbEnabled

    private val _reverbPreset = MutableStateFlow<Short>(0)
    val reverbPreset: StateFlow<Short> = _reverbPreset

    private val _isLimiterEnabled = MutableStateFlow(false)
    val isLimiterEnabled: StateFlow<Boolean> = _isLimiterEnabled

    private val _limiterThreshold = MutableStateFlow(-6f)
    val limiterThreshold: StateFlow<Float> = _limiterThreshold

    private val _channelBalance = MutableStateFlow(0f)
    val channelBalance: StateFlow<Float> = _channelBalance

    // Remembered per-device EQ profiles keyed by normalizeDeviceKey(deviceName)
    private val _deviceProfiles = MutableStateFlow<Map<String, DeviceEqProfile>>(emptyMap())
    val deviceProfiles: StateFlow<Map<String, DeviceEqProfile>> = _deviceProfiles

    // Ephemeral Studio A/B Bypass Compare flag (never persisted across cold starts)
    private val _isBypassComparing = MutableStateFlow(false)
    val isBypassComparing: StateFlow<Boolean> = _isBypassComparing

    /**
     * Updates the in-memory band value only — no disk write. Called on every drag sample
     * (many times/sec), so persisting here would mean a SharedPreferences commit per frame.
     * Call [persistBands] once the drag gesture ends to flush the final values to disk.
     */
    fun updateBand(index: Int, value: Float) {
        val current = _bands.value.toMutableList()
        current[index] = value
        _bands.value = current
        _activePresetName.value = "Custom"
    }

    /** Flushes the current in-memory band values to disk. Call once per gesture, not per sample. */
    fun persistBands() {
        prefs?.edit()?.apply {
            _bands.value.forEachIndexed { i, v -> putFloat("$KEY_BAND_PREFIX$i", v) }
            putString(KEY_PRESET_NAME, _activePresetName.value)
            apply()
        }
    }

    fun setBands(newBands: List<Float>) {
        _bands.value = newBands
        prefs?.edit()?.apply {
            newBands.forEachIndexed { i, v -> putFloat("$KEY_BAND_PREFIX$i", v) }
            apply()
        }
    }

    fun setSpatialAudio(enabled: Boolean) {
        _isSpatialAudioEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_SPATIAL, enabled) }
    }

    fun setMasterGain(gain: Float) {
        _masterGain.value = gain
        prefs?.edit { putFloat(KEY_MASTER_GAIN, gain) }
    }

    fun setActivePresetName(name: String) {
        _activePresetName.value = name
        prefs?.edit { putString(KEY_PRESET_NAME, name) }
    }

    /** Pin a preset name to auto-load on every cold start. Pass null to clear. */
    fun setStartupPreset(name: String?) {
        _startupPresetName.value = name
        prefs?.edit { putString(KEY_STARTUP_PRESET, name) }
    }
    /** Persist the user's chosen theme preference. Values: "system", "dark", "light". */
    fun setThemePreference(theme: String) {
        _themePreference.value = theme
        prefs?.edit { putString(KEY_THEME, theme) }
    }

    /** Persist the user's chosen refresh rate policy. Values: "120hz", "185hz". */
    fun setRefreshRatePreference(policy: String) {
        val normalized = if (policy == "185hz") "185hz" else "120hz"
        _refreshRatePreference.value = normalized
        prefs?.edit { putString(KEY_REFRESH_RATE, normalized) }
    }
    fun getStartupPresetName(): String? = _startupPresetName.value

    fun setGlobalEqEnabled(enabled: Boolean) {
        _isGlobalEqEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_GLOBAL_EQ, enabled) }
    }

    fun setAutoEqEnabled(enabled: Boolean) {
        _isAutoEqEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_AUTO_EQ, enabled) }
    }

    fun setGraphicEqEnabled(enabled: Boolean) {
        _isGraphicEqEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_GRAPHIC_EQ, enabled) }
    }

    fun setBassTunerEnabled(enabled: Boolean) {
        _isBassTunerEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_BASS_ENABLED, enabled) }
    }

    fun setBassBoostStrength(strength: Float) {
        _bassBoostStrength.value = strength
        prefs?.edit { putFloat(KEY_BASS_STRENGTH, strength) }
    }

    fun setReverbEnabled(enabled: Boolean) {
        _isReverbEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_REVERB_ENABLED, enabled) }
    }

    fun setReverbPreset(preset: Short) {
        _reverbPreset.value = preset
        prefs?.edit { putInt(KEY_REVERB_PRESET, preset.toInt()) }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _isLimiterEnabled.value = enabled
        prefs?.edit { putBoolean(KEY_LIMITER_ENABLED, enabled) }
    }

    fun setLimiterThreshold(threshold: Float) {
        _limiterThreshold.value = threshold
        prefs?.edit { putFloat(KEY_LIMITER_THRESHOLD, threshold) }
    }

    fun setChannelBalance(balance: Float) {
        _channelBalance.value = balance
        prefs?.edit { putFloat(KEY_CHANNEL_BALANCE, balance) }
    }

    /** Saves or overwrites a remembered EQ/DSP snapshot for an audio output device. */
    fun saveDeviceProfile(profile: DeviceEqProfile) {
        val key = normalizeDeviceKey(profile.deviceName)
        if (key.isEmpty()) return
        val updated = _deviceProfiles.value.toMutableMap()
        updated[key] = profile
        _deviceProfiles.value = updated
        persistDeviceProfiles(updated)
    }

    /** Removes any remembered EQ/DSP snapshot for [deviceName]. */
    fun removeDeviceProfile(deviceName: String) {
        val key = normalizeDeviceKey(deviceName)
        if (!_deviceProfiles.value.containsKey(key)) return
        val updated = _deviceProfiles.value.toMutableMap()
        updated.remove(key)
        _deviceProfiles.value = updated
        persistDeviceProfiles(updated)
    }

    fun getDeviceProfile(deviceName: String): DeviceEqProfile? =
        _deviceProfiles.value[normalizeDeviceKey(deviceName)]

    /** Atomically restores a saved [DeviceEqProfile] to live state and persists it. */
    fun applyDeviceProfile(profile: DeviceEqProfile) {
        val sanitizedBands = List(DeviceEqProfile.BAND_COUNT) { i ->
            profile.bands.getOrElse(i) { 0f }.coerceIn(-1f, 1f)
        }
        val gain = profile.masterGain.coerceIn(-1f, 1f)
        val bassStrength = profile.bassBoostStrength.coerceIn(0f, 1f)
        val presetName = profile.presetName.ifBlank { "Custom" }

        _bands.value = sanitizedBands
        _masterGain.value = gain
        _isSpatialAudioEnabled.value = profile.isSpatialAudioEnabled
        _isBassTunerEnabled.value = profile.isBassTunerEnabled
        _bassBoostStrength.value = bassStrength
        _activePresetName.value = presetName

        prefs?.edit()?.apply {
            sanitizedBands.forEachIndexed { i, v -> putFloat("$KEY_BAND_PREFIX$i", v) }
            putFloat(KEY_MASTER_GAIN, gain)
            putBoolean(KEY_SPATIAL, profile.isSpatialAudioEnabled)
            putBoolean(KEY_BASS_ENABLED, profile.isBassTunerEnabled)
            putFloat(KEY_BASS_STRENGTH, bassStrength)
            putString(KEY_PRESET_NAME, presetName)
            apply()
        }
    }

    fun setBypassComparing(comparing: Boolean) {
        _isBypassComparing.value = comparing
    }

    private fun persistDeviceProfiles(profiles: Map<String, DeviceEqProfile>) {
        prefs?.edit { putString(KEY_DEVICE_PROFILES, DeviceEqProfileCodec.encode(profiles)) }
    }
}
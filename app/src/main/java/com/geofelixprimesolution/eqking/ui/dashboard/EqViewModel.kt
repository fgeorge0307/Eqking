package com.geofelixprimesolution.eqking.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.geofelixprimesolution.eqking.audio.BluetoothDeviceScanner
import com.geofelixprimesolution.eqking.audio.ConnectedHeadphone
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.data.EqProfile
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EqViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = EqDatabase.getDatabase(application).eqProfileDao()
    private val bluetoothScanner = BluetoothDeviceScanner(application)

    // Pull from the shared EqRepository (The UI will observe this, the Service will react to it)
    val bands: StateFlow<List<Float>> = EqRepository.bands
    val isSpatialAudioEnabled: StateFlow<Boolean> = EqRepository.isSpatialAudioEnabled
    val masterGain: StateFlow<Float> = EqRepository.masterGain
    val activePresetName: StateFlow<String> = EqRepository.activePresetName
    val startupPresetName: StateFlow<String?> = EqRepository.startupPresetName
    val themePreference: StateFlow<String> = EqRepository.themePreference
    val refreshRatePreference: StateFlow<String> = EqRepository.refreshRatePreference
    val isGlobalEqEnabled: StateFlow<Boolean> = EqRepository.isGlobalEqEnabled
    val isAutoEqEnabled: StateFlow<Boolean> = EqRepository.isAutoEqEnabled
    val isGraphicEqEnabled: StateFlow<Boolean> = EqRepository.isGraphicEqEnabled
    val isBassTunerEnabled: StateFlow<Boolean> = EqRepository.isBassTunerEnabled
    val bassBoostStrength: StateFlow<Float> = EqRepository.bassBoostStrength
    val isReverbEnabled: StateFlow<Boolean> = EqRepository.isReverbEnabled
    val reverbPreset: StateFlow<Short> = EqRepository.reverbPreset
    val isLimiterEnabled: StateFlow<Boolean> = EqRepository.isLimiterEnabled
    val limiterThreshold: StateFlow<Float> = EqRepository.limiterThreshold
    val channelBalance: StateFlow<Float> = EqRepository.channelBalance

    // We assume it's true to allow UI interaction; the engine does the hardware verification under the hood.
    val isSpatialAudioAvailable = true

    // Expose all saved profiles to the UI
    val savedProfiles: StateFlow<List<EqProfile>> = dao.getAllProfiles()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Expose connected Bluetooth Headphone state to the UI
    val connectedDevice: StateFlow<ConnectedHeadphone> = bluetoothScanner.connectedDevice
        .stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            ConnectedHeadphone("Phone Speaker", "PCM Lossless", "24-bit / 48kHz", true, null)
        )

    // ──────────────────────────────────────────────────────────────────────────
    // OEM Signature Sounds (Custom Targets for Premium Headphones)
    // ──────────────────────────────────────────────────────────────────────────
    val oemPresets = listOf(
        EqProfile(0, "Sony Clear Bass", false, 0.8f, 0.6f, 0.2f, 0.0f, -0.1f, 0.1f, 0.3f, 0.4f),
        EqProfile(0, "B&O Beosonic", true, 0.6f, 0.3f, -0.1f, -0.2f, 0.1f, 0.3f, 0.5f, 0.6f),
        EqProfile(0, "AirPods Max (Adaptive)", true, 0.3f, 0.1f, 0.0f, 0.0f, 0.1f, 0.1f, 0.3f, 0.2f),
        EqProfile(0, "Sonos Cinema", true, 0.7f, 0.5f, 0.2f, 0.0f, 0.2f, 0.4f, 0.6f, 0.5f),
        EqProfile(0, "KEF Audiophile", false, 0.1f, 0.0f, -0.1f, -0.1f, 0.0f, 0.1f, 0.2f, 0.1f),
        EqProfile(0, "Nothing Punch", false, 0.7f, 0.5f, 0.1f, -0.2f, 0.0f, 0.2f, 0.5f, 0.6f),
        EqProfile(0, "Bose Warm Signature", false, 0.5f, 0.4f, 0.1f, 0.0f, 0.1f, 0.2f, 0.1f, -0.1f),
        EqProfile(0, "Sennheiser Natural", false, 0.4f, 0.3f, 0.1f, 0.0f, 0.1f, 0.0f, 0.3f, 0.4f)
    )

    // ──────────────────────────────────────────────────────────────────────────
    // Classic Factory Presets
    // ──────────────────────────────────────────────────────────────────────────
    val factoryPresets = listOf(
        EqProfile(0, "Bass Boost", false, 0.8f, 0.6f, 0.3f, 0f, 0f, 0f, 0.2f, 0.2f),
        EqProfile(0, "Acoustic", false, 0.2f, 0.3f, 0.4f, 0.2f, 0.1f, 0.2f, 0.3f, 0.3f),
        EqProfile(0, "V-Shape (Pop)", true, 0.6f, 0.4f, 0.1f, -0.2f, -0.2f, 0.1f, 0.4f, 0.6f),
        EqProfile(0, "Vocal Boost", false, -0.2f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
        EqProfile(0, "Electronic", true, 0.7f, 0.5f, 0.1f, 0f, -0.1f, 0.2f, 0.4f, 0.5f),
        EqProfile(0, "Rock", false, 0.5f, 0.4f, 0.2f, 0f, -0.1f, 0.2f, 0.3f, 0.4f)
    )

    init {
        EqRepository.init(application)
        // Start scanning immediately and observe for OEM preset auto-switching
        bluetoothScanner.startScanning()
        // Auto-switch to OEM Signature Presets ONLY when AutoEq is enabled
        viewModelScope.launch {
            combine(
                bluetoothScanner.connectedDevice,
                EqRepository.isAutoEqEnabled
            ) { device, autoEqEnabled ->
                Pair(device, autoEqEnabled)
            }.collect { (device, autoEqEnabled) ->
                if (!autoEqEnabled) return@collect
                val lowerName = device.name.lowercase()
                
                val matchingPreset = oemPresets.firstOrNull { preset ->
                    val presetName = preset.name.lowercase()
                    when {
                        presetName.contains("sony") && (lowerName.contains("wh-") || lowerName.contains("wf-") || lowerName.contains("linkbuds")) -> true
                        presetName.contains("airpods max") && lowerName.contains("airpods max") -> true
                        presetName.contains("b&o") && (lowerName.contains("beoplay") || lowerName.contains("h95") || lowerName.contains("portal") || lowerName.contains("hx")) -> true
                        presetName.contains("sonos") && lowerName.contains("sonos") -> true
                        presetName.contains("kef") && (lowerName.contains("mu7") || lowerName.contains("kef")) -> true
                        presetName.contains("nothing") && lowerName.contains("nothing") -> true
                        presetName.contains("bose") && (lowerName.contains("quietcomfort") || lowerName.contains("bose") || lowerName.contains("qc")) -> true
                        presetName.contains("sennheiser") && lowerName.contains("momentum") -> true
                        else -> false
                    }
                }

                if (matchingPreset != null) {
                    // Auto-load the detected signature EQ
                    loadFactoryPreset(matchingPreset)
                } else if (device.name == "Phone Speaker") {
                    // Provide a flat, clean pass-through for the hi-res internal speaker
                    resetToFlat()
                }
            }
        }
    }

    fun updateBand(index: Int, rawValue: Float) {
        val clampedValue = rawValue.coerceIn(-1f, 1f)
        EqRepository.updateBand(index, clampedValue)
    }

    /** Call once when a drag gesture on the EQ curve ends, to flush bands to disk. */
    fun commitBandEdits() {
        EqRepository.persistBands()
    }

    fun updateMasterGain(rawValue: Float) {
        val clampedValue = rawValue.coerceIn(-1f, 1f)
        EqRepository.setMasterGain(clampedValue)
    }

    fun toggleSpatialAudio(enabled: Boolean) {
        EqRepository.setSpatialAudio(enabled)
    }

    fun toggleGlobalEq(enabled: Boolean) {
        EqRepository.setGlobalEqEnabled(enabled)
    }

    fun toggleAutoEq(enabled: Boolean) {
        EqRepository.setAutoEqEnabled(enabled)
    }

    fun toggleGraphicEq(enabled: Boolean) {
        EqRepository.setGraphicEqEnabled(enabled)
    }

    fun toggleBassTuner(enabled: Boolean) {
        EqRepository.setBassTunerEnabled(enabled)
    }

    fun updateBassStrength(strength: Float) {
        EqRepository.setBassBoostStrength(strength)
    }

    fun toggleReverb(enabled: Boolean) {
        EqRepository.setReverbEnabled(enabled)
    }

    fun updateReverbPreset(preset: Short) {
        EqRepository.setReverbPreset(preset)
    }

    fun toggleLimiter(enabled: Boolean) {
        EqRepository.setLimiterEnabled(enabled)
    }

    fun updateLimiterThreshold(threshold: Float) {
        EqRepository.setLimiterThreshold(threshold)
    }

    fun updateChannelBalance(balance: Float) {
        EqRepository.setChannelBalance(balance)
    }

    fun resetToFlat() {
        val flatBands = List(8) { 0f }
        EqRepository.setBands(flatBands)
        EqRepository.setMasterGain(0f)
        EqRepository.setActivePresetName("Flat")
    }

    fun loadFactoryPreset(preset: EqProfile) {
        loadProfile(preset)
    }

    /** Pin or unpin a preset to auto-load on every cold start. */
    fun setStartupPreset(presetName: String?) {
        EqRepository.setStartupPreset(presetName)
    }

    /** Persist the user's chosen app theme. Values: "system", "dark", "light". */
    fun setThemePreference(theme: String) {
        EqRepository.setThemePreference(theme)
    }

    /** Persist the user's chosen refresh rate policy. Values: "120hz", "185hz". */
    fun setRefreshRatePreference(policy: String) {
        EqRepository.setRefreshRatePreference(policy)
    }

    // Room Database Operations
    fun saveCurrentProfile(name: String) {
        val currentBands = bands.value
        val profile = EqProfile(
            name = name,
            isSpatialAudioEnabled = isSpatialAudioEnabled.value,
            band0 = currentBands[0],
            band1 = currentBands[1],
            band2 = currentBands[2],
            band3 = currentBands[3],
            band4 = currentBands[4],
            band5 = currentBands[5],
            band6 = currentBands[6],
            band7 = currentBands[7]
        )
        viewModelScope.launch {
            dao.insertProfile(profile)
            EqRepository.setActivePresetName(name)
        }
    }

    fun loadProfile(profile: EqProfile) {
        toggleSpatialAudio(profile.isSpatialAudioEnabled)
        val loadedBands = listOf(
            profile.band0, profile.band1, profile.band2, profile.band3,
            profile.band4, profile.band5, profile.band6, profile.band7
        )
        EqRepository.setBands(loadedBands)
        EqRepository.setActivePresetName(profile.name)
    }

    fun deleteProfile(profile: EqProfile) {
        viewModelScope.launch {
            dao.deleteProfile(profile)
        }
    }

    fun scanBluetoothDevices() {
        bluetoothScanner.startScanning()
    }

    override fun onCleared() {
        super.onCleared()
        bluetoothScanner.stopScanning()
    }
}
package com.geofelixprimesolution.eqking.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.geofelixprimesolution.eqking.audio.AutoEqResolution
import com.geofelixprimesolution.eqking.audio.BluetoothDeviceScanner
import com.geofelixprimesolution.eqking.audio.ConnectedHeadphone
import com.geofelixprimesolution.eqking.audio.DeviceAutoEqResolver
import com.geofelixprimesolution.eqking.audio.DeviceEqProfile
import com.geofelixprimesolution.eqking.audio.EqPresetTransfer
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.ImportedEqPreset
import com.geofelixprimesolution.eqking.audio.normalizeDeviceKey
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
    val deviceProfiles: StateFlow<Map<String, DeviceEqProfile>> = EqRepository.deviceProfiles
    val isBypassComparing: StateFlow<Boolean> = EqRepository.isBypassComparing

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
    // OEM Signature Sounds & Factory Presets (shared catalog)
    // ──────────────────────────────────────────────────────────────────────────
    val oemPresets = com.geofelixprimesolution.eqking.audio.EqPresetCatalog.oemPresets
    val factoryPresets = com.geofelixprimesolution.eqking.audio.EqPresetCatalog.factoryPresets

    init {
        EqRepository.init(application)
        // Start scanning immediately and observe for per-device / OEM preset auto-switching
        bluetoothScanner.startScanning()
        // Auto-recall saved per-device profiles (highest priority) or OEM signatures ONLY when AutoEq is enabled
        viewModelScope.launch {
            var lastResolvedDeviceKey: String? = null
            var wasAutoEqEnabled = false
            combine(
                bluetoothScanner.connectedDevice,
                EqRepository.isAutoEqEnabled
            ) { device, autoEqEnabled ->
                Pair(device, autoEqEnabled)
            }.collect { (device, autoEqEnabled) ->
                if (!autoEqEnabled) {
                    wasAutoEqEnabled = false
                    lastResolvedDeviceKey = null
                    return@collect
                }
                val deviceKey = normalizeDeviceKey(device.name)
                // Only auto-apply when AutoEq transitions OFF -> ON or the connected output changes
                if (wasAutoEqEnabled && lastResolvedDeviceKey == deviceKey) return@collect
                wasAutoEqEnabled = true
                lastResolvedDeviceKey = deviceKey

                when (
                    val resolution = DeviceAutoEqResolver.resolve(
                        deviceName = device.name,
                        savedProfiles = EqRepository.deviceProfiles.value,
                        oemPresets = oemPresets
                    )
                ) {
                    is AutoEqResolution.SavedDevice -> EqRepository.applyDeviceProfile(resolution.profile)
                    is AutoEqResolution.OemSignature -> loadFactoryPreset(resolution.preset)
                    AutoEqResolution.PhoneSpeakerFlat -> resetToFlat()
                    AutoEqResolution.NoChange -> Unit
                }
            }
        }
    }

    fun updateBand(index: Int, rawValue: Float) {
        if (EqRepository.isBypassComparing.value) EqRepository.setBypassComparing(false)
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
        EqRepository.setBypassComparing(false)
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
        EqRepository.setBypassComparing(false)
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

    fun setBypassComparing(comparing: Boolean) {
        EqRepository.setBypassComparing(comparing)
    }

    fun toggleBypassComparing() {
        EqRepository.setBypassComparing(!EqRepository.isBypassComparing.value)
    }

    /** Captures the live EQ curve & DSP state and binds it to the currently connected audio device. */
    fun saveCurrentProfileForConnectedDevice() {
        val deviceName = connectedDevice.value.name.trim()
        if (deviceName.isEmpty()) return
        val snapshot = DeviceEqProfile(
            deviceName = deviceName,
            presetName = activePresetName.value.ifBlank { "Custom" },
            bands = bands.value.toList(),
            masterGain = masterGain.value,
            isSpatialAudioEnabled = isSpatialAudioEnabled.value,
            isBassTunerEnabled = isBassTunerEnabled.value,
            bassBoostStrength = bassBoostStrength.value
        )
        EqRepository.saveDeviceProfile(snapshot)
    }

    /** Removes the remembered EQ/DSP snapshot for the currently connected audio device. */
    fun clearProfileForConnectedDevice() {
        val deviceName = connectedDevice.value.name.trim()
        if (deviceName.isEmpty()) return
        EqRepository.removeDeviceProfile(deviceName)
    }

    /** Applies any saved per-device profile immediately (e.g., from Settings manager). */
    fun applySavedDeviceProfile(profile: DeviceEqProfile) {
        EqRepository.setBypassComparing(false)
        EqRepository.applyDeviceProfile(profile)
    }

    /** Deletes a saved per-device profile by name (even when that device is not connected). */
    fun deleteDeviceProfile(deviceName: String) {
        EqRepository.removeDeviceProfile(deviceName)
    }

    /** Exports the active live EQ state in universal AutoEQ GraphicEQ format. */
    fun exportCurrentPresetText(): String = EqPresetTransfer.exportAsGraphicEq(
        name = activePresetName.value,
        bands = bands.value,
        masterGain = masterGain.value,
        isSpatialAudioEnabled = isSpatialAudioEnabled.value
    )

    /** Exports a saved Room [EqProfile] in universal AutoEQ GraphicEQ format. */
    fun exportProfileText(profile: EqProfile): String = EqPresetTransfer.exportAsGraphicEq(
        name = profile.name,
        bands = listOf(
            profile.band0, profile.band1, profile.band2, profile.band3,
            profile.band4, profile.band5, profile.band6, profile.band7
        ),
        masterGain = 0f,
        isSpatialAudioEnabled = profile.isSpatialAudioEnabled
    )

    /**
     * Parses AutoEQ GraphicEQ, Equalizer APO, or Eqking JSON text, applies it immediately
     * to the live DSP engine, and optionally saves it into the user's preset library.
     */
    fun importPresetText(
        rawText: String,
        fallbackName: String = "Imported Wave",
        saveToLibrary: Boolean = true
    ): Result<ImportedEqPreset> {
        val parsed = EqPresetTransfer.parseImport(rawText, fallbackName)
        parsed.onSuccess { imported ->
            EqRepository.setBypassComparing(false)
            EqRepository.setSpatialAudio(imported.isSpatialAudioEnabled)
            EqRepository.setBands(imported.bands)
            EqRepository.setMasterGain(imported.masterGain)
            EqRepository.setActivePresetName(imported.name)
            if (saveToLibrary) {
                val roomProfile = EqProfile(
                    name = imported.name,
                    isSpatialAudioEnabled = imported.isSpatialAudioEnabled,
                    band0 = imported.bands[0],
                    band1 = imported.bands[1],
                    band2 = imported.bands[2],
                    band3 = imported.bands[3],
                    band4 = imported.bands[4],
                    band5 = imported.bands[5],
                    band6 = imported.bands[6],
                    band7 = imported.bands[7]
                )
                viewModelScope.launch {
                    dao.insertProfile(roomProfile)
                }
            }
        }
        return parsed
    }

    fun scanBluetoothDevices() {
        bluetoothScanner.startScanning()
    }

    override fun onCleared() {
        super.onCleared()
        bluetoothScanner.stopScanning()
    }
}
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EqViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = EqDatabase.getDatabase(application).eqProfileDao()
    private val bluetoothScanner = BluetoothDeviceScanner(application)

    // Pull from the shared EqRepository (The UI will observe this, the Service will react to it)
    val bands: StateFlow<List<Float>> = EqRepository.bands
    val isSpatialAudioEnabled: StateFlow<Boolean> = EqRepository.isSpatialAudioEnabled

    // We assume it's true to allow UI interaction; the engine does the hardware verification under the hood.
    val isSpatialAudioAvailable = true

    // Expose all saved profiles to the UI
    val savedProfiles: StateFlow<List<EqProfile>> = dao.getAllProfiles()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Expose active preset name
    val activePresetName: StateFlow<String?> = EqRepository.activePresetName

    // Expose connected Bluetooth Headphone state to the UI
    val connectedDevice: StateFlow<ConnectedHeadphone> = bluetoothScanner.connectedDevice
        .stateIn(viewModelScope, SharingStarted.Lazily, ConnectedHeadphone("Phone Speaker", "SBC", false))

    // Pre-configured Factory Presets (Values from -1f to 1f)
    val factoryPresets = listOf(
        EqProfile(0, "Bass Boost", false, 0.8f, 0.6f, 0.3f, 0f, 0f, 0f, 0.2f, 0.2f),
        EqProfile(0, "Acoustic", false, 0.2f, 0.3f, 0.4f, 0.2f, 0.1f, 0.2f, 0.3f, 0.3f),
        EqProfile(0, "V-Shape (Pop)", true, 0.6f, 0.4f, 0.1f, -0.2f, -0.2f, 0.1f, 0.4f, 0.6f),
        EqProfile(0, "Vocal Boost", false, -0.2f, -0.1f, 0.1f, 0.4f, 0.6f, 0.5f, 0.2f, 0f),
        EqProfile(0, "Electronic", true, 0.7f, 0.5f, 0.1f, 0f, -0.1f, 0.2f, 0.4f, 0.5f),
        EqProfile(0, "Rock", false, 0.5f, 0.4f, 0.2f, 0f, -0.1f, 0.2f, 0.3f, 0.4f)
    )

    init {
        // Start looking for connected devices immediately
        bluetoothScanner.startScanning()
    }

    fun updateBand(index: Int, rawValue: Float) {
        val clampedValue = rawValue.coerceIn(-1f, 1f)
        EqRepository.updateBand(index, clampedValue)
    }

    fun toggleSpatialAudio(enabled: Boolean) {
        EqRepository.setSpatialAudio(enabled)
    }

    fun resetToFlat() {
        val flatBands = List(8) { 0f }
        EqRepository.setBands(flatBands)
        EqRepository.setActivePreset(null)
    }

    fun loadFactoryPreset(preset: EqProfile) {
        loadProfile(preset)
        EqRepository.setActivePreset(preset.name)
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
        }
    }

    fun loadProfile(profile: EqProfile) {
        toggleSpatialAudio(profile.isSpatialAudioEnabled)
        val loadedBands = listOf(
            profile.band0, profile.band1, profile.band2, profile.band3,
            profile.band4, profile.band5, profile.band6, profile.band7
        )
        EqRepository.setBands(loadedBands)
        EqRepository.setActivePreset(profile.name)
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
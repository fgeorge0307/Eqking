package com.geofelixprimesolution.eqking.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Singleton repository to bridge the Jetpack Compose ViewModel (UI)
 * and the Foreground Service (AudioEngine).
 */
object EqRepository {
    // 8-Band Equalizer Values (-1f to 1f)
    private val _bands = MutableStateFlow(List(8) { 0f })
    val bands: StateFlow<List<Float>> = _bands

    // Spatial Audio Status
    private val _isSpatialAudioEnabled = MutableStateFlow(false)
    val isSpatialAudioEnabled: StateFlow<Boolean> = _isSpatialAudioEnabled

    // Currently active preset name (null when custom/manual adjustments)
    private val _activePresetName = MutableStateFlow<String?>(null)
    val activePresetName: StateFlow<String?> = _activePresetName

    fun updateBand(index: Int, value: Float) {
        _bands.update { current ->
            current.toMutableList().apply { set(index, value) }
        }
        _activePresetName.value = null // Manual change clears active preset
    }

    fun setBands(newBands: List<Float>) {
        _bands.value = newBands
    }

    fun setSpatialAudio(enabled: Boolean) {
        _isSpatialAudioEnabled.value = enabled
    }

    fun setActivePreset(name: String?) {
        _activePresetName.value = name
    }
}
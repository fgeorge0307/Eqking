package com.geofelixprimesolution.eqking.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.geofelixprimesolution.eqking.audio.EqPresetCatalog
import com.geofelixprimesolution.eqking.audio.EqPresetCatalog.toBandList
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.widget.WidgetUpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Snapshot of Eqking's active equalizer, DSP effects, and playback state. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AudioStatusResult(
    /** Whether the global equalizer and DSP engine is currently enabled. */
    val isGlobalEqEnabled: Boolean,
    /** Name of the currently active EQ preset (for example, "Flat", "Bass Boost", or "Custom"). */
    val activePresetName: String,
    /** Whether the bass boost processor is enabled. */
    val isBassBoostEnabled: Boolean,
    /** Current bass boost intensity as a percentage from 0 to 100. */
    val bassBoostPercent: Int,
    /** Whether spatial audio virtualization is enabled. */
    val isSpatialAudioEnabled: Boolean,
    /** Title of the currently playing track, or empty if no media session is active. */
    val currentTrackTitle: String,
    /** Artist of the currently playing track, or empty if no media session is active. */
    val currentTrackArtist: String,
    /** Whether media playback is currently active. */
    val isPlaying: Boolean
)

/** Summary of an available EQ preset. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class EqPresetSummary(
    /** Exact preset name used when calling applyEqPreset. */
    val name: String,
    /** Preset category: "factory", "oem", or "custom". */
    val category: String,
    /** Whether applying this preset enables spatial audio virtualization. */
    val spatialAudioEnabled: Boolean
)

/** Result of toggling playback on the active media session. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PlaybackActionResult(
    /** Title of the active track, or empty when no session is active. */
    val trackTitle: String,
    /** Artist of the active track, or empty when no session is active. */
    val trackArtist: String,
    /** Whether a media playback toggle command was dispatched. */
    val commandDispatched: Boolean
)

/**
 * Android AppFunctions service entry point exposing safe, non-destructive
 * Eqking audio equalization and media playback controls to system shortcuts
 * and on-device assistants (Android 16+).
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "EqkingAppFunctionService",
    appFunctionXmlFileName = "eqking_app_function_service"
)
abstract class BaseEqkingAppFunctionService : AppFunctionService() {

    /**
     * Reads the current equalizer power state, active preset, DSP settings, and active track metadata.
     *
     * @return Current [AudioStatusResult] snapshot.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getAudioStatus(): AudioStatusResult = withContext(Dispatchers.IO) {
        EqRepository.init(applicationContext)
        currentAudioStatus()
    }

    /**
     * Lists all available equalizer presets, including Flat, factory presets, OEM headphone signatures, and saved custom presets.
     *
     * @return List of [EqPresetSummary] items available to apply.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listEqPresets(): List<EqPresetSummary> = withContext(Dispatchers.IO) {
        val factory = (listOf(EqPresetCatalog.flatPreset) + EqPresetCatalog.factoryPresets).map {
            EqPresetSummary(
                name = it.name,
                category = "factory",
                spatialAudioEnabled = it.isSpatialAudioEnabled
            )
        }
        val oem = EqPresetCatalog.oemPresets.map {
            EqPresetSummary(
                name = it.name,
                category = "oem",
                spatialAudioEnabled = it.isSpatialAudioEnabled
            )
        }
        val custom = runCatching {
            EqDatabase.getDatabase(applicationContext)
                .eqProfileDao()
                .getAllProfiles()
                .first()
        }.getOrDefault(emptyList()).map {
            EqPresetSummary(
                name = it.name,
                category = "custom",
                spatialAudioEnabled = it.isSpatialAudioEnabled
            )
        }
        (custom + factory + oem).distinctBy { it.name.lowercase() }
    }

    /**
     * Applies an equalizer preset by name to the live audio engine and updates home screen widgets.
     *
     * @param presetName Name of a saved custom, factory, or OEM preset (case-insensitive).
     * @return Updated [AudioStatusResult] after applying the preset.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun applyEqPreset(presetName: String): AudioStatusResult = withContext(Dispatchers.IO) {
        val query = presetName.trim()
        if (query.isEmpty()) {
            throw AppFunctionInvalidArgumentException("Preset name must not be blank.")
        }
        EqRepository.init(applicationContext)

        val customProfiles = runCatching {
            EqDatabase.getDatabase(applicationContext)
                .eqProfileDao()
                .getAllProfiles()
                .first()
        }.getOrDefault(emptyList())

        val matched = customProfiles.firstOrNull { it.name.equals(query, ignoreCase = true) }
            ?: EqPresetCatalog.findBuiltInByName(query)
            ?: throw AppFunctionElementNotFoundException("No EQ preset found matching '$query'.")

        EqRepository.setBands(matched.toBandList())
        EqRepository.setSpatialAudio(matched.isSpatialAudioEnabled)
        EqRepository.setActivePresetName(matched.name)
        EqRepository.setGlobalEqEnabled(true)
        WidgetUpdateManager.pushEqUpdate(applicationContext)
        currentAudioStatus()
    }

    /**
     * Enables or bypasses the master equalizer and DSP engine.
     *
     * @param enabled True to enable audio processing; false to bypass.
     * @return Updated [AudioStatusResult].
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun setGlobalEqEnabled(enabled: Boolean): AudioStatusResult = withContext(Dispatchers.IO) {
        EqRepository.init(applicationContext)
        EqRepository.setGlobalEqEnabled(enabled)
        WidgetUpdateManager.pushEqUpdate(applicationContext)
        currentAudioStatus()
    }

    /**
     * Configures the bass boost processor state and strength.
     *
     * @param enabled True to enable bass boost; false to disable it.
     * @param strengthPercent Bass boost strength from 0 to 100. When omitted or 0 while enabling, preserves the current non-zero strength or defaults to 50.
     * @return Updated [AudioStatusResult].
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun setBassBoost(
        enabled: Boolean,
        strengthPercent: Int = 0
    ): AudioStatusResult = withContext(Dispatchers.IO) {
        if (strengthPercent !in 0..100) {
            throw AppFunctionInvalidArgumentException("Bass boost strength must be between 0 and 100.")
        }
        EqRepository.init(applicationContext)
        EqRepository.setBassTunerEnabled(enabled)
        if (strengthPercent > 0) {
            EqRepository.setBassBoostStrength(strengthPercent / 100f)
        } else if (enabled && EqRepository.bassBoostStrength.value <= 0f) {
            EqRepository.setBassBoostStrength(0.5f)
        }
        WidgetUpdateManager.pushEqUpdate(applicationContext)
        currentAudioStatus()
    }

    /**
     * Enables or disables spatial audio virtualization.
     *
     * @param enabled True to enable spatial audio; false to disable it.
     * @return Updated [AudioStatusResult].
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun setSpatialAudio(enabled: Boolean): AudioStatusResult = withContext(Dispatchers.IO) {
        EqRepository.init(applicationContext)
        EqRepository.setSpatialAudio(enabled)
        WidgetUpdateManager.pushEqUpdate(applicationContext)
        currentAudioStatus()
    }

    /**
     * Toggles play or pause on the currently active media session.
     *
     * @return [PlaybackActionResult] describing the active track and dispatch status.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun togglePlayback(): PlaybackActionResult = withContext(Dispatchers.IO) {
        val current = MediaPlaybackState.nowPlaying.value
        MediaPlaybackState.togglePlayPause()
        WidgetUpdateManager.pushNowPlayingUpdate(applicationContext)
        PlaybackActionResult(
            trackTitle = current.title,
            trackArtist = current.artist,
            commandDispatched = true
        )
    }

    private fun currentAudioStatus(): AudioStatusResult {
        val media = MediaPlaybackState.nowPlaying.value
        return AudioStatusResult(
            isGlobalEqEnabled = EqRepository.isGlobalEqEnabled.value,
            activePresetName = EqRepository.activePresetName.value,
            isBassBoostEnabled = EqRepository.isBassTunerEnabled.value,
            bassBoostPercent = (EqRepository.bassBoostStrength.value * 100f).roundToInt().coerceIn(0, 100),
            isSpatialAudioEnabled = EqRepository.isSpatialAudioEnabled.value,
            currentTrackTitle = media.title,
            currentTrackArtist = media.artist,
            isPlaying = media.isPlaying
        )
    }
}

@file:Suppress("DEPRECATION")

package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.BassBoost
import android.media.audiofx.PresetReverb
import android.os.Build
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class AudioEngine(private val context: Context) : IAudioEffectsProvider {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // Google Pixel devices use a proprietary Tensor DSP audio HAL that silently bypasses
    // DynamicsProcessing. Detected once at construction to select the correct EQ path.
    private val isPixelDevice = Build.MANUFACTURER.equals("Google", ignoreCase = true)

    // Use a high priority so our effects beat Google's own system DSP chain (which uses 0).
    private val effectPriority = 1000

    // 8-Band Target Frequencies
    private val bandFrequencies = listOf(62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f)
    val bandCount = bandFrequencies.size

    // Maintain a map of active effects per Audio Session ID
    private val activeSessions = ConcurrentHashMap<Int, EffectChain>()

    // Current State Cache (So when a new session opens, we instantly apply these)
    private var currentBands = FloatArray(bandCount)
    // Tracks whether currentBands has ever been pushed so the first apply is never skipped
    private val bandInitialized = BooleanArray(bandCount)
    // Cached legacy-EQ hardware band count per session (avoids a JNI query per drag frame)
    private val hardwareBandCache = ConcurrentHashMap<Int, Int>()
    private var currentGainDb = 0f
    private var currentSpatialEnabled = false
    private var isGlobalEqEnabled = true
    private var currentBassEnabled = false
    private var currentBassStrength: Short = 0
    private var currentReverbEnabled = false
    private var currentReverbPreset: Short = PresetReverb.PRESET_NONE
    private var currentLimiterEnabled = false
    private var currentLimiterThresholdDb = -6f
    private var currentChannelBalance = 0f

    data class EffectChain(
        val sessionId: Int,
        var dynamicsProcessing: DynamicsProcessing? = null,
        var legacyEqualizer: Equalizer? = null,
        var enhancer: LoudnessEnhancer? = null,
        var virtualizer: Virtualizer? = null,
        var bassBoost: BassBoost? = null,
        var reverb: PresetReverb? = null
    ) {
        fun release() {
            try { dynamicsProcessing?.release() } catch (e: Exception) {}
            try { legacyEqualizer?.release() } catch (e: Exception) {}
            try { enhancer?.release() } catch (e: Exception) {}
            try { virtualizer?.release() } catch (e: Exception) {}
            try { bassBoost?.release() } catch (e: Exception) {}
            try { reverb?.release() } catch (e: Exception) {}
        }
    }

    init {
        // Do NOT attach to session 0 (global mix) — this would apply EQ to system UI sounds,
        // ringtones, and alarms. Real sessions are attached via AudioSessionReceiver broadcasts.
        // We start clean and wait for the OS to give us real app session IDs.
    }

    /**
     * Dynamically attaches our EQ and Gain engine to a specific app's audio session.
     */
    override fun attachToSession(sessionId: Int) {
        if (activeSessions.containsKey(sessionId)) return

        val chain = EffectChain(sessionId)

        // 1. Gain Control
        try {
            chain.enhancer = LoudnessEnhancer(sessionId).apply { enabled = isGlobalEqEnabled }
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to bind LoudnessEnhancer to session $sessionId", e)
        }

        // 2. Spatial Audio — Virtualizer
        // PIXEL FIX: forceVirtualizationMode() throws UnsupportedOperationException on Pixel 10
        // (API 29+ deprecation enforced). Separate the creation from the mode call so that a
        // failure in forceVirtualizationMode doesn't abort the entire assignment and leave
        // chain.virtualizer null (which was causing spatial audio to silently do nothing).
        try {
            val virt = Virtualizer(effectPriority, sessionId)
            chain.virtualizer = virt
            try {
                @Suppress("DEPRECATION")
                virt.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_AUTO)
            } catch (e: Exception) {
                // Expected on Pixel 10 / API 29+. Virtualizer still works in default binaural mode.
                Log.w("Eqking", "forceVirtualizationMode unsupported on session $sessionId — using default mode")
            }
            virt.setStrength(1000.toShort())
            virt.enabled = isGlobalEqEnabled && currentSpatialEnabled
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to bind Virtualizer to session $sessionId", e)
        }

        // 3. EQ & Limiter & Balance: DynamicsProcessing (High-Res 8-band, Stereo)
        // PIXEL FIX: Pixel's Tensor DSP HAL silently bypasses DynamicsProcessing — the effect
        // attaches without throwing but no audio is processed. Skip DP on Pixel and go
        // straight to the legacy Equalizer path which the HAL correctly honours.
        var dynamicsSuccess = false
        if (!isPixelDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val eq = DynamicsProcessing.Eq(true, true, bandCount)
                for (i in 0 until bandCount) {
                    eq.setBand(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], currentBands[i]))
                }
                // channelCount = 2, limiterInUse = true
                val configBuilder = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, bandCount, false, 0, false, 0, true
                )
                // Apply EQ to both Left and Right channels
                configBuilder.setPreEqByChannelIndex(0, eq)
                configBuilder.setPreEqByChannelIndex(1, eq)

                // Build initial limiters for Left and Right channels
                val (leftGain, rightGain) = getLeftRightPostGain(currentChannelBalance)
                val leftLimiter = DynamicsProcessing.Limiter(
                    currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, leftGain
                )
                val rightLimiter = DynamicsProcessing.Limiter(
                    currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, rightGain
                )
                configBuilder.setLimiterByChannelIndex(0, leftLimiter)
                configBuilder.setLimiterByChannelIndex(1, rightLimiter)

                chain.dynamicsProcessing = DynamicsProcessing(effectPriority, sessionId, configBuilder.build()).apply {
                    enabled = isGlobalEqEnabled
                }
                dynamicsSuccess = true
                Log.d("Eqking", "DynamicsProcessing attached to session $sessionId")
            } catch (e: Exception) {
                Log.w("Eqking", "DynamicsProcessing blocked on session $sessionId. Falling back to Legacy EQ.")
            }
        }

        // 4. EQ: Legacy Equalizer — used on Pixel (always) and non-Pixel when DP fails
        if (!dynamicsSuccess) {
            try {
                chain.legacyEqualizer = Equalizer(effectPriority, sessionId).apply { enabled = isGlobalEqEnabled }
                Log.d("Eqking", "Legacy Equalizer attached to session $sessionId (isPixel=$isPixelDevice)")
            } catch (e: Exception) {
                Log.e("Eqking", "Legacy Equalizer blocked on session $sessionId.")
            }
        }

        // 5. Bass Boost
        try {
            chain.bassBoost = BassBoost(effectPriority, sessionId).apply {
                enabled = isGlobalEqEnabled && currentBassEnabled
                setStrength(currentBassStrength)
            }
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to bind BassBoost to session $sessionId", e)
        }

        // 6. Reverberation (PresetReverb is an Android auxiliary effect: AudioFlinger only
        // permits creating it on global output mix session 0, returning Error -3 on app sessions.)
        if (sessionId == 0) {
            try {
                chain.reverb = PresetReverb(effectPriority, 0).apply {
                    enabled = isGlobalEqEnabled && currentReverbEnabled
                    preset = currentReverbPreset
                }
            } catch (e: Exception) {
                Log.w("Eqking", "PresetReverb unavailable on session 0: ${e.message}")
            }
        }

        activeSessions[sessionId] = chain
        
        // Push initial state to the newly created chain
        applyCurrentStateToChain(chain)
    }

    /**
     * Safely tears down the DSP when an app stops playing music to prevent memory leaks.
     */
    override fun detachFromSession(sessionId: Int) {
        activeSessions.remove(sessionId)?.release()
        hardwareBandCache.remove(sessionId)
        Log.d("Eqking", "Detached effects from session $sessionId")
    }

    override fun setEqBandLevel(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until bandCount) return
        // PERF: skip redundant native AudioEffect calls (dragging one band re-emits all 8)
        if (bandInitialized[bandIndex] && kotlin.math.abs(currentBands[bandIndex] - gainDb) < 0.005f) return
        bandInitialized[bandIndex] = true
        currentBands[bandIndex] = gainDb

        activeSessions.values.forEach { chain ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                chain.dynamicsProcessing?.let { dsp ->
                    try {
                        dsp.setPreEqBandAllChannelsTo(
                            bandIndex,
                            DynamicsProcessing.EqBand(true, bandFrequencies[bandIndex], gainDb)
                        )
                    } catch (e: Exception) { Log.e("Eqking", "DSP update failed", e) }
                }
            }

            chain.legacyEqualizer?.let { eq ->
                try {
                    val hardwareBands = hardwareBandCache.getOrPut(chain.sessionId) { eq.numberOfBands.toInt() }
                    if (hardwareBands > 0) {
                        val gainMillibels = (gainDb * 100).roundToInt().toShort()
                        val mappedBand = mapEightBandToHardwareBand(bandIndex, hardwareBands)
                        eq.setBandLevel(mappedBand.toShort(), gainMillibels)
                    }
                } catch (e: Exception) { Log.e("Eqking", "Legacy EQ update failed", e) }
            }
        }
    }

    override fun setMasterGain(gainDb: Float) {
        currentGainDb = gainDb
        val targetGainMb = if (gainDb > 0) (gainDb * 100).roundToInt() else 0

        activeSessions.values.forEach { chain ->
            try {
                chain.enhancer?.setTargetGain(targetGainMb)
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to set LoudnessEnhancer gain", e)
            }
        }
    }

    override fun isSpatializerAvailable(): Boolean {
        return true
    }

    override fun isSpatializerEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && audioManager.spatializer.isEnabled) {
            return true
        }
        return currentSpatialEnabled
    }

    override fun setSpatialAudio(enabled: Boolean) {
        currentSpatialEnabled = enabled

        // Force the Virtualizer algorithm on the exact audio streams
        activeSessions.values.forEach { chain ->
            try {
                chain.virtualizer?.enabled = isGlobalEqEnabled && enabled
                if (enabled) {
                    @Suppress("DEPRECATION")
                    chain.virtualizer?.setStrength(1000.toShort()) // Max 3D Widening (Sony 360 / Spatial)
                }
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to apply Virtualizer.", e)
            }
        }
    }

    override fun setBassBoost(enabled: Boolean, strength: Short) {
        currentBassEnabled = enabled
        currentBassStrength = strength
        activeSessions.values.forEach { chain ->
            try {
                chain.bassBoost?.enabled = isGlobalEqEnabled && enabled
                if (enabled) {
                    chain.bassBoost?.setStrength(strength)
                }
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to apply BassBoost", e)
            }
        }
    }

    override fun setReverberation(enabled: Boolean, preset: Short) {
        currentReverbEnabled = enabled
        currentReverbPreset = preset
        activeSessions.values.forEach { chain ->
            try {
                chain.reverb?.enabled = isGlobalEqEnabled && enabled
                if (enabled) {
                    chain.reverb?.preset = preset
                }
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to apply PresetReverb", e)
            }
        }
    }

    override fun setLimiter(enabled: Boolean, thresholdDb: Float) {
        currentLimiterEnabled = enabled
        currentLimiterThresholdDb = thresholdDb
        updateDynamicsLimiters()
    }

    override fun setChannelBalance(balance: Float) {
        currentChannelBalance = balance
        updateDynamicsLimiters()
    }

    private fun getLeftRightPostGain(balance: Float): Pair<Float, Float> {
        // balance is -1.0 (Left) to 1.0 (Right)
        // We attenuate the opposite channel
        // Max attenuation is -60dB to practically mute
        val leftGainDb = if (balance > 0f) balance * -60f else 0f
        val rightGainDb = if (balance < 0f) -balance * -60f else 0f
        return Pair(leftGainDb, rightGainDb)
    }

    private fun updateDynamicsLimiters() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val (leftGain, rightGain) = getLeftRightPostGain(currentChannelBalance)
        activeSessions.values.forEach { chain ->
            chain.dynamicsProcessing?.let { dsp ->
                try {
                    val leftLimiter = DynamicsProcessing.Limiter(
                        currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, leftGain
                    )
                    val rightLimiter = DynamicsProcessing.Limiter(
                        currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, rightGain
                    )
                    dsp.setLimiterAllChannelsTo(leftLimiter) // Fallback if stereo fails
                    dsp.setLimiterByChannelIndex(0, leftLimiter)
                    dsp.setLimiterByChannelIndex(1, rightLimiter)
                } catch (e: Exception) {
                    Log.e("Eqking", "Failed to apply Limiter/Balance", e)
                }
            }
        }
    }

    private fun applyCurrentStateToChain(chain: EffectChain) {
        // Apply bands directly to THIS chain only — not all sessions
        for (i in 0 until bandCount) {
            val gainDb = currentBands[i]
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                chain.dynamicsProcessing?.let { dsp ->
                    try {
                        dsp.setPreEqBandAllChannelsTo(
                            i,
                            DynamicsProcessing.EqBand(true, bandFrequencies[i], gainDb)
                        )
                    } catch (e: Exception) { Log.e("Eqking", "DSP init-apply failed", e) }
                }
            }
            chain.legacyEqualizer?.let { eq ->
                try {
                    val hardwareBands = eq.numberOfBands.toInt()
                    if (hardwareBands > 0) {
                        val gainMillibels = (gainDb * 100).roundToInt().toShort()
                        val mappedBand = mapEightBandToHardwareBand(i, hardwareBands)
                        eq.setBandLevel(mappedBand.toShort(), gainMillibels)
                    }
                } catch (e: Exception) { Log.e("Eqking", "Legacy EQ init-apply failed", e) }
            }
        }
        
        // Apply Limiter and Balance to THIS chain
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chain.dynamicsProcessing?.let { dsp ->
                try {
                    val (leftGain, rightGain) = getLeftRightPostGain(currentChannelBalance)
                    val leftLimiter = DynamicsProcessing.Limiter(
                        currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, leftGain
                    )
                    val rightLimiter = DynamicsProcessing.Limiter(
                        currentLimiterEnabled, currentLimiterEnabled, 0, 1f, 60f, 10f, currentLimiterThresholdDb, rightGain
                    )
                    dsp.setLimiterByChannelIndex(0, leftLimiter)
                    dsp.setLimiterByChannelIndex(1, rightLimiter)
                } catch (e: Exception) { Log.e("Eqking", "DSP limiter init failed", e) }
            }
        }

        val targetGainMb = if (currentGainDb > 0) (currentGainDb * 100).roundToInt() else 0
        try { chain.enhancer?.setTargetGain(targetGainMb) } catch (e: Exception) {}
        
        try { 
            chain.virtualizer?.enabled = isGlobalEqEnabled && currentSpatialEnabled
            if (currentSpatialEnabled) {
                @Suppress("DEPRECATION")
                chain.virtualizer?.setStrength(1000.toShort())
            }
        } catch (e: Exception) {}
        
        try {
            chain.bassBoost?.enabled = isGlobalEqEnabled && currentBassEnabled
            chain.bassBoost?.setStrength(currentBassStrength)
        } catch (e: Exception) {}
        
        try {
            chain.reverb?.enabled = isGlobalEqEnabled && currentReverbEnabled
            chain.reverb?.preset = currentReverbPreset
        } catch (e: Exception) {}
    }

    private fun mapEightBandToHardwareBand(uiBandIndex: Int, hardwareBands: Int): Int {
        if (hardwareBands == 5) {
            return when (uiBandIndex) {
                0, 1 -> 0 
                2 -> 1    
                3, 4 -> 2 
                5, 6 -> 3 
                7 -> 4    
                else -> 2
            }
        }
        val ratio = hardwareBands.toFloat() / 8f
        return (uiBandIndex * ratio).toInt().coerceIn(0, hardwareBands - 1)
    }

    override fun setGlobalEqEnabled(enabled: Boolean) {
        isGlobalEqEnabled = enabled
        activeSessions.values.forEach { chain ->
            try { chain.dynamicsProcessing?.enabled = enabled } catch (e: Exception) {}
            try { chain.legacyEqualizer?.enabled = enabled } catch (e: Exception) {}
            try { chain.enhancer?.enabled = enabled } catch (e: Exception) {}
            try { chain.virtualizer?.enabled = if (enabled) currentSpatialEnabled else false } catch (e: Exception) {}
            try { chain.bassBoost?.enabled = if (enabled) currentBassEnabled else false } catch (e: Exception) {}
            try { chain.reverb?.enabled = if (enabled) currentReverbEnabled else false } catch (e: Exception) {}
        }
    }

    override fun release() {
        activeSessions.values.forEach { it.release() }
        activeSessions.clear()
        hardwareBandCache.clear()
    }
}
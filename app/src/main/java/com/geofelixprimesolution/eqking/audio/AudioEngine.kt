package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.util.Log

class AudioEngine(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var dynamicsProcessing: DynamicsProcessing? = null
    
    // We use Virtualizer as a fallback for Spatial Audio 
    // to force a 3D effect on devices (like speakers) where true Spatializer might be hardware-locked.
    private var virtualizer: Virtualizer? = null

    // 8-Band Target Frequencies
    private val bandFrequencies = listOf(62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f)
    val bandCount = bandFrequencies.size

    init {
        setupGlobalDynamicsProcessing()
        setupVirtualizer()
    }

    private fun setupGlobalDynamicsProcessing() {
        try {
            val eq = DynamicsProcessing.Eq(true, true, bandCount)
            for (i in 0 until bandCount) {
                eq.setBand(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], 0f))
            }

            val configBuilder = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                1, // channels
                true, // preEqInUse
                bandCount,
                false, // mbcInUse
                0, // mbcBandCount
                false, // postEqInUse
                0, // postEqBandCount
                false // limiterInUse
            )

            configBuilder.setPreEqByChannelIndex(0, eq)

            // SESSION 0: Binds to global audio output mix
            dynamicsProcessing = DynamicsProcessing(0, 0, configBuilder.build())
            dynamicsProcessing?.enabled = true
            
            Log.d("Eqking", "Successfully bound DynamicsProcessing to Session 0 (Global Mix)")
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to bind to Session 0. Some devices block global EQ.", e)
            e.printStackTrace()
        }
    }
    
    private fun setupVirtualizer() {
        try {
            // Bind a global virtualizer to Session 0 as a forced Spatial effect
            virtualizer = Virtualizer(0, 0)
            // Start it disabled; we only enable when user toggles
            virtualizer?.enabled = false 
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to bind Virtualizer to Session 0.", e)
        }
    }

    fun setEqBandLevel(bandIndex: Int, gainDb: Float) {
        if (bandIndex in 0 until bandCount) {
            try {
                dynamicsProcessing?.setPreEqBandAllChannelsTo(
                    bandIndex,
                    DynamicsProcessing.EqBand(true, bandFrequencies[bandIndex], gainDb)
                )
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to set EQ band level", e)
            }
        }
    }

    // Modern Spatializer Check (Often restricted to supported Headphones on Pixels)
    fun isSpatializerAvailable(): Boolean {
        // We return true because even if true hardware spatialization isn't available,
        // we fallback to forcing the Global Virtualizer 3D effect.
        return true
    }

    fun isSpatializerEnabled(): Boolean {
        return virtualizer?.enabled == true || audioManager.spatializer.isEnabled
    }
    
    fun setSpatialAudio(enabled: Boolean) {
        // Attempt to force the Global 3D Virtualizer effect to simulate Spatial Audio
        // This will actively change the sound profile on the Pixel's internal speakers.
        try {
            virtualizer?.enabled = enabled
            if (enabled) {
                // 1000 is maximum strength (100%)
                virtualizer?.setStrength(1000.toShort())
            }
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to apply Virtualizer strength.", e)
        }
    }

    fun release() {
        try {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
            
            virtualizer?.enabled = false
            virtualizer?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
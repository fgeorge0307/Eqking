package com.geofelixprimesolution.eqking.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Global broadcast receiver declared in AndroidManifest.xml.
 * Modern Android devices (like Google Pixels) broadcast these intents whenever a media player
 * (Spotify, YouTube) starts or stops an audio session.
 * 
 * We catch the broadcast and forward the new Audio Session ID to our running Foreground Service.
 */
class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)

        // Validate intent action to prevent malicious broadcasts
        val validActions = listOf(
            "android.media.action.OPEN_AUDIO_EFFECT_CONTROL",
            "android.media.action.CLOSE_AUDIO_EFFECT_CONTROL"
        )

        if (action in validActions && sessionId >= 0) {
            // Forward this data to our running EqService so it can instantiate
            // the DynamicsProcessing and LoudnessEnhancer on the correct ID.
            val serviceIntent = Intent(context, EqService::class.java).apply {
                putExtra("ACTION", action)
                putExtra("SESSION_ID", sessionId)
            }
            try {
                ContextCompat.startForegroundService(context, serviceIntent)
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to forward Audio Session to EqService", e)
            }
        }
    }
}
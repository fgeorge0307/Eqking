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
        val action = intent.action ?: return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)

        // Validate against official Android AudioEffect broadcast constants
        val validActions = setOf(
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION,
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        )

        if (action in validActions && sessionId > 0) {
            // Forward this data to our running EqService so it can instantiate
            // the EQ and DSP effects on the exact app Audio Session ID.
            val serviceIntent = Intent(context, EqService::class.java).apply {
                putExtra(EXTRA_ACTION, action)
                putExtra(EXTRA_SESSION_ID, sessionId)
                if (!packageName.isNullOrBlank()) {
                    putExtra(EXTRA_PACKAGE_NAME, packageName)
                }
            }
            try {
                ContextCompat.startForegroundService(context, serviceIntent)
            } catch (e: Exception) {
                Log.e("Eqking", "Failed to forward Audio Session to EqService", e)
            }
        }
    }

    companion object {
        const val EXTRA_ACTION = "ACTION"
        const val EXTRA_SESSION_ID = "SESSION_ID"
        const val EXTRA_PACKAGE_NAME = "PACKAGE_NAME"
    }
}
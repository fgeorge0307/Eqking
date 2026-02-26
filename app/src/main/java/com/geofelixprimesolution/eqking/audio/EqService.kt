package com.geofelixprimesolution.eqking.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the Eqking AudioEngine alive in the background
 * even when the app is swiped away from the Recent Apps screen.
 */
class EqService : Service() {
    private var audioEngine: AudioEngine? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(
            1,
            createNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )

        // Initialize our AudioEngine binding to Global Session 0
        audioEngine = AudioEngine(this)

        // Observe the Repository and instantly apply DSP changes when UI updates them
        serviceScope.launch {
            EqRepository.bands.collectLatest { bands ->
                bands.forEachIndexed { index, value ->
                    // Convert -1f..1f to -15dB..+15dB
                    audioEngine?.setEqBandLevel(index, value * 15f)
                }
            }
        }

        serviceScope.launch {
            EqRepository.isSpatialAudioEnabled.collectLatest { enabled ->
                audioEngine?.setSpatialAudio(enabled)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Keeps the service alive
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        audioEngine?.release()
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            "EQ_CHANNEL",
            "Equalizer Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the audio engine alive in the background"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, "EQ_CHANNEL")
            .setContentTitle("Eqking")
            .setContentText("High-Res Audio Engine is active")
            .setSmallIcon(android.R.drawable.ic_media_play) // Standard fallback icon
            .setOngoing(true)
            .build()
    }
}
package com.geofelixprimesolution.eqking.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.geofelixprimesolution.eqking.data.EqDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the Eqking AudioEngine alive in the background
 * even when the app is swiped away from the Recent Apps screen.
 */
class EqService : Service() {
    private var audioEngine: IAudioEffectsProvider? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Restore persisted EQ settings BEFORE any coroutine reads from the Repository
        EqRepository.init(this)
        createNotificationChannel()
        
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        
        startForeground(1, createNotification(), foregroundType)

        // Initialize our AudioEngine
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

        serviceScope.launch {
            EqRepository.isGlobalEqEnabled.collectLatest { enabled ->
                audioEngine?.setGlobalEqEnabled(enabled)
            }
        }

        serviceScope.launch {
            combine(EqRepository.isBassTunerEnabled, EqRepository.bassBoostStrength) { enabled, strength ->
                Pair(enabled, strength)
            }.collectLatest { (enabled, strength) ->
                audioEngine?.setBassBoost(enabled, (strength * 1000).toInt().toShort())
            }
        }

        serviceScope.launch {
            combine(EqRepository.isReverbEnabled, EqRepository.reverbPreset) { enabled, preset ->
                Pair(enabled, preset)
            }.collectLatest { (enabled, preset) ->
                audioEngine?.setReverberation(enabled, preset)
            }
        }

        serviceScope.launch {
            combine(EqRepository.isLimiterEnabled, EqRepository.limiterThreshold) { enabled, threshold ->
                Pair(enabled, threshold)
            }.collectLatest { (enabled, threshold) ->
                audioEngine?.setLimiter(enabled, threshold)
            }
        }

        serviceScope.launch {
            EqRepository.channelBalance.collectLatest { balance ->
                audioEngine?.setChannelBalance(balance)
            }
        }

        serviceScope.launch {
            EqRepository.masterGain.collectLatest { gain ->
                // Convert -1f..1f to -15dB..+15dB
                audioEngine?.setMasterGain(gain * 15f)
            }
        }

        // Auto-apply the user's pinned startup preset (if any) after a brief delay
        // to let the audio engine settle and the DB query complete.
        val startupPresetName = EqRepository.getStartupPresetName()
        if (startupPresetName != null) {
            serviceScope.launch {
                try {
                    val dao = EqDatabase.getDatabase(this@EqService).eqProfileDao()
                    val profile = dao.getProfileByName(startupPresetName)
                    if (profile != null) {
                        val bands = listOf(
                            profile.band0, profile.band1, profile.band2, profile.band3,
                            profile.band4, profile.band5, profile.band6, profile.band7
                        )
                        EqRepository.setBands(bands)
                        EqRepository.setSpatialAudio(profile.isSpatialAudioEnabled)
                        EqRepository.setActivePresetName(profile.name)
                        Log.d("Eqking", "Auto-loaded startup preset: ${profile.name}")
                    }
                } catch (e: Exception) {
                    Log.w("Eqking", "Failed to auto-load startup preset: ${e.message}")
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Handle incoming Session IDs forwarded from our AudioSessionReceiver
        intent?.let {
            val action = it.getStringExtra("ACTION")
            val sessionId = it.getIntExtra("SESSION_ID", -1)

            if (sessionId != -1) {
                when (action) {
                    "android.media.action.OPEN_AUDIO_EFFECT_CONTROL" -> {
                        Log.d("Eqking", "EqService Received New Session: $sessionId")
                        audioEngine?.attachToSession(sessionId)
                    }
                    "android.media.action.CLOSE_AUDIO_EFFECT_CONTROL" -> {
                        Log.d("Eqking", "EqService Closing Session: $sessionId")
                        audioEngine?.detachFromSession(sessionId)
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        audioEngine?.release()
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, "EQ_CHANNEL")
            .setContentTitle("Eqking")
            .setContentText("High-Res Audio Engine is active")
            .setSmallIcon(android.R.drawable.ic_media_play) 
            .setOngoing(true)
            .build()
    }
}
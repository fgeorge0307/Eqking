package com.geofelixprimesolution.eqking.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import androidx.core.app.NotificationCompat
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.widget.WidgetUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the Eqking AudioEngine alive in the background
 * even when the app is swiped away from the Recent Apps screen.
 */
@OptIn(FlowPreview::class)
class EqService : Service() {
    private var audioEngine: IAudioEffectsProvider? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Exact set of active real app audio session IDs received via
    // AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION (deduplicated).
    private val activeAppSessions = ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var isGlobalFallbackActive = false

    // Registered at runtime (in addition to manifest) for Android 14+ broadcast reliability.
    private var runtimeAudioReceiver: AudioSessionReceiver? = null

    override fun onCreate() {
        super.onCreate()
        // Restore persisted EQ settings BEFORE any coroutine reads from the Repository
        EqRepository.init(this)
        createNotificationChannel()
        
        val initialNotification = createNotification(
            EqRepository.isGlobalEqEnabled.value,
            EqRepository.activePresetName.value
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(1, initialNotification)
            }
        } catch (e: Exception) {
            Log.e("Eqking", "Failed to start foreground notification", e)
        }

        // Start pushing reactive updates to all Home Screen Widgets
        WidgetUpdateManager.start(this)

        // Initialize our AudioEngine
        audioEngine = AudioEngine(this)

        // Register AudioSessionReceiver at runtime for Android 14+ (where manifest-only
        // broadcast receivers have reduced delivery reliability for audio effect intents).
        runtimeAudioReceiver = AudioSessionReceiver()
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(runtimeAudioReceiver, filter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(runtimeAudioReceiver, filter)
        }

        // Pixel / Android 14+ fallback: OPEN_AUDIO_EFFECT_CONTROL_SESSION broadcasts may not arrive
        // if the streaming app started before this service. After 5 seconds, if no real audio
        // session has been registered, attach to the global session (0) so the EQ applies to
        // all active audio output. This is automatically rolled back if a real session arrives.
        serviceScope.launch {
            delay(5_000L)
            if (activeAppSessions.isEmpty()) {
                Log.d("Eqking", "No app audio sessions in 5s — attaching to global session 0 (Pixel/Android 14+ fallback)")
                audioEngine?.attachToSession(0)
                isGlobalFallbackActive = true
            }
        }

        // Observe the Repository and instantly apply DSP changes when UI updates them.
        // When Graphic EQ is toggled off, flatten bands in DSP while keeping user curve in Repo.
        serviceScope.launch {
            combine(EqRepository.bands, EqRepository.isGraphicEqEnabled) { bands, graphicEnabled ->
                Pair(bands, graphicEnabled)
            }.distinctUntilChanged().collectLatest { (bands, graphicEnabled) ->
                // AudioEngine skips bands whose gain is unchanged, so dragging one band
                // only issues a single native DSP call instead of 8.
                bands.forEachIndexed { index, value ->
                    val effectiveGain = if (graphicEnabled) value * 15f else 0f
                    audioEngine?.setEqBandLevel(index, effectiveGain)
                }
            }
        }

        serviceScope.launch {
            EqRepository.isSpatialAudioEnabled.collectLatest { enabled ->
                audioEngine?.setSpatialAudio(enabled)
            }
        }

        serviceScope.launch {
            combine(
                EqRepository.isGlobalEqEnabled,
                EqRepository.isBypassComparing
            ) { globalEnabled, isBypassComparing ->
                globalEnabled && !isBypassComparing
            }.distinctUntilChanged().collectLatest { effectiveEnabled ->
                audioEngine?.setGlobalEqEnabled(effectiveEnabled)
            }
        }

        // Keep foreground notification subtitle in sync with power state and active preset
        serviceScope.launch {
            combine(EqRepository.isGlobalEqEnabled, EqRepository.activePresetName) { enabled, preset ->
                Pair(enabled, preset)
            }
                .distinctUntilChanged()
                .drop(1) // startForeground already posted the initial notification
                .debounce(500L) // never hit NotificationManager IPC mid-gesture
                .collectLatest { (enabled, preset) ->
                val manager = getSystemService(NotificationManager::class.java)
                manager?.notify(1, createNotification(enabled, preset))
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
        // Handle incoming Session IDs forwarded from our AudioSessionReceiver or LocalMediaController
        intent?.let {
            val action = it.getStringExtra(AudioSessionReceiver.EXTRA_ACTION)
            val sessionId = it.getIntExtra(AudioSessionReceiver.EXTRA_SESSION_ID, -1)
            val pkg = it.getStringExtra(AudioSessionReceiver.EXTRA_PACKAGE_NAME)

            if (sessionId > 0) {
                when (action) {
                    AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                        val added = activeAppSessions.add(sessionId)
                        Log.d(
                            "Eqking",
                            "EqService Received Session $sessionId (pkg=${pkg ?: "internal"}, new=$added, active=${activeAppSessions.size})"
                        )
                        // A real session arrived — retire the global session 0 fallback to
                        // avoid double-processing audio.
                        if (isGlobalFallbackActive) {
                            audioEngine?.detachFromSession(0)
                            isGlobalFallbackActive = false
                            Log.d("Eqking", "Retired global session 0 fallback for real session $sessionId")
                        }
                        audioEngine?.attachToSession(sessionId)
                    }
                    AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                        activeAppSessions.remove(sessionId)
                        Log.d(
                            "Eqking",
                            "EqService Closing Session $sessionId (pkg=${pkg ?: "internal"}, remaining=${activeAppSessions.size})"
                        )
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
        WidgetUpdateManager.stop()
        try { runtimeAudioReceiver?.let { unregisterReceiver(it) } } catch (e: Exception) {}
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

    private fun createNotification(isEnabled: Boolean = true, presetName: String = "Flat"): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val statusText = if (isEnabled) {
            "High-Res Audio Engine Active · $presetName"
        } else {
            "Audio Engine Bypassed · Tap to open"
        }
        return NotificationCompat.Builder(this, "EQ_CHANNEL")
            .setContentTitle("Eqking")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
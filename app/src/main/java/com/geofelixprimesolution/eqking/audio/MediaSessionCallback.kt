package com.geofelixprimesolution.eqking.audio

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * NotificationListenerService that provides access to active MediaSessions.
 * This is the industry-standard approach used by system EQ apps, media controllers,
 * and Now Playing widgets to detect and control playback from any app
 * (Spotify, YouTube Music, Deezer, Apple Music, etc.).
 *
 * The user must grant Notification Listener access in Settings for this to work.
 */
class MediaSessionCallback : NotificationListenerService() {

    companion object {
        private const val TAG = "Eqking:MediaSession"

        @Volatile
        var instance: MediaSessionCallback? = null
            private set

        fun refreshActiveSessions() {
            instance?.startListening()
        }
    }

    private var sessionManager: MediaSessionManager? = null

    private fun selectBestExternalSession(controllers: List<MediaController>?): MediaController? {
        val external = controllers
            ?.filter { it.packageName != packageName }
            .orEmpty()

        // 1. Prefer an external session that is actively playing or buffering
        val activelyPlaying = external.firstOrNull { ctrl ->
            val state = ctrl.playbackState?.state
            state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        }
        if (activelyPlaying != null) return activelyPlaying

        // 2. Otherwise, only pick a paused session if it actually has a real track title
        return external.firstOrNull { ctrl ->
            val state = ctrl.playbackState?.state
            val meta = ctrl.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            state == PlaybackState.STATE_PAUSED && !title.isNullOrBlank()
        }
    }

    private val sessionListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            val active = selectBestExternalSession(controllers)
            Log.d(TAG, "Active sessions changed. Selected external: ${active?.packageName}")
            MediaPlaybackState.updateFromController(active)
        }

    override fun onCreate() {
        super.onCreate()
        instance = this
        sessionManager = getSystemService(MediaSessionManager::class.java)
        startListening()
        Log.d(TAG, "MediaSessionCallback service created")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        startListening()
        Log.d(TAG, "Notification listener connected")
    }

    private fun startListening() {
        try {
            val componentName = android.content.ComponentName(this, MediaSessionCallback::class.java)
            try {
                sessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
            } catch (_: Exception) {}
            sessionManager?.addOnActiveSessionsChangedListener(sessionListener, componentName)

            val activeSessions = sessionManager?.getActiveSessions(componentName)
            val primary = selectBestExternalSession(activeSessions)
            MediaPlaybackState.updateFromController(primary)
            Log.d(TAG, "Checked external sessions; selected: ${primary?.packageName}")
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification listener permission not yet granted", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Handled by OnActiveSessionsChangedListener
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {}
        instance = null
        Log.d(TAG, "MediaSessionCallback service destroyed")
    }
}

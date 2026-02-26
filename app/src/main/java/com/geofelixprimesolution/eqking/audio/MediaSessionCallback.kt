package com.geofelixprimesolution.eqking.audio

import android.media.session.MediaController
import android.media.session.MediaSessionManager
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
    }

    private var sessionManager: MediaSessionManager? = null

    private val sessionListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            val active = controllers?.firstOrNull()
            Log.d(TAG, "Active sessions changed. Primary: ${active?.packageName}")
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
            sessionManager?.addOnActiveSessionsChangedListener(sessionListener, componentName)

            // Immediately check for any active sessions
            val activeSessions = sessionManager?.getActiveSessions(componentName)
            val primary = activeSessions?.firstOrNull()
            MediaPlaybackState.updateFromController(primary)
            Log.d(TAG, "Found ${activeSessions?.size ?: 0} active sessions")
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification listener permission not yet granted", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // We don't need to act on individual notifications;
        // the session listener handles media state changes.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        sessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        instance = null
        Log.d(TAG, "MediaSessionCallback service destroyed")
    }
}

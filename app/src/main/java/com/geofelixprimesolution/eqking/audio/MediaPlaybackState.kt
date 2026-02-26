package com.geofelixprimesolution.eqking.audio

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Data class representing the current "Now Playing" state from any media app.
 */
data class NowPlayingInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArt: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val sourceApp: String = "",
    val lastUpdateTimeMs: Long = System.currentTimeMillis(),
    val hasActiveSession: Boolean = false,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val canSeek: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = PlaybackState.STATE_NONE
)

/**
 * Singleton that bridges the MediaSessionCallback (NotificationListenerService)
 * and the UI layer. Exposes a reactive StateFlow of the current playback state.
 *
 * This is the industry-standard pattern for media controller apps.
 */
object MediaPlaybackState {
    private const val TAG = "Eqking:PlaybackState"

    private val _nowPlaying = MutableStateFlow(NowPlayingInfo())
    val nowPlaying: StateFlow<NowPlayingInfo> = _nowPlaying

    private var activeController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            Log.d(TAG, "Playback state changed: ${state?.state}")
            updatePlaybackState(state)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            Log.d(TAG, "Metadata changed: ${metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)}")
            updateMetadata(metadata)
        }

        override fun onSessionDestroyed() {
            Log.d(TAG, "Session destroyed")
            clearState()
        }
    }

    fun updateFromController(controller: MediaController?) {
        // Unregister from previous controller
        try {
            activeController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) { }

        activeController = controller

        if (controller == null) {
            clearState()
            return
        }

        // Register for future updates
        controller.registerCallback(controllerCallback)

        // Read current state immediately
        val metadata = controller.metadata
        val playback = controller.playbackState

        val sourceApp = mapPackageToFriendlyName(controller.packageName)
        val actions = playback?.actions ?: 0L

        _nowPlaying.update { current ->
            current.copy(
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: current.title,
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: current.artist,
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: current.album,
                albumArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: current.albumArt,
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    .takeIf { it != null && it > 0 } ?: current.durationMs,
                positionMs = playback?.position ?: current.positionMs,
                isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
                playbackSpeed = playback?.playbackSpeed ?: 1f,
                sourceApp = sourceApp,
                lastUpdateTimeMs = playback?.lastPositionUpdateTime ?: System.currentTimeMillis(),
                hasActiveSession = true,
                canSkipNext = (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L,
                canSkipPrevious = (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L,
                canSeek = (actions and PlaybackState.ACTION_SEEK_TO) != 0L
            )
        }
    }

    private fun updatePlaybackState(state: PlaybackState?) {
        val actions = state?.actions ?: 0L
        _nowPlaying.update { current ->
            current.copy(
                positionMs = state?.position ?: current.positionMs,
                isPlaying = state?.state == PlaybackState.STATE_PLAYING,
                playbackSpeed = state?.playbackSpeed ?: 1f,
                lastUpdateTimeMs = state?.lastPositionUpdateTime ?: System.currentTimeMillis(),
                canSkipNext = (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L,
                canSkipPrevious = (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L,
                canSeek = (actions and PlaybackState.ACTION_SEEK_TO) != 0L
            )
        }
    }

    private fun updateMetadata(metadata: MediaMetadata?) {
        _nowPlaying.update { current ->
            current.copy(
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: current.title,
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: current.artist,
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: current.album,
                albumArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: current.albumArt,
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    .takeIf { it != null && it > 0 } ?: current.durationMs
            )
        }
    }

    private fun clearState() {
        _nowPlaying.value = NowPlayingInfo()
        activeController = null
    }

    // --- Playback controls forwarded to the active media app ---

    fun play() {
        activeController?.transportControls?.play()
    }

    fun pause() {
        activeController?.transportControls?.pause()
    }

    fun togglePlayPause() {
        if (_nowPlaying.value.isPlaying) pause() else play()
    }

    fun skipNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        activeController?.transportControls?.seekTo(positionMs)
        _nowPlaying.update { it.copy(positionMs = positionMs, lastUpdateTimeMs = System.currentTimeMillis()) }
    }

    fun toggleShuffle() {
        // Toggle via transport controls — not all apps support this
        activeController?.transportControls?.let { controls ->
            // Shuffle isn't directly toggleable; we cycle through
            // This is best-effort since not all apps expose shuffle state
        }
    }

    /**
     * Maps known streaming service package names to user-friendly labels.
     */
    private fun mapPackageToFriendlyName(packageName: String): String {
        return when (packageName) {
            "com.spotify.music" -> "Spotify"
            "com.google.android.apps.youtube.music" -> "YouTube Music"
            "deezer.android.app" -> "Deezer"
            "com.apple.android.music" -> "Apple Music"
            "com.amazon.mp3" -> "Amazon Music"
            "com.tidal.android" -> "Tidal"
            "com.pandora.android" -> "Pandora"
            "com.soundcloud.android" -> "SoundCloud"
            "com.aspiro.tidal" -> "Tidal"
            "com.google.android.music" -> "Google Play Music"
            "com.sec.android.app.music" -> "Samsung Music"
            "com.huawei.music" -> "Huawei Music"
            "com.miui.player" -> "Mi Music"
            "app.revanced.android.apps.youtube.music" -> "YouTube Music"
            else -> packageName.split(".").lastOrNull()?.replaceFirstChar { it.uppercase() } ?: "Unknown"
        }
    }
}

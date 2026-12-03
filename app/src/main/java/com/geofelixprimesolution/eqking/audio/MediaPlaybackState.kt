package com.geofelixprimesolution.eqking.audio

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.util.Log
import androidx.core.graphics.scale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

@androidx.compose.runtime.Immutable
data class PlaylistItem(
    val title: String,
    val artist: String = ""
)

/**
 * Data class representing the current "Now Playing" state from any media app.
 */
@androidx.compose.runtime.Immutable
data class NowPlayingInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArt: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLiveStream: Boolean = false,
    val playbackSpeed: Float = 1f,
    val sourceApp: String = "",
    val lastUpdateTimeMs: Long = System.currentTimeMillis(),
    val hasActiveSession: Boolean = false,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val canSeek: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = PlaybackState.STATE_NONE,
    val playlist: List<PlaylistItem> = emptyList(),
    val currentPlaylistIndex: Int = -1
)

/**
 * Delegate implemented by in-app streaming engines (TIDAL native Media3 player,
 * Spotify Connect remote player) so Eqking's mini-player, full-screen Now Playing sheet,
 * and widgets can control them seamlessly.
 */
interface StreamingTransportDelegate {
    val sourceName: String
    fun play()
    fun pause()
    fun skipNext()
    fun skipPrevious()
    fun seekTo(positionMs: Long)
    fun onDeactivated() {}
}

/**
 * Singleton that bridges the MediaSessionCallback (NotificationListenerService)
 * and the UI layer. Exposes a reactive StateFlow of the current playback state.
 */
object MediaPlaybackState {
    private const val TAG = "Eqking:PlaybackState"

    private val _nowPlaying = MutableStateFlow(NowPlayingInfo())
    val nowPlaying: StateFlow<NowPlayingInfo> = _nowPlaying

    private var activeController: MediaController? = null
    private var activeStreamingDelegate: StreamingTransportDelegate? = null
    var isLocalActivity = false

    // ── External artwork cache ──
    // Streaming apps often ship 1024–1400px art in MediaMetadata and re-send it on every
    // metadata/playback change. We downsample once per track (max 384px) and reuse the same
    // Bitmap instance, so Compose/Palette/GPU uploads never re-run for the same song.
    private const val MAX_ART_PX = 384
    private var artCacheKey: String? = null
    private var artCacheBitmap: Bitmap? = null

    private fun resolveExternalArt(
        metadata: MediaMetadata?,
        title: String,
        artist: String,
        fallback: Bitmap?
    ): Bitmap? {
        val key = "$title\u0000$artist"
        if (key == artCacheKey && artCacheBitmap != null) return artCacheBitmap
        val raw = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: return fallback
        val scaled = downscale(raw)
        artCacheKey = key
        artCacheBitmap = scaled
        return scaled
    }

    private fun downscale(src: Bitmap): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= MAX_ART_PX) return src
        return try {
            val scale = MAX_ART_PX.toFloat() / maxSide
            src.scale(
                (src.width * scale).toInt().coerceAtLeast(1),
                (src.height * scale).toInt().coerceAtLeast(1)
            )
        } catch (_: Exception) {
            src
        }
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            Log.d(TAG, "Playback state changed: ${state?.state}")
            if (isLocalActivity && state?.state != PlaybackState.STATE_PLAYING) {
                return
            }
            if (state?.state == PlaybackState.STATE_PLAYING) {
                isLocalActivity = false
            }
            updatePlaybackState(state)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            if (isLocalActivity) return
            Log.d(TAG, "Metadata changed: ${metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)}")
            updateMetadata(metadata)
        }

        override fun onSessionDestroyed() {
            Log.d(TAG, "Session destroyed")
            if (!isLocalActivity) {
                clearState()
            }
        }
    }

    fun updateFromController(controller: MediaController?) {
        // Ignore Eqking's own MediaSession; LocalMediaController updates state directly with richer data
        if (controller?.packageName == "com.geofelixprimesolution.eqking") {
            return
        }

        val externalState = controller?.playbackState?.state
        val externalIsPlaying =
            externalState == PlaybackState.STATE_PLAYING || externalState == PlaybackState.STATE_BUFFERING

        // Never let a non-playing external session overwrite Eqking's built-in local/stream session
        if (isLocalActivity && !externalIsPlaying) {
            return
        }

        if (controller == null) {
            try {
                activeController?.unregisterCallback(controllerCallback)
            } catch (_: Exception) {}
            activeController = null
            if (!isLocalActivity) {
                clearState()
            }
            return
        }

        val metadata = controller.metadata
        val playback = controller.playbackState
        val resolvedTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

        // Ignore dormant external sessions that have no track title and aren't playing
        if (!externalIsPlaying && resolvedTitle.isNullOrBlank()) {
            return
        }

        try {
            activeController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {}

        activeController = controller
        controller.registerCallback(controllerCallback)

        val sourceApp = mapPackageToFriendlyName(controller.packageName)
        isLocalActivity = false

        val actions = playback?.actions ?: 0L
        val resolvedArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

        _nowPlaying.update { current ->
            val newTitle = resolvedTitle ?: current.title
            current.copy(
                title = newTitle,
                artist = resolvedArtist,
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "",
                albumArt = resolveExternalArt(metadata, newTitle, resolvedArtist, null),
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    .takeIf { it != null && it > 0 } ?: 0L,
                positionMs = playback?.position ?: 0L,
                isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
                isBuffering = playback?.state == PlaybackState.STATE_BUFFERING,
                isLiveStream = false,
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
                isBuffering = state?.state == PlaybackState.STATE_BUFFERING,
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
            val newTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: current.title
            val newArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: current.artist
            current.copy(
                title = newTitle,
                artist = newArtist,
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: current.album,
                albumArt = resolveExternalArt(metadata, newTitle, newArtist, current.albumArt),
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    .takeIf { it != null && it > 0 } ?: current.durationMs
            )
        }
    }

    private fun clearState() {
        try { activeController?.unregisterCallback(controllerCallback) } catch (_: Exception) {}
        _nowPlaying.value = NowPlayingInfo()
        activeController = null
    }

    fun activateStreamingDelegate(delegate: StreamingTransportDelegate) {
        if (activeStreamingDelegate !== delegate) {
            try { activeStreamingDelegate?.onDeactivated() } catch (_: Exception) {}
        }
        activeStreamingDelegate = delegate
        isLocalActivity = true
        // Pause built-in local/radio player so audio sources never overlap
        try { LocalMediaController.pauseIfPlaying() } catch (_: Exception) {}
        if (activeController != null &&
            activeController?.playbackState?.state == PlaybackState.STATE_PLAYING &&
            mapPackageToFriendlyName(activeController?.packageName ?: "") != delegate.sourceName
        ) {
            try { activeController?.transportControls?.pause() } catch (_: Exception) {}
        }
    }

    fun clearStreamingDelegate(delegate: StreamingTransportDelegate? = null) {
        if (delegate == null || activeStreamingDelegate === delegate) {
            activeStreamingDelegate = null
        }
    }

    // --- Playback controls forwarded to the active streaming delegate, media app, or built-in streamer ---

    fun play() {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            delegate.play()
            return
        }
        if (isLocalActivity || activeController == null || _nowPlaying.value.title.isEmpty()) {
            LocalMediaController.togglePlayPause()
        } else {
            activeController?.transportControls?.play()
        }
    }

    fun pause() {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            delegate.pause()
            return
        }
        if (isLocalActivity) LocalMediaController.togglePlayPause()
        else activeController?.transportControls?.pause()
    }

    fun togglePlayPause() {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            if (_nowPlaying.value.isPlaying) delegate.pause() else delegate.play()
            return
        }
        if (isLocalActivity || activeController == null || _nowPlaying.value.title.isEmpty()) {
            LocalMediaController.togglePlayPause()
        } else if (_nowPlaying.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun skipNext() {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            delegate.skipNext()
            return
        }
        if (isLocalActivity || activeController == null) {
            LocalMediaController.skipNext()
        } else {
            activeController?.transportControls?.skipToNext()
        }
    }

    fun skipPrevious() {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            delegate.skipPrevious()
            return
        }
        if (isLocalActivity || activeController == null) {
            LocalMediaController.skipPrevious()
        } else {
            activeController?.transportControls?.skipToPrevious()
        }
    }

    fun seekTo(positionMs: Long) {
        val delegate = activeStreamingDelegate
        if (delegate != null) {
            delegate.seekTo(positionMs)
            _nowPlaying.update { it.copy(positionMs = positionMs, lastUpdateTimeMs = System.currentTimeMillis()) }
            return
        }
        if (isLocalActivity) LocalMediaController.seekTo(positionMs)
        else activeController?.transportControls?.seekTo(positionMs)

        _nowPlaying.update { it.copy(positionMs = positionMs, lastUpdateTimeMs = System.currentTimeMillis()) }
    }

    fun toggleShuffle() {
        if (isLocalActivity) LocalMediaController.toggleShuffle()
        else {
            activeController?.transportControls?.sendCustomAction("ACTION_TOGGLE_SHUFFLE", null)
        }
    }

    fun toggleRepeat() {
        if (isLocalActivity) LocalMediaController.toggleRepeat()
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

    fun forceLocalPlaybackActive() {
        activeStreamingDelegate?.let {
            try { it.onDeactivated() } catch (_: Exception) {}
        }
        activeStreamingDelegate = null
        isLocalActivity = true
        if (activeController != null &&
            activeController?.playbackState?.state == PlaybackState.STATE_PLAYING
        ) {
            activeController?.transportControls?.pause()
        }
    }

    fun updateFromLocalPlayer(
        isPlaying: Boolean,
        title: String,
        artist: String,
        album: String,
        positionMs: Long,
        durationMs: Long,
        canSkipNext: Boolean,
        canSkipPrevious: Boolean,
        shuffleModeEnabled: Boolean = false,
        repeatMode: Int = PlaybackState.STATE_NONE,
        playlist: List<PlaylistItem> = emptyList(),
        currentPlaylistIndex: Int = -1,
        albumArtBitmap: Bitmap? = null,
        isBuffering: Boolean = false,
        isLiveStream: Boolean = false,
        sourceApp: String = "Local Files",
        clearAlbumArt: Boolean = false
    ) {
        isLocalActivity = true
        _nowPlaying.update { current ->
            current.copy(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                positionMs = positionMs,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                isLiveStream = isLiveStream,
                sourceApp = sourceApp,
                hasActiveSession = true,
                canSkipNext = canSkipNext,
                canSkipPrevious = canSkipPrevious,
                canSeek = durationMs > 0 && !isLiveStream,
                isShuffleEnabled = shuffleModeEnabled,
                repeatMode = repeatMode,
                playlist = playlist,
                currentPlaylistIndex = currentPlaylistIndex,
                lastUpdateTimeMs = System.currentTimeMillis(),
                albumArt = if (clearAlbumArt) albumArtBitmap else (albumArtBitmap ?: current.albumArt)
            )
        }
    }

    fun updateRadioArtwork(bitmap: Bitmap?) {
        if (bitmap == null) return
        _nowPlaying.update { current ->
            if (current.isLiveStream) current.copy(albumArt = bitmap) else current
        }
    }

    /**
     * Resets playback state to idle after a radio stream is explicitly stopped.
     */
    fun clearRadioState() {
        isLocalActivity = false
        _nowPlaying.value = NowPlayingInfo()
        MediaSessionCallback.refreshActiveSessions()
    }
}

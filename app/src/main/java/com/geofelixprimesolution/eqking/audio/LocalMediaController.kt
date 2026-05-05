package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object LocalMediaController {
    
    private var exoPlayer: ExoPlayer? = null
    private var applicationContext: Context? = null
    private var pendingUris: List<Uri>? = null
    private var cachedPlaylist: List<PlaylistItem> = emptyList()
    
    private val _isPlayingLocal = MutableStateFlow(false)
    val isPlayingLocal: StateFlow<Boolean> = _isPlayingLocal.asStateFlow()

    fun initialize(context: Context, player: ExoPlayer) {
        applicationContext = context.applicationContext
        exoPlayer = player
        
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateState()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlayingLocal.value = isPlaying
                updateState()
            }
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                updateState()
            }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                updateState()
            }
            override fun onRepeatModeChanged(repeatMode: Int) {
                updateState()
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                updateState()
            }
        })
        
        pendingUris?.let {
            playUris(context, it)
            pendingUris = null
        }
    }

    fun playUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return

        for (uri in uris) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Ignore if not a generic SAF document
            }
        }

        MediaPlaybackState.forceLocalPlaybackActive()

        val player = exoPlayer
        if (player == null) {
            pendingUris = uris
            val sessionToken = androidx.media3.session.SessionToken(
                context, 
                android.content.ComponentName(context, LocalMediaPlaybackService::class.java)
            )
            val controllerFuture = androidx.media3.session.MediaController.Builder(context, sessionToken).buildAsync()
            controllerFuture.addListener({
                // The binding establishes the Foreground Service internally safely.
                val initializedPlayer = exoPlayer
                if (initializedPlayer != null) {
                    val savedUris = pendingUris
                    if (savedUris != null) {
                        pendingUris = null
                        playUris(context, savedUris)
                    }
                }
            }, ContextCompat.getMainExecutor(context))
            return
        }

        val mediaItems = uris.map { uri ->
            MediaItem.fromUri(uri)
        }
        cachedPlaylist = emptyList()
        player.setMediaItems(mediaItems)
        player.prepare()
        player.play()
    }

    /**
     * Plays a live internet radio stream (HTTP/HTTPS URL).
     * Bypasses the SAF permission block used for local content URIs.
     * Sets album art in MediaPlaybackState so the NowPlayingCard / ExpandedPlayerSheet
     * show the station favicon as artwork.
     */
    fun playRadioStream(
        context: Context,
        url: String,
        stationName: String,
        country: String = "",
        albumArt: android.graphics.Bitmap? = null
    ) {
        MediaPlaybackState.forceLocalPlaybackActive()
        // Update state immediately so the player card shows before ExoPlayer fires
        MediaPlaybackState.updateFromLocalPlayer(
            isPlaying = true,
            title = stationName,
            artist = if (country.isNotEmpty()) country else "Live Radio",
            album = "Internet Radio",
            positionMs = 0L,
            durationMs = 0L, // live stream — no duration
            canSkipNext = false,
            canSkipPrevious = false,
            albumArtBitmap = albumArt
        )
        val mediaItem = androidx.media3.common.MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(stationName)
                    .setArtist(if (country.isNotEmpty()) country else "Live Radio")
                    .setAlbumTitle("Internet Radio")
                    .build()
            )
            .build()

        val player = exoPlayer
        if (player == null) {
            val sessionToken = androidx.media3.session.SessionToken(
                context,
                android.content.ComponentName(context, LocalMediaPlaybackService::class.java)
            )
            val future = androidx.media3.session.MediaController.Builder(context, sessionToken).buildAsync()
            future.addListener({
                exoPlayer?.let { p ->
                    cachedPlaylist = emptyList()
                    p.setMediaItem(mediaItem)
                    p.prepare()
                    p.play()
                }
            }, ContextCompat.getMainExecutor(context))
            return
        }
        cachedPlaylist = emptyList()
        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    /**
     * Fully stops a radio stream. Unlike togglePlayPause(), guarantees the stream is dead.
     */
    fun stopRadioStream() {
        exoPlayer?.let {
            it.stop()
            it.clearMediaItems()
        }
        MediaPlaybackState.clearRadioState()
    }

    
    fun togglePlayPause() {
        exoPlayer?.let {
            if (it.isPlaying) it.pause() else it.play()
        }
    }
    
    fun skipNext() {
        exoPlayer?.seekToNext()
    }
    
    fun skipPrevious() {
        exoPlayer?.seekToPrevious()
    }
    
    fun seekTo(positionMs: Long) {
        exoPlayer?.seekTo(positionMs)
    }

    fun toggleShuffle() {
        val player = exoPlayer ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun toggleRepeat() {
        val player = exoPlayer ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun updateState() {
        val player = exoPlayer ?: return
        
        if (player.currentMediaItem == null) return
        
        val title = player.mediaMetadata.title?.toString() 
            ?: player.currentMediaItem?.localConfiguration?.uri?.lastPathSegment 
            ?: "Local Audio File"
        val artist = player.mediaMetadata.artist?.toString() ?: "Unknown Artist"
        val album = player.mediaMetadata.albumTitle?.toString() ?: ""
        
        if (cachedPlaylist.size != player.mediaItemCount) {
            val playlist = mutableListOf<PlaylistItem>()
            for (i in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(i)
                val iTitle = item.mediaMetadata.title?.toString() 
                    ?: item.localConfiguration?.uri?.lastPathSegment 
                    ?: "Audio Track ${i + 1}"
                val iArtist = item.mediaMetadata.artist?.toString() ?: ""
                playlist.add(PlaylistItem(iTitle, iArtist))
            }
            cachedPlaylist = playlist
        }
        val currentIndex = player.currentMediaItemIndex
        
        // Update MediaPlaybackState so the UI sees our local player
        MediaPlaybackState.updateFromLocalPlayer(
            isPlaying = player.isPlaying,
            title = title,
            artist = artist,
            album = album,
            positionMs = player.currentPosition,
            durationMs = player.duration.coerceAtLeast(0),
            canSkipNext = player.hasNextMediaItem(),
            canSkipPrevious = player.hasPreviousMediaItem(),
            shuffleModeEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            playlist = cachedPlaylist,
            currentPlaylistIndex = currentIndex
        )
    }

    fun onAudioSessionIdChanged(sessionId: Int) {
        val context = applicationContext ?: return
        val intent = Intent(context, EqService::class.java).apply {
            putExtra("ACTION", "android.media.action.OPEN_AUDIO_EFFECT_CONTROL")
            putExtra("SESSION_ID", sessionId)
        }
        ContextCompat.startForegroundService(context, intent)
    }
}

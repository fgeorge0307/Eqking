package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.geofelixprimesolution.eqking.network.RadioRepository
import com.geofelixprimesolution.eqking.network.RadioStation
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object LocalMediaController {

    private const val TAG = "Eqking:LocalMedia"
    private val controllerScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    private var exoPlayer: Player? = null
    private var applicationContext: Context? = null
    private var mediaControllerFuture: ListenableFuture<androidx.media3.session.MediaController>? = null
    private var pendingAction: (() -> Unit)? = null
    private var cachedPlaylist: List<PlaylistItem> = emptyList()
    private var lastForwardedSessionId: Int = -1

    // Track whether the current playback is a live stream vs local files
    private var isRadioStreamMode: Boolean = false
    private var isPreparingStream: Boolean = false
    private var currentRadioStationName: String = ""
    private var currentRadioCountry: String = ""
    private var currentRadioArt: Bitmap? = null

    private const val MAX_ARTWORK_DIM_PX = 512

    // Bounded 4 MB LruCache for downsampled station/stream artwork to prevent repeated network + heap allocations
    private val artworkCache by lazy {
        object : android.util.LruCache<String, Bitmap>(4 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
        }
    }

    fun trimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            artworkCache.evictAll()
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            artworkCache.trimToSize(artworkCache.maxSize() / 2)
        }
    }

    // Live station queue for seamless Next/Previous skipping & Up Next queue display
    private var radioQueue: List<RadioStation> = RadioRepository.CURATED_STREAMS
    private var currentRadioIndex: Int = 0

    private val _isPlayingLocal = MutableStateFlow(false)
    val isPlayingLocal: StateFlow<Boolean> = _isPlayingLocal.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _deviceInfo = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfo: StateFlow<DeviceInfo?> = _deviceInfo.asStateFlow()

    fun bindContext(context: Context) {
        if (applicationContext == null) {
            applicationContext = context.applicationContext
        }
    }

    fun onServiceDestroyed() {
        exoPlayer = null
        _isPlayingLocal.value = false
        _isBuffering.value = false
        _isCasting.value = false
        _deviceInfo.value = null
        onAudioSessionIdChanged(-1)
    }

    fun clearStreamError() {
        _streamError.value = null
    }

    fun setStationQueue(stations: List<RadioStation>) {
        if (stations.isNotEmpty()) {
            radioQueue = stations
        }
    }

    fun initialize(context: Context, player: Player) {
        applicationContext = context.applicationContext
        exoPlayer = player
        _deviceInfo.value = player.deviceInfo
        _isCasting.value = player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE

        player.addListener(object : Player.Listener {
            override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
                _deviceInfo.value = deviceInfo
                _isCasting.value = deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
                updateState()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlayingLocal.value = isPlaying
                if (isPlaying) {
                    isPreparingStream = false
                    _isBuffering.value = false
                    _streamError.value = null
                }
                updateState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _isBuffering.value = true
                    }
                    Player.STATE_READY -> {
                        isPreparingStream = false
                        _isBuffering.value = false
                    }
                    Player.STATE_ENDED, Player.STATE_IDLE -> {
                        if (!isPreparingStream) {
                            _isBuffering.value = false
                        }
                    }
                }
                updateState()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                updateState()
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer error: ${error.errorCodeName} - ${error.message}", error)
                isPreparingStream = false
                _isBuffering.value = false
                _isPlayingLocal.value = false
                val msg = if (isRadioStreamMode) {
                    "Stream unavailable (${currentRadioStationName.ifEmpty { "Live Stream" }}). Tap Next for another station."
                } else {
                    "Unable to play audio file."
                }
                _streamError.value = msg
                applicationContext?.let { ctx ->
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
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

        pendingAction?.let { action ->
            pendingAction = null
            action.invoke()
        }
    }

    private fun ensureServiceAndRun(context: Context, action: () -> Unit) {
        val appCtx = context.applicationContext
        applicationContext = appCtx
        val player = exoPlayer
        if (player != null) {
            action()
            return
        }
        pendingAction = action
        val sessionToken = androidx.media3.session.SessionToken(
            appCtx,
            android.content.ComponentName(appCtx, LocalMediaPlaybackService::class.java)
        )
        val controllerFuture = androidx.media3.session.MediaController.Builder(appCtx, sessionToken).buildAsync()
        mediaControllerFuture = controllerFuture
        controllerFuture.addListener({
            val pending = pendingAction
            if (exoPlayer != null && pending != null) {
                pendingAction = null
                pending.invoke()
            }
        }, ContextCompat.getMainExecutor(appCtx))
    }

    fun playUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return

        for (uri in uris) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Ignore if not a generic SAF document
            }
        }

        isRadioStreamMode = false
        isPreparingStream = false
        currentRadioStationName = ""
        currentRadioCountry = ""
        currentRadioArt = null
        _streamError.value = null
        MediaPlaybackState.forceLocalPlaybackActive()

        ensureServiceAndRun(context) {
            val player = exoPlayer ?: return@ensureServiceAndRun
            val mediaItems = uris.map { uri -> MediaItem.fromUri(uri) }
            cachedPlaylist = emptyList()
            player.setMediaItems(mediaItems)
            player.prepare()
            player.play()
        }
    }

    /**
     * Plays a list of [LibraryTrack] items starting at [startIndex], attaching full
     * track metadata (title, artist, album) so the player UI and notification display immediately.
     */
    fun playTracks(context: Context, tracks: List<LibraryTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val queue = tracks.subList(safeIndex, tracks.size)
        val first = queue.first()

        isRadioStreamMode = false
        isPreparingStream = false
        currentRadioStationName = ""
        currentRadioCountry = ""
        currentRadioArt = null
        _streamError.value = null

        MediaPlaybackState.forceLocalPlaybackActive()
        MediaPlaybackState.updateFromLocalPlayer(
            isPlaying = true,
            title = first.title,
            artist = first.artist,
            album = first.album,
            positionMs = 0L,
            durationMs = first.durationMs,
            canSkipNext = queue.size > 1,
            canSkipPrevious = false,
            playlist = queue.map { PlaylistItem(it.title, it.artist) },
            currentPlaylistIndex = 0,
            isBuffering = false,
            isLiveStream = false,
            sourceApp = "Local Files",
            clearAlbumArt = true,
            albumArtBitmap = null
        )

        val mediaItems = queue.map { track ->
            MediaItem.Builder()
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .build()
                )
                .build()
        }

        ensureServiceAndRun(context) {
            val player = exoPlayer ?: return@ensureServiceAndRun
            cachedPlaylist = queue.map { PlaylistItem(it.title, it.artist) }
            player.setMediaItems(mediaItems)
            player.prepare()
            player.play()
        }
    }

    /**
     * Plays a live internet radio or direct audio stream (HTTP/HTTPS URL).
     * Starts playback immediately and loads artwork asynchronously if [faviconUrl] is provided.
     */
    fun playRadioStream(
        context: Context,
        url: String,
        stationName: String,
        country: String = "",
        albumArt: Bitmap? = null,
        faviconUrl: String = ""
    ) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isEmpty()) return

        applicationContext = context.applicationContext
        isRadioStreamMode = true
        isPreparingStream = true
        currentRadioStationName = stationName.ifEmpty { "Live Audio Stream" }
        currentRadioCountry = country.ifEmpty { "Live Radio" }
        currentRadioArt = albumArt
        _isBuffering.value = true
        _streamError.value = null

        // Sync currentRadioIndex if the station is in radioQueue
        val foundIdx = radioQueue.indexOfFirst {
            it.streamUrl.equals(trimmedUrl, ignoreCase = true) ||
                it.name.equals(currentRadioStationName, ignoreCase = true)
        }
        if (foundIdx >= 0) {
            currentRadioIndex = foundIdx
        }

        val queueItems = radioQueue.map {
            PlaylistItem(it.name, "${it.countryFlag} ${it.country}".trim())
        }

        MediaPlaybackState.forceLocalPlaybackActive()
        MediaPlaybackState.updateFromLocalPlayer(
            isPlaying = true,
            title = currentRadioStationName,
            artist = currentRadioCountry,
            album = "Live Stream",
            positionMs = 0L,
            durationMs = 0L,
            canSkipNext = radioQueue.size > 1,
            canSkipPrevious = radioQueue.size > 1,
            playlist = queueItems,
            currentPlaylistIndex = currentRadioIndex,
            albumArtBitmap = albumArt,
            isBuffering = true,
            isLiveStream = true,
            sourceApp = "Live Stream",
            clearAlbumArt = true
        )

        // Fetch favicon asynchronously if not already supplied
        if (albumArt == null && faviconUrl.isNotBlank()) {
            val requestedStation = currentRadioStationName
            controllerScope.launch(Dispatchers.IO) {
                val bmp = downloadBitmap(faviconUrl)
                if (bmp != null && isRadioStreamMode && currentRadioStationName == requestedStation) {
                    currentRadioArt = bmp
                    MediaPlaybackState.updateRadioArtwork(bmp)
                }
            }
        }

        controllerScope.launch {
            val resolvedUrl = withContext(Dispatchers.IO) {
                resolvePlaylistStreamUrlIfNeeded(trimmedUrl)
            }
            val mediaItem = MediaItem.Builder()
                .setUri(resolvedUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(currentRadioStationName)
                        .setArtist(currentRadioCountry)
                        .setAlbumTitle("Live Stream")
                        .build()
                )
                .build()

            ensureServiceAndRun(context) {
                val player = exoPlayer ?: return@ensureServiceAndRun
                cachedPlaylist = queueItems
                player.setMediaItem(mediaItem)
                player.prepare()
                player.play()
            }
        }
    }

    /**
     * Plays a station at [index] in [radioQueue].
     */
    fun playQueueIndex(index: Int) {
        val ctx = applicationContext ?: return
        if (radioQueue.isEmpty()) return
        val safeIdx = ((index % radioQueue.size) + radioQueue.size) % radioQueue.size
        currentRadioIndex = safeIdx
        val st = radioQueue[safeIdx]
        playRadioStream(
            context = ctx,
            url = st.streamUrl,
            stationName = st.name,
            country = "${st.countryFlag} ${st.country}".trim(),
            faviconUrl = st.faviconUrl
        )
    }

    private fun resolvePlaylistStreamUrlIfNeeded(rawUrl: String): String {
        val lower = rawUrl.lowercase().substringBefore('?')
        if (!lower.endsWith(".pls") && !lower.endsWith(".m3u")) {
            return rawUrl
        }
        return try {
            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Eqking/1.0 (Android)")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            for (line in text.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("File", ignoreCase = true) && trimmed.contains("=")) {
                    val candidate = trimmed.substringAfter("=").trim()
                    if (candidate.startsWith("http://", true) || candidate.startsWith("https://", true)) {
                        return candidate
                    }
                } else if (!trimmed.startsWith("#") &&
                    (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true))
                ) {
                    return trimmed
                }
            }
            rawUrl
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse playlist URL $rawUrl, using direct URL", e)
            rawUrl
        }
    }

    private fun downloadBitmap(urlStr: String): Bitmap? {
        artworkCache.get(urlStr)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Eqking/1.0 (Android)")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            if (bytes.isEmpty()) return null

            // Pass 1: Read bounds only (0 pixel allocation)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)

            // Pass 2: Calculate power-of-2 inSampleSize to target <= 512x512
            var sampleSize = 1
            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w > MAX_ARTWORK_DIM_PX || h > MAX_ARTWORK_DIM_PX) {
                val halfW = w / 2
                val halfH = h / 2
                while ((halfW / sampleSize) >= MAX_ARTWORK_DIM_PX &&
                    (halfH / sampleSize) >= MAX_ARTWORK_DIM_PX
                ) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            val finalBmp = if (decoded.width > MAX_ARTWORK_DIM_PX || decoded.height > MAX_ARTWORK_DIM_PX) {
                val scale = MAX_ARTWORK_DIM_PX.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = decoded.scale(targetW, targetH)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
            artworkCache.put(urlStr, finalBmp)
            finalBmp
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fully stops a radio stream. Unlike togglePlayPause(), guarantees the stream is dead.
     */
    fun stopRadioStream() {
        isRadioStreamMode = false
        isPreparingStream = false
        currentRadioStationName = ""
        currentRadioCountry = ""
        currentRadioArt = null
        _isBuffering.value = false
        _isPlayingLocal.value = false
        exoPlayer?.let {
            it.stop()
            it.clearMediaItems()
        }
        MediaPlaybackState.clearRadioState()
    }

    fun pauseIfPlaying() {
        isPreparingStream = false
        _isBuffering.value = false
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        }
        _isPlayingLocal.value = false
    }

    fun togglePlayPause() {
        val player = exoPlayer
        if (player == null || player.currentMediaItem == null) {
            // Nothing loaded yet — immediately start playing the current/first station in the queue
            playQueueIndex(currentRadioIndex)
            return
        }
        if (player.isPlaying) {
            isPreparingStream = false
            player.pause()
        } else {
            if (isRadioStreamMode) {
                isPreparingStream = true
                _isBuffering.value = true
            }
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            player.play()
        }
    }

    fun skipNext() {
        if (isRadioStreamMode || exoPlayer == null || exoPlayer?.currentMediaItem == null) {
            playQueueIndex(currentRadioIndex + 1)
            return
        }
        exoPlayer?.seekToNext()
    }

    fun skipPrevious() {
        if (isRadioStreamMode || exoPlayer == null || exoPlayer?.currentMediaItem == null) {
            playQueueIndex(currentRadioIndex - 1)
            return
        }
        exoPlayer?.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer?.seekTo(positionMs)
    }

    fun toggleShuffle() {
        if (isRadioStreamMode) {
            val randomIdx = radioQueue.indices.random()
            playQueueIndex(randomIdx)
            return
        }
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
        if (player.currentMediaItem == null && !isPreparingStream) return

        val buffering = isPreparingStream || player.playbackState == Player.STATE_BUFFERING

        if (isRadioStreamMode) {
            val icyTitle = player.mediaMetadata.title?.toString()?.trim().orEmpty()
            val displayTitle = if (icyTitle.isNotEmpty() && !icyTitle.startsWith("http", ignoreCase = true)) {
                icyTitle
            } else {
                currentRadioStationName.ifEmpty { "Live Stream" }
            }
            val displayArtist = if (icyTitle.isNotEmpty() && icyTitle != currentRadioStationName && currentRadioStationName.isNotEmpty()) {
                "$currentRadioStationName · $currentRadioCountry"
            } else {
                currentRadioCountry.ifEmpty { "Live Radio" }
            }
            val queueItems = radioQueue.map {
                PlaylistItem(it.name, "${it.countryFlag} ${it.country}".trim())
            }

            MediaPlaybackState.updateFromLocalPlayer(
                isPlaying = player.isPlaying || isPreparingStream,
                title = displayTitle,
                artist = displayArtist,
                album = currentRadioStationName.ifEmpty { "Live Stream" },
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = 0L,
                canSkipNext = radioQueue.size > 1,
                canSkipPrevious = radioQueue.size > 1,
                shuffleModeEnabled = false,
                repeatMode = Player.REPEAT_MODE_OFF,
                playlist = queueItems,
                currentPlaylistIndex = currentRadioIndex,
                albumArtBitmap = currentRadioArt,
                isBuffering = buffering,
                isLiveStream = true,
                sourceApp = if (_isCasting.value) "Cast · Live Stream" else "Live Stream"
            )
            return
        }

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
            currentPlaylistIndex = currentIndex,
            isBuffering = buffering,
            isLiveStream = false,
            sourceApp = if (_isCasting.value) "Google Cast" else "Local Files"
        )
    }

    fun onAudioSessionIdChanged(sessionId: Int) {
        val context = applicationContext ?: return
        val previous = lastForwardedSessionId

        if (previous > 0 && previous != sessionId) {
            val closeIntent = Intent(context, EqService::class.java).apply {
                putExtra(AudioSessionReceiver.EXTRA_ACTION, AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
                putExtra(AudioSessionReceiver.EXTRA_SESSION_ID, previous)
                putExtra(AudioSessionReceiver.EXTRA_PACKAGE_NAME, context.packageName)
            }
            try {
                ContextCompat.startForegroundService(context, closeIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to notify EqService of closed audio session $previous", e)
            }
        }

        lastForwardedSessionId = if (sessionId > 0) sessionId else -1

        if (sessionId > 0) {
            val openIntent = Intent(context, EqService::class.java).apply {
                putExtra(AudioSessionReceiver.EXTRA_ACTION, AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                putExtra(AudioSessionReceiver.EXTRA_SESSION_ID, sessionId)
                putExtra(AudioSessionReceiver.EXTRA_PACKAGE_NAME, context.packageName)
            }
            try {
                ContextCompat.startForegroundService(context, openIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to notify EqService of audio session $sessionId", e)
            }
        }
    }
}

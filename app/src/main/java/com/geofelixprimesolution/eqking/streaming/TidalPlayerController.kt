package com.geofelixprimesolution.eqking.streaming

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.geofelixprimesolution.eqking.BuildConfig
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.audio.PlaylistItem
import com.geofelixprimesolution.eqking.audio.StreamingTransportDelegate
import com.tidal.sdk.eventproducer.EventProducer
import com.tidal.sdk.eventproducer.model.ConsentCategory
import com.tidal.sdk.eventproducer.model.EventsConfig
import com.tidal.sdk.player.Player
import com.tidal.sdk.player.common.model.AudioQuality
import com.tidal.sdk.player.common.model.MediaProduct
import com.tidal.sdk.player.common.model.ProductType
import com.tidal.sdk.player.playbackengine.model.Event
import com.tidal.sdk.player.playbackengine.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Native in-app TIDAL streaming engine powered by the official `com.tidal.sdk:player`
 * (Media3/ExoPlayer). Streams TIDAL audio directly inside Eqking so Eqking's global
 * 8-band EQ processes the audio in real time, and integrates with [MediaPlaybackState]
 * for seamless mini-player & full-screen Now Playing transport controls.
 */
object TidalPlayerController : StreamingTransportDelegate {

    private const val TAG = "TidalPlayerController"
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    private var player: Player? = null
    private var eventJob: Job? = null
    private var progressJob: Job? = null

    private var queue: List<LibraryTrack> = emptyList()
    private var currentIndex: Int = -1
    private var currentArtBitmap: Bitmap? = null

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError

    private val _activeTrackId = MutableStateFlow<String?>(null)
    val activeTrackId: StateFlow<String?> = _activeTrackId

    override val sourceName: String = "TIDAL"

    fun clearError() {
        _playbackError.value = null
    }

    /**
     * Loads and immediately plays a TIDAL track (with surrounding queue for gapless next/prev)
     * directly inside Eqking using the official TIDAL Media3 Player SDK.
     */
    fun playTrack(context: Context, track: LibraryTrack, queueTracks: List<LibraryTrack>) {
        val productId = extractTidalTrackId(track)
        if (productId.isBlank()) {
            _playbackError.value = "Invalid TIDAL track ID."
            return
        }

        val tidalPlayer = ensurePlayer(context)
        if (tidalPlayer == null) {
            _playbackError.value = "TIDAL SDK is not ready. Configure your TIDAL Client ID and sign in first."
            return
        }

        _playbackError.value = null
        queue = if (queueTracks.isNotEmpty()) queueTracks else listOf(track)
        currentIndex = queue.indexOfFirst { extractTidalTrackId(it) == productId }.coerceAtLeast(0)
        _activeTrackId.value = productId

        MediaPlaybackState.activateStreamingDelegate(this)

        try {
            val engine = tidalPlayer.playbackEngine
            engine.load(MediaProduct(ProductType.TRACK, productId))
            queueNextItem(engine)
            engine.play()

            // Immediately surface track metadata & buffering indicator in Eqking's player bar
            currentArtBitmap = null
            publishNowPlaying(isPlaying = true, isBuffering = true, positionMs = 0L)
            loadArtAsync(TidalRepository.albumArtCache[track.albumId])
            startProgressTicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start TIDAL playback: ${e.message}", e)
            _playbackError.value = "TIDAL playback error: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    private fun ensurePlayer(context: Context): Player? {
        player?.let { return it }
        val app = context.applicationContext as? Application ?: return null
        val credentialsProvider = TidalManager.getCredentialsProvider(app) ?: return null

        return try {
            val eventProducer = EventProducer.getInstance(
                credentialsProvider = credentialsProvider,
                config = EventsConfig(
                    maxDiskUsageBytes = 2 * 1024 * 1024,
                    blockedConsentCategories = setOf(ConsentCategory.TARGETING),
                    appVersion = BuildConfig.VERSION_NAME
                ),
                context = app,
                coroutineScope = scope
            )

            val created = Player(
                application = app,
                credentialsProvider = credentialsProvider,
                eventSender = eventProducer.eventSender,
                version = BuildConfig.VERSION_NAME,
                isDebuggable = BuildConfig.DEBUG
            ).apply {
                playbackEngine.streamingWifiAudioQuality = AudioQuality.HI_RES_LOSSLESS
                playbackEngine.streamingCellularAudioQuality = AudioQuality.HIGH
            }

            player = created
            observeEvents(created)
            created
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TIDAL Player SDK: ${e.message}", e)
            _playbackError.value = "Failed to initialize TIDAL audio engine: ${e.localizedMessage}"
            null
        }
    }

    private fun observeEvents(tidalPlayer: Player) {
        eventJob?.cancel()
        eventJob = scope.launch {
            tidalPlayer.playbackEngine.events.collect { event ->
                when (event) {
                    is Event.PlaybackStateChange -> {
                        when (event.playbackState) {
                            PlaybackState.PLAYING -> {
                                publishNowPlaying(
                                    isPlaying = true,
                                    isBuffering = false,
                                    positionMs = (tidalPlayer.playbackEngine.assetPosition * 1000f).toLong()
                                )
                                startProgressTicker()
                            }
                            PlaybackState.STALLED -> {
                                publishNowPlaying(
                                    isPlaying = false,
                                    isBuffering = true,
                                    positionMs = (tidalPlayer.playbackEngine.assetPosition * 1000f).toLong()
                                )
                            }
                            PlaybackState.NOT_PLAYING -> {
                                stopProgressTicker()
                                publishNowPlaying(
                                    isPlaying = false,
                                    isBuffering = false,
                                    positionMs = (tidalPlayer.playbackEngine.assetPosition * 1000f).toLong()
                                )
                            }
                            PlaybackState.IDLE -> {
                                stopProgressTicker()
                            }
                        }
                    }

                    is Event.MediaProductTransition -> {
                        val transitionedId = event.mediaProduct.productId
                        val newIdx = queue.indexOfFirst { extractTidalTrackId(it) == transitionedId }
                        if (newIdx >= 0) {
                            currentIndex = newIdx
                            _activeTrackId.value = transitionedId
                            queueNextItem(tidalPlayer.playbackEngine)
                            currentArtBitmap = null
                            publishNowPlaying(isPlaying = true, isBuffering = false, positionMs = 0L)
                            loadArtAsync(TidalRepository.albumArtCache[queue[newIdx].albumId])
                        }
                    }

                    is Event.StreamingPrivilegesRevoked -> {
                        _playbackError.value =
                            "TIDAL playback paused because another device (${event.privilegedClientDisplayName ?: "another session"}) started streaming."
                        publishNowPlaying(isPlaying = false, isBuffering = false)
                    }

                    is Event.Error -> {
                        Log.e(TAG, "TIDAL PlaybackEngine error [${event.errorCode}]", event)
                        _playbackError.value = when (event) {
                            is Event.Error.ContentNotAvailableForSubscription ->
                                "This TIDAL track requires an active TIDAL subscription with streaming playback enabled."
                            is Event.Error.ContentNotAvailableInLocation ->
                                "This track is not available in your region on TIDAL."
                            is Event.Error.NotAllowed ->
                                "TIDAL playback not permitted for this app credential (requires 'playback' scope)."
                            is Event.Error.Network ->
                                "TIDAL network error while buffering audio. Check your connection."
                            else ->
                                "TIDAL playback error (${event.errorCode})."
                        }
                        publishNowPlaying(isPlaying = false, isBuffering = false)
                    }

                    else -> Unit
                }
            }
        }
    }

    private fun queueNextItem(engine: com.tidal.sdk.player.playbackengine.PlaybackEngine) {
        val nextTrack = queue.getOrNull(currentIndex + 1)
        val nextId = nextTrack?.let { extractTidalTrackId(it) }?.takeIf { it.isNotBlank() }
        try {
            engine.setNext(nextId?.let { MediaProduct(ProductType.TRACK, it) })
        } catch (_: Exception) {}
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(500)
                val engine = player?.playbackEngine ?: break
                if (engine.playbackState == PlaybackState.PLAYING) {
                    val posMs = (engine.assetPosition * 1000f).toLong().coerceAtLeast(0L)
                    publishNowPlaying(isPlaying = true, isBuffering = false, positionMs = posMs)
                }
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun publishNowPlaying(
        isPlaying: Boolean,
        isBuffering: Boolean,
        positionMs: Long = ((player?.playbackEngine?.assetPosition ?: 0f) * 1000f).toLong()
    ) {
        val track = queue.getOrNull(currentIndex) ?: return
        MediaPlaybackState.updateFromLocalPlayer(
            isPlaying = isPlaying,
            title = track.title,
            artist = track.artist,
            album = track.album,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = track.durationMs,
            canSkipNext = currentIndex + 1 < queue.size,
            canSkipPrevious = currentIndex > 0,
            playlist = queue.map { PlaylistItem(it.title, it.artist) },
            currentPlaylistIndex = currentIndex,
            albumArtBitmap = currentArtBitmap,
            isBuffering = isBuffering,
            sourceApp = "TIDAL",
            clearAlbumArt = currentArtBitmap == null
        )
    }

    private fun loadArtAsync(url: String?) {
        if (url.isNullOrBlank()) return
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (bmp != null) {
                currentArtBitmap = bmp
                val engine = player?.playbackEngine
                publishNowPlaying(
                    isPlaying = engine?.playbackState == PlaybackState.PLAYING,
                    isBuffering = engine?.playbackState == PlaybackState.STALLED
                )
            }
        }
    }

    // ─── StreamingTransportDelegate Implementation ────────────────────────────

    override fun play() {
        val engine = player?.playbackEngine ?: return
        if (engine.playbackState != PlaybackState.IDLE) {
            engine.play()
            startProgressTicker()
        }
    }

    override fun pause() {
        val engine = player?.playbackEngine ?: return
        if (engine.playbackState != PlaybackState.IDLE) {
            engine.pause()
            stopProgressTicker()
        }
    }

    override fun skipNext() {
        val nextIdx = currentIndex + 1
        val nextTrack = queue.getOrNull(nextIdx) ?: return
        val engine = player?.playbackEngine ?: return
        currentIndex = nextIdx
        val productId = extractTidalTrackId(nextTrack)
        _activeTrackId.value = productId
        engine.load(MediaProduct(ProductType.TRACK, productId))
        queueNextItem(engine)
        engine.play()
        currentArtBitmap = null
        publishNowPlaying(isPlaying = true, isBuffering = true, positionMs = 0L)
        loadArtAsync(TidalRepository.albumArtCache[nextTrack.albumId])
    }

    override fun skipPrevious() {
        val engine = player?.playbackEngine ?: return
        if (engine.assetPosition > 3f) {
            engine.seek(0f)
            publishNowPlaying(isPlaying = engine.playbackState == PlaybackState.PLAYING, isBuffering = false, positionMs = 0L)
            return
        }
        val prevIdx = (currentIndex - 1).coerceAtLeast(0)
        val prevTrack = queue.getOrNull(prevIdx) ?: return
        currentIndex = prevIdx
        val productId = extractTidalTrackId(prevTrack)
        _activeTrackId.value = productId
        engine.load(MediaProduct(ProductType.TRACK, productId))
        queueNextItem(engine)
        engine.play()
        currentArtBitmap = null
        publishNowPlaying(isPlaying = true, isBuffering = true, positionMs = 0L)
        loadArtAsync(TidalRepository.albumArtCache[prevTrack.albumId])
    }

    override fun seekTo(positionMs: Long) {
        val engine = player?.playbackEngine ?: return
        if (engine.playbackState != PlaybackState.IDLE) {
            engine.seek(positionMs.coerceAtLeast(0L) / 1000f)
        }
    }

    override fun onDeactivated() {
        pause()
    }

    fun stopAndClear() {
        stopProgressTicker()
        runCatching { player?.playbackEngine?.reset() }
        MediaPlaybackState.clearStreamingDelegate(this)
        queue = emptyList()
        currentIndex = -1
        currentArtBitmap = null
        _activeTrackId.value = null
        _playbackError.value = null
    }

    private fun extractTidalTrackId(track: LibraryTrack): String =
        track.uri.toString().removePrefix("tidal:track:").trim()
}

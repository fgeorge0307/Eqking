package com.geofelixprimesolution.eqking.audio

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.core.net.toUri
import androidx.media3.cast.CastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.data.FavoriteStation
import com.geofelixprimesolution.eqking.data.PlaylistEntity
import com.geofelixprimesolution.eqking.data.PlaylistTrackEntity
import com.geofelixprimesolution.eqking.network.RadioRepository
import com.geofelixprimesolution.eqking.network.RadioStation
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
class LocalMediaPlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private lateinit var activePlayer: Player
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Eqking/1.0 (Android; High-Res Audio Engine)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val localExoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        localExoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                // Forward ExoPlayer's audioSessionId to the EQ DSP engine
                LocalMediaController.onAudioSessionIdChanged(audioSessionId)
            }
        })

        // Wrap local ExoPlayer with Jetpack Media3 CastPlayer so Output Switcher and
        // Cast MediaRouteButton seamlessly hand off playback between phone & Cast receivers.
        activePlayer = try {
            CastPlayer.Builder(this)
                .setLocalPlayer(localExoPlayer)
                .build()
        } catch (t: Throwable) {
            Log.w(TAG, "CastPlayer unavailable in this environment; using local ExoPlayer", t)
            localExoPlayer
        }

        LocalMediaController.initialize(this, activePlayer)

        // ExoPlayer allocates its audioSessionId inside the constructor (API 21+), before
        // addAnalyticsListener() is attached — forward the initial session ID immediately.
        if (localExoPlayer.audioSessionId > 0) {
            LocalMediaController.onAudioSessionIdChanged(localExoPlayer.audioSessionId)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, activePlayer, EqkingLibraryCallback())
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        serviceScope.cancel()
        // Release MediaLibrarySession BEFORE the player.
        // The session holds an internal reference to the player — releasing the player first
        // causes the session's internal cleanup to crash with IllegalStateException.
        mediaLibrarySession?.release()
        if (::activePlayer.isInitialized) {
            activePlayer.release()
        }
        mediaLibrarySession = null
        LocalMediaController.onServiceDestroyed()
        super.onDestroy()
    }

    private inner class EqkingLibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = buildBrowsableFolder(
                mediaId = ROOT_ID,
                title = "Eqking",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = launchFuture {
            try {
                val items = loadChildrenForParent(parentId)
                val paged = paginate(items, page, pageSize)
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed loading media library children for $parentId", e)
                LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = launchFuture {
            try {
                val resolved = resolveMediaItemById(mediaId)
                if (resolved != null) {
                    LibraryResult.ofItem(resolved, null)
                } else {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed resolving media item $mediaId", e)
                LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = launchFuture {
            try {
                mediaItems.map { item ->
                    if (item.localConfiguration?.uri != null) {
                        item
                    } else {
                        resolveMediaItemById(item.mediaId) ?: item
                    }
                }.toMutableList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed resolving added media items", e)
                mediaItems
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = launchFuture {
            try {
                val count = searchLibrary(query).size
                session.notifySearchResultChanged(browser, query, count, params)
                LibraryResult.ofVoid(params)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed media library search for '$query'", e)
                LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = launchFuture {
            try {
                val results = searchLibrary(query)
                val paged = paginate(results, page, pageSize)
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed retrieving search results for '$query'", e)
                LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
            }
        }
    }

    private fun <T> launchFuture(block: suspend () -> T): ListenableFuture<T> {
        return CallbackToFutureAdapter.getFuture { completer ->
            val job = serviceScope.launch {
                try {
                    completer.set(block())
                } catch (_: CancellationException) {
                    completer.setCancelled()
                } catch (t: Throwable) {
                    completer.setException(t)
                }
            }
            completer.addCancellationListener({ job.cancel() }, Runnable::run)
            "EqkingMediaLibraryFuture"
        }
    }

    private suspend fun loadChildrenForParent(parentId: String): List<MediaItem> {
        val db = EqDatabase.getDatabase(this)
        return when {
            parentId == ROOT_ID -> listOf(
                buildBrowsableFolder(
                    mediaId = FAVORITES_ID,
                    title = "Favorite Stations",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
                ),
                buildBrowsableFolder(
                    mediaId = RADIO_ID,
                    title = "Live Radio",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
                ),
                buildBrowsableFolder(
                    mediaId = LOCAL_MUSIC_ID,
                    title = "Local Music",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                ),
                buildBrowsableFolder(
                    mediaId = PLAYLISTS_ID,
                    title = "Playlists",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
                )
            )
            parentId == FAVORITES_ID -> {
                db.favoriteStationDao().getAllFavorites().first().map { it.toMediaItem() }
            }
            parentId == RADIO_ID -> {
                RadioRepository.CURATED_STREAMS.map { it.toMediaItem() }
            }
            parentId == LOCAL_MUSIC_ID -> {
                loadLocalTracksSafely().map { it.toMediaItem() }
            }
            parentId == PLAYLISTS_ID -> {
                db.playlistDao().getAllPlaylists().first().map { it.toFolderMediaItem() }
            }
            parentId.startsWith(PLAYLIST_PREFIX) -> {
                val playlistId = parentId.removePrefix(PLAYLIST_PREFIX).toIntOrNull()
                    ?: return emptyList()
                db.playlistDao().getTracksForPlaylist(playlistId).first().map { it.toMediaItem() }
            }
            else -> emptyList()
        }
    }

    private suspend fun resolveMediaItemById(mediaId: String): MediaItem? {
        val db = EqDatabase.getDatabase(this)
        return when {
            mediaId == ROOT_ID -> buildBrowsableFolder(ROOT_ID, "Eqking", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            mediaId == FAVORITES_ID -> buildBrowsableFolder(FAVORITES_ID, "Favorite Stations", MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
            mediaId == RADIO_ID -> buildBrowsableFolder(RADIO_ID, "Live Radio", MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
            mediaId == LOCAL_MUSIC_ID -> buildBrowsableFolder(LOCAL_MUSIC_ID, "Local Music", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            mediaId == PLAYLISTS_ID -> buildBrowsableFolder(PLAYLISTS_ID, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
            mediaId.startsWith(PLAYLIST_PREFIX) -> {
                val playlistId = mediaId.removePrefix(PLAYLIST_PREFIX).toIntOrNull() ?: return null
                db.playlistDao().getAllPlaylists().first()
                    .firstOrNull { it.id == playlistId }
                    ?.toFolderMediaItem()
            }
            mediaId.startsWith(STATION_PREFIX) -> {
                val uuid = mediaId.removePrefix(STATION_PREFIX)
                db.favoriteStationDao().getAllFavorites().first()
                    .firstOrNull { it.uuid == uuid }
                    ?.toMediaItem()
                    ?: RadioRepository.CURATED_STREAMS
                        .firstOrNull { it.uuid == uuid }
                        ?.toMediaItem()
            }
            mediaId.startsWith(TRACK_PREFIX) -> {
                val trackId = mediaId.removePrefix(TRACK_PREFIX).toLongOrNull() ?: return null
                loadLocalTracksSafely().firstOrNull { it.id == trackId }?.toMediaItem()
            }
            mediaId.startsWith(PLAYLIST_TRACK_PREFIX) -> {
                val parts = mediaId.removePrefix(PLAYLIST_TRACK_PREFIX).split(":")
                val playlistId = parts.getOrNull(0)?.toIntOrNull() ?: return null
                val trackRowId = parts.getOrNull(1)?.toIntOrNull() ?: return null
                db.playlistDao().getTracksForPlaylist(playlistId).first()
                    .firstOrNull { it.id == trackRowId }
                    ?.toMediaItem()
            }
            else -> null
        }
    }

    private suspend fun searchLibrary(query: String): List<MediaItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val db = EqDatabase.getDatabase(this)
        val results = mutableListOf<MediaItem>()

        db.favoriteStationDao().getAllFavorites().first()
            .filter { it.name.contains(q, ignoreCase = true) || it.tags.contains(q, ignoreCase = true) }
            .mapTo(results) { it.toMediaItem() }

        val seenIds = results.map { it.mediaId }.toHashSet()
        RadioRepository.CURATED_STREAMS
            .filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.country.contains(q, ignoreCase = true) ||
                    it.tags.any { tag -> tag.contains(q, ignoreCase = true) }
            }
            .map { it.toMediaItem() }
            .filterTo(results) { seenIds.add(it.mediaId) }

        loadLocalTracksSafely()
            .filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
            .mapTo(results) { it.toMediaItem() }

        return results
    }

    private fun loadLocalTracksSafely(): List<LibraryTrack> {
        return try {
            LocalMusicRepository(this).getTracks()
        } catch (se: SecurityException) {
            Log.d(TAG, "Local audio permission not granted for media browsing", se)
            emptyList()
        }
    }

    private fun FavoriteStation.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(country.ifBlank { "Live Radio" })
            .setAlbumTitle("Favorite Stations")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        if (faviconUrl.isNotBlank()) {
            metadataBuilder.setArtworkUri(faviconUrl.toUri())
        }
        return MediaItem.Builder()
            .setMediaId("$STATION_PREFIX$uuid")
            .setUri(streamUrl)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun RadioStation.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(subtitleLabel)
            .setAlbumTitle("Live Radio")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        if (faviconUrl.isNotBlank()) {
            metadataBuilder.setArtworkUri(faviconUrl.toUri())
        }
        return MediaItem.Builder()
            .setMediaId("$STATION_PREFIX$uuid")
            .setUri(streamUrl)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun LibraryTrack.toMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId("$TRACK_PREFIX$id")
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    private fun PlaylistEntity.toFolderMediaItem(): MediaItem {
        return buildBrowsableFolder(
            mediaId = "$PLAYLIST_PREFIX$id",
            title = name,
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST
        )
    }

    private fun PlaylistTrackEntity.toMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId("$PLAYLIST_TRACK_PREFIX$playlistId:$id")
            .setUri(trackUri.toUri())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(trackTitle)
                    .setArtist(trackArtist)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    private fun buildBrowsableFolder(
        mediaId: String,
        title: String,
        mediaType: Int
    ): MediaItem {
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .build()
            )
            .build()
    }

    companion object {
        private const val TAG = "Eqking:MediaLibrary"

        const val ROOT_ID = "eqking_root"
        const val FAVORITES_ID = "eqking_favorites"
        const val RADIO_ID = "eqking_radio"
        const val LOCAL_MUSIC_ID = "eqking_local_music"
        const val PLAYLISTS_ID = "eqking_playlists"
        const val PLAYLIST_PREFIX = "eqking_playlist:"
        const val STATION_PREFIX = "eqking_station:"
        const val TRACK_PREFIX = "eqking_track:"
        const val PLAYLIST_TRACK_PREFIX = "eqking_pltrack:"

        internal fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
            if (items.isEmpty() || page < 0 || pageSize <= 0) return emptyList()
            val fromIndex = page.toLong() * pageSize.toLong()
            if (fromIndex >= items.size) return emptyList()
            val toIndex = (fromIndex + pageSize).coerceAtMost(items.size.toLong()).toInt()
            return items.subList(fromIndex.toInt(), toIndex)
        }
    }
}

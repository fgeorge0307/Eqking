package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.net.toUri
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.audio.PlaylistItem
import com.geofelixprimesolution.eqking.audio.StreamingTransportDelegate
import com.geofelixprimesolution.eqking.network.SpotifyDeviceDto
import com.geofelixprimesolution.eqking.network.SpotifyErrorEnvelope
import com.geofelixprimesolution.eqking.network.SpotifyPaging
import com.geofelixprimesolution.eqking.network.SpotifyPlayOffset
import com.geofelixprimesolution.eqking.network.SpotifyPlayRequest
import com.geofelixprimesolution.eqking.network.SpotifyPlaylistDto
import com.geofelixprimesolution.eqking.network.SpotifyPlaylistItemDto
import com.geofelixprimesolution.eqking.network.SpotifyRetrofit
import com.geofelixprimesolution.eqking.network.SpotifyTokenResponse
import com.geofelixprimesolution.eqking.network.SpotifyTrackDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.net.HttpURLConnection
import java.net.URL

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int,
    val ownerName: String? = null
)

data class SpotifyConnectDevice(
    val id: String,
    val name: String,
    val type: String,
    val isActive: Boolean
)

/**
 * Industry-standard Spotify Web API (2026 spec) + Spotify Connect repository.
 *
 * Supports:
 * - OAuth 2.0 PKCE token exchange & refresh-token rotation (with 6-month expiry handling)
 * - Spotify Feb 2026 Web API playlist schema (`items` / `item`) AND legacy (`tracks` / `track`) fallback
 * - Independent loading of Liked Songs & User Playlists (so one failure never blocks the other)
 * - Pagination across Liked Songs, Playlists, and Playlist Items
 * - Catalog Search compliant with Spotify's Feb 2026 Dev Mode `limit = 10` cap
 * - Stay-in-app Spotify Connect playback control routed through Eqking's global DSP/EQ
 */
object SpotifyRepository : StreamingTransportDelegate {

    private const val TAG = "SpotifyRepository"
    private const val PAGE_SIZE = 50
    internal const val SEARCH_LIMIT = 10
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var appContext: Context? = null

    private val _userDisplayName = MutableStateFlow<String?>(null)
    val userDisplayName: StateFlow<String?> = _userDisplayName

    private val _tracks = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val tracks: StateFlow<List<LibraryTrack>> = _tracks

    private val _playlists = MutableStateFlow<List<SpotifyPlaylist>>(emptyList())
    val playlists: StateFlow<List<SpotifyPlaylist>> = _playlists

    private val _activePlaylist = MutableStateFlow<SpotifyPlaylist?>(null)
    val activePlaylist: StateFlow<SpotifyPlaylist?> = _activePlaylist

    private val _playlistTracks = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val playlistTracks: StateFlow<List<LibraryTrack>> = _playlistTracks

    private val _searchResults = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val searchResults: StateFlow<List<LibraryTrack>> = _searchResults

    private val _devices = MutableStateFlow<List<SpotifyConnectDevice>>(emptyList())
    val devices: StateFlow<List<SpotifyConnectDevice>> = _devices

    private val _selectedDeviceId = MutableStateFlow<String?>(null)
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore

    private val _isLoadingMorePlaylists = MutableStateFlow(false)
    val isLoadingMorePlaylists: StateFlow<Boolean> = _isLoadingMorePlaylists

    private val _isPlaylistLoading = MutableStateFlow(false)
    val isPlaylistLoading: StateFlow<Boolean> = _isPlaylistLoading

    private val _isLoadingMorePlaylistTracks = MutableStateFlow(false)
    val isLoadingMorePlaylistTracks: StateFlow<Boolean> = _isLoadingMorePlaylistTracks

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching

    private val _hasMoreTracks = MutableStateFlow(false)
    val hasMoreTracks: StateFlow<Boolean> = _hasMoreTracks

    private val _hasMorePlaylists = MutableStateFlow(false)
    val hasMorePlaylists: StateFlow<Boolean> = _hasMorePlaylists

    private val _hasMorePlaylistTracks = MutableStateFlow(false)
    val hasMorePlaylistTracks: StateFlow<Boolean> = _hasMorePlaylistTracks

    private var playlistNextOffset: Int = 0
    private var activePlaylistNextOffset: Int = 0

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _playbackNotice = MutableStateFlow<String?>(null)
    val playbackNotice: StateFlow<String?> = _playbackNotice

    /** Album art URLs keyed by the LibraryTrack.albumId (= album.id.hashCode().toLong()) */
    val albumArtCache = HashMap<Long, String>()

    override val sourceName: String = "Spotify"

    // ─── Auth & Library Loading ───────────────────────────────────────────────

    fun reportAuthError(error: String) {
        _errorMessage.value = when (error) {
            "access_denied" -> "Spotify sign-in was cancelled."
            "state_mismatch" -> "Spotify sign-in session did not match. Please tap Sign In again."
            else -> "Spotify sign-in failed: $error"
        }
    }

    fun clearNotices() {
        _errorMessage.value = null
        _playbackNotice.value = null
    }

    /**
     * Exchange the OAuth auth code for an access token (PKCE), persist it,
     * then immediately load the user's playlists, Liked Songs & available Connect devices.
     */
    suspend fun exchangeTokenAndLoad(context: Context, authCode: String) {
        appContext = context.applicationContext
        _errorMessage.value = null
        try {
            val codeVerifier = SpotifyManager.getCodeVerifier(context)
            if (codeVerifier.isEmpty()) {
                Log.e(TAG, "PKCE code verifier missing — cannot exchange token")
                _errorMessage.value = "Session verifier expired. Please tap Sign In again."
                return
            }
            val redirectUri = SpotifyManager.getLastUsedRedirectUri(context)
            val httpResponse = SpotifyRetrofit.auth.exchangeCode(
                grantType    = "authorization_code",
                code         = authCode,
                redirectUri  = redirectUri,
                clientId     = SpotifyManager.resolvedClientId(),
                codeVerifier = codeVerifier
            )
            if (!httpResponse.isSuccessful) {
                val rawErr = httpResponse.errorBody()?.string()
                val tokenErr = parseTokenError(rawErr)
                Log.e(TAG, "exchangeCode HTTP ${httpResponse.code()}: ${tokenErr ?: rawErr}")
                _errorMessage.value = if (!tokenErr.isNullOrBlank()) {
                    "Spotify login failed: $tokenErr"
                } else {
                    describeSpotifyHttpError(httpResponse.code())
                }
                return
            }
            val response = httpResponse.body()
            if (response == null || response.error != null || response.accessToken.isEmpty()) {
                val detail = response?.errorDescription ?: response?.error ?: "Empty token"
                Log.e(TAG, "Token exchange error: $detail")
                _errorMessage.value = "Spotify login failed: $detail"
                return
            }
            SpotifyManager.clearPendingAuthSession(context)
            StreamingAuthState.setSpotifyToken(context, response.accessToken, response.refreshToken)
            StreamingAuthState.setSpotifyConnected(context, true)
            loadLibrary(context, response.accessToken)
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            Log.e(TAG, "exchangeTokenAndLoad HTTP ${e.code()}: ${detail ?: e.message()}")
            _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "exchangeTokenAndLoad failed: ${e.message}")
            _errorMessage.value = "Network error signing in to Spotify. Check your connection."
        }
    }

    /**
     * Load user profile, first page of Liked Songs, first page of Playlists, and Connect devices.
     * Liked Songs and Playlists are fetched independently so an issue on one endpoint never hides the other.
     */
    suspend fun loadLibrary(context: Context, token: String = StreamingAuthState.spotifyAccessToken.value) {
        appContext = context.applicationContext
        if (token.isEmpty()) return
        _isLoading.value = true
        _errorMessage.value = null
        try {
            // 1. User profile (best-effort)
            runCatching {
                val profile = withValidToken(context) { auth ->
                    SpotifyRetrofit.api.getCurrentUserProfile(auth)
                }
                _userDisplayName.value = profile.displayName?.takeIf { it.isNotBlank() } ?: profile.id.takeIf { it.isNotBlank() }
            }

            // 2. Liked Songs (independent)
            var tracksError: Throwable? = null
            try {
                val savedResponse = withValidToken(context) { auth ->
                    SpotifyRetrofit.api.getSavedTracks(auth, limit = PAGE_SIZE, offset = 0)
                }
                albumArtCache.clear()
                val mappedTracks = savedResponse.items.mapNotNull { it.track?.toLibraryTrack() }
                _tracks.value = mappedTracks
                _hasMoreTracks.value = savedResponse.next != null && mappedTracks.size < savedResponse.total
            } catch (e: Throwable) {
                tracksError = e
                Log.w(TAG, "getSavedTracks failed: ${e.message}")
            }

            // 3. User Playlists (independent — still runs even if Liked Songs failed)
            var playlistsError: Throwable? = null
            try {
                val playlistsResponse = withValidToken(context) { auth ->
                    SpotifyRetrofit.api.getPlaylists(auth, limit = PAGE_SIZE, offset = 0)
                }
                val mappedPlaylists = playlistsResponse.items
                    .filter { it.id.isNotBlank() }
                    .map { it.toDomainPlaylist() }
                _playlists.value = mappedPlaylists
                playlistNextOffset = playlistsResponse.items.size
                _hasMorePlaylists.value = playlistsResponse.next != null && playlistNextOffset < playlistsResponse.total
            } catch (e: Throwable) {
                playlistsError = e
                Log.w(TAG, "getPlaylists failed: ${e.message}")
            }

            // Surface actionable error only if BOTH failed or the user was disconnected (401)
            val primaryError = when {
                tracksError != null && playlistsError != null -> playlistsError
                !StreamingAuthState.isSpotifyConnected.value -> tracksError ?: playlistsError
                else -> null
            }
            if (primaryError != null) {
                reportThrowableError(primaryError, "Unable to sync Spotify library. Check your connection and retry.")
            } else if (tracksError != null && _playlists.value.isNotEmpty()) {
                _playbackNotice.value = "Playlists synced, but Liked Songs could not be loaded right now."
            } else if (playlistsError != null && _tracks.value.isNotEmpty()) {
                _playbackNotice.value = "Liked Songs synced, but Playlists could not be loaded right now."
            }

            // 4. Refresh available Connect devices best-effort
            runCatching { refreshDevices(context) }
        } finally {
            _isLoading.value = false
        }
    }

    /** Load the next page of Liked Songs. */
    suspend fun loadMoreTracks(context: Context) {
        if (_isLoadingMore.value || !_hasMoreTracks.value) return
        appContext = context.applicationContext
        _isLoadingMore.value = true
        try {
            val offset = _tracks.value.size
            val page = withValidToken(context) { auth ->
                SpotifyRetrofit.api.getSavedTracks(auth, limit = PAGE_SIZE, offset = offset)
            }
            val added = page.items.mapNotNull { it.track?.toLibraryTrack() }
            _tracks.value = (_tracks.value + added).distinctBy { it.uri.toString() }
            _hasMoreTracks.value = page.next != null && _tracks.value.size < page.total
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "loadMoreTracks failed: ${e.message}")
        } finally {
            _isLoadingMore.value = false
        }
    }

    /** Load the next page of User Playlists. */
    suspend fun loadMorePlaylists(context: Context) {
        if (_isLoadingMorePlaylists.value || !_hasMorePlaylists.value) return
        appContext = context.applicationContext
        _isLoadingMorePlaylists.value = true
        try {
            val page = withValidToken(context) { auth ->
                SpotifyRetrofit.api.getPlaylists(auth, limit = PAGE_SIZE, offset = playlistNextOffset)
            }
            val added = page.items
                .filter { it.id.isNotBlank() }
                .map { it.toDomainPlaylist() }
            _playlists.value = (_playlists.value + added).distinctBy { it.id }
            playlistNextOffset += page.items.size
            _hasMorePlaylists.value = page.next != null && playlistNextOffset < page.total
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "loadMorePlaylists failed: ${e.message}")
        } finally {
            _isLoadingMorePlaylists.value = false
        }
    }

    /** Drill down into a Spotify playlist to view and play its tracks in-app. */
    suspend fun openPlaylist(context: Context, playlist: SpotifyPlaylist) {
        appContext = context.applicationContext
        _activePlaylist.value = playlist
        _playlistTracks.value = emptyList()
        _hasMorePlaylistTracks.value = false
        activePlaylistNextOffset = 0
        _isPlaylistLoading.value = true
        _errorMessage.value = null
        _playbackNotice.value = null
        try {
            val response = fetchPlaylistItemsPage(context, playlist.id, offset = 0)
            val mapped = response.items.mapNotNull { entry ->
                if (entry.isLocal) return@mapNotNull null
                entry.resolvedTrack?.takeUnless { it.isLocal }?.toLibraryTrack()
            }
            _playlistTracks.value = mapped
            activePlaylistNextOffset = response.items.size
            _hasMorePlaylistTracks.value = response.next != null && activePlaylistNextOffset < response.total
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            if (e.code() == 403) {
                _playbackNotice.value =
                    "Spotify restricts reading tracks for playlists you don't own or collaborate on. Tap Play to stream via Spotify Connect, or open it in Spotify."
            } else {
                _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
            }
        } catch (e: Exception) {
            Log.e(TAG, "openPlaylist failed for ${playlist.id}: ${e.message}")
            _errorMessage.value = "Failed to load tracks for ${playlist.name}."
        } finally {
            _isPlaylistLoading.value = false
        }
    }

    /** Load the next page of tracks for the currently open playlist. */
    suspend fun loadMorePlaylistTracks(context: Context) {
        val playlist = _activePlaylist.value ?: return
        if (_isLoadingMorePlaylistTracks.value || !_hasMorePlaylistTracks.value) return
        appContext = context.applicationContext
        _isLoadingMorePlaylistTracks.value = true
        try {
            val response = fetchPlaylistItemsPage(context, playlist.id, offset = activePlaylistNextOffset)
            val added = response.items.mapNotNull { entry ->
                if (entry.isLocal) return@mapNotNull null
                entry.resolvedTrack?.takeUnless { it.isLocal }?.toLibraryTrack()
            }
            _playlistTracks.value = (_playlistTracks.value + added).distinctBy { it.uri.toString() }
            activePlaylistNextOffset += response.items.size
            _hasMorePlaylistTracks.value = response.next != null && activePlaylistNextOffset < response.total
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "loadMorePlaylistTracks failed: ${e.message}")
        } finally {
            _isLoadingMorePlaylistTracks.value = false
        }
    }

    /**
     * Calls Spotify's Feb 2026 `/v1/playlists/{id}/items` endpoint first, and falls back
     * to `/v1/playlists/{id}/tracks` only if HTTP 404 is returned.
     */
    private suspend fun fetchPlaylistItemsPage(
        context: Context,
        playlistId: String,
        offset: Int
    ): SpotifyPaging<SpotifyPlaylistItemDto> {
        return try {
            withValidToken(context) { auth ->
                SpotifyRetrofit.api.getPlaylistItems(
                    auth = auth,
                    playlistId = playlistId,
                    limit = PAGE_SIZE,
                    offset = offset
                )
            }
        } catch (e: HttpException) {
            if (e.code() == 404) {
                Log.i(TAG, "/items returned 404 for playlist $playlistId — falling back to /tracks")
                withValidToken(context) { auth ->
                    SpotifyRetrofit.api.getPlaylistTracks(
                        auth = auth,
                        playlistId = playlistId,
                        limit = PAGE_SIZE,
                        offset = offset
                    )
                }
            } else {
                throw e
            }
        }
    }

    fun closePlaylist() {
        _activePlaylist.value = null
        _playlistTracks.value = emptyList()
        _hasMorePlaylistTracks.value = false
        activePlaylistNextOffset = 0
    }

    /** Search the Spotify catalog in-app (uses `limit = 10` per Feb 2026 Web API spec). */
    suspend fun search(context: Context, query: String) {
        appContext = context.applicationContext
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchResults.value = emptyList()
            return
        }
        _isSearching.value = true
        try {
            val response = withValidToken(context) { auth ->
                SpotifyRetrofit.api.searchTracks(auth, query = trimmed, limit = SEARCH_LIMIT)
            }
            _searchResults.value = response.tracks?.items?.mapNotNull { it.toLibraryTrack() } ?: emptyList()
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            _errorMessage.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "search failed: ${e.message}")
        } finally {
            _isSearching.value = false
        }
    }

    // ─── Spotify Connect Devices & Stay-In-App Playback ───────────────────────

    suspend fun refreshDevices(context: Context): List<SpotifyConnectDevice> {
        appContext = context.applicationContext
        return try {
            val res = withValidToken(context) { auth ->
                SpotifyRetrofit.api.getDevices(auth)
            }
            val list = res.devices.mapNotNull { it.toConnectDevice() }
            _devices.value = list
            if (_selectedDeviceId.value == null || list.none { it.id == _selectedDeviceId.value }) {
                _selectedDeviceId.value = list.firstOrNull { it.isActive }?.id ?: list.firstOrNull()?.id
            }
            list
        } catch (e: HttpException) {
            Log.w(TAG, "refreshDevices HTTP ${e.code()}")
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "refreshDevices failed: ${e.message}")
            emptyList()
        }
    }

    fun selectDevice(deviceId: String?) {
        _selectedDeviceId.value = deviceId
        _playbackNotice.value = null
    }

    /**
     * Plays a Spotify track (with surrounding queue) directly via Spotify Connect
     * without leaving Eqking. Audio routes through Spotify on the selected/active
     * device while Eqking remains in the foreground applying global DSP/EQ.
     */
    suspend fun playTrackInApp(
        context: Context,
        track: LibraryTrack,
        queueTracks: List<LibraryTrack> = _tracks.value
    ) {
        appContext = context.applicationContext
        _playbackNotice.value = null
        val trackUri = track.uri.toString()
        val uris = if (queueTracks.isNotEmpty()) {
            val startIdx = queueTracks.indexOfFirst { it.uri.toString() == trackUri }.coerceAtLeast(0)
            // Keep up to 50 URIs in the Connect queue starting from the tapped track
            queueTracks.drop(startIdx).take(50).map { it.uri.toString() }
        } else {
            listOf(trackUri)
        }

        val request = SpotifyPlayRequest(uris = uris, positionMs = 0L)
        executeConnectPlay(
            context = context,
            request = request,
            previewTrack = track,
            queueTracks = queueTracks,
            fallbackUri = trackUri
        )
    }

    /** Plays an entire Spotify playlist directly via Spotify Connect without leaving Eqking. */
    suspend fun playPlaylistInApp(context: Context, playlist: SpotifyPlaylist) {
        appContext = context.applicationContext
        _playbackNotice.value = null
        val contextUri = "spotify:playlist:${playlist.id}"
        val request = SpotifyPlayRequest(
            contextUri = contextUri,
            offset = SpotifyPlayOffset(position = 0),
            positionMs = 0L
        )
        executeConnectPlay(
            context = context,
            request = request,
            previewTrack = _playlistTracks.value.firstOrNull(),
            queueTracks = _playlistTracks.value,
            fallbackUri = contextUri
        )
    }

    private suspend fun executeConnectPlay(
        context: Context,
        request: SpotifyPlayRequest,
        previewTrack: LibraryTrack?,
        queueTracks: List<LibraryTrack>,
        fallbackUri: String
    ) {
        try {
            var deviceId = _selectedDeviceId.value
            if (deviceId == null) {
                val refreshed = refreshDevices(context)
                deviceId = refreshed.firstOrNull { it.isActive }?.id ?: refreshed.firstOrNull()?.id
            }

            val response = withValidToken(context) { auth ->
                SpotifyRetrofit.api.startPlayback(auth, deviceId = deviceId, body = request)
            }

            if (response.isSuccessful) {
                MediaPlaybackState.activateStreamingDelegate(this)
                if (previewTrack != null) {
                    val art = loadArtworkBitmap(albumArtCache[previewTrack.albumId])
                    val idx = queueTracks.indexOfFirst { it.uri == previewTrack.uri }.coerceAtLeast(0)
                    MediaPlaybackState.updateFromLocalPlayer(
                        isPlaying = true,
                        title = previewTrack.title,
                        artist = previewTrack.artist,
                        album = previewTrack.album,
                        positionMs = 0L,
                        durationMs = previewTrack.durationMs,
                        canSkipNext = true,
                        canSkipPrevious = true,
                        playlist = queueTracks.map { PlaylistItem(it.title, it.artist) },
                        currentPlaylistIndex = idx,
                        albumArtBitmap = art,
                        sourceApp = "Spotify",
                        clearAlbumArt = art == null
                    )
                }
                // Sync authoritative Connect playback state after a brief settle delay
                scope.launch {
                    delay(700)
                    syncConnectPlaybackState(context)
                }
            } else {
                val detail = parseSpotifyApiErrorMessage(response.errorBody()?.string())
                when (response.code()) {
                    404 -> {
                        _playbackNotice.value =
                            "No active Spotify device found. Open Spotify briefly to wake Spotify Connect, or tap Open App."
                    }
                    403 -> {
                        _playbackNotice.value =
                            "In-app Spotify Connect control requires Spotify Premium (or re-sign in to grant playback scopes)."
                    }
                    else -> {
                        _playbackNotice.value = detail
                            ?.let { "Spotify Connect error (HTTP ${response.code()}): $it" }
                            ?: "Spotify Connect returned HTTP ${response.code()}."
                    }
                }
                Log.w(TAG, "Spotify Connect play returned HTTP ${response.code()} ($detail) for $fallbackUri")
            }
        } catch (e: HttpException) {
            val detail = parseSpotifyApiErrorMessage(e.response()?.errorBody()?.string())
            _playbackNotice.value = describeSpotifyHttpError(e.code(), detail)
        } catch (e: Exception) {
            Log.e(TAG, "executeConnectPlay failed: ${e.message}")
            _playbackNotice.value = "Could not reach Spotify Connect. Check your connection."
        }
    }

    /** Fallback deep-link helper when the user explicitly wants to wake/open the Spotify app. */
    fun openExternalUri(context: Context, spotifyUri: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, spotifyUri.toUri()))
        } catch (_: Exception) {
            val webUrl = when {
                spotifyUri.startsWith("spotify:track:") ->
                    "https://open.spotify.com/track/${spotifyUri.removePrefix("spotify:track:")}"
                spotifyUri.startsWith("spotify:playlist:") ->
                    "https://open.spotify.com/playlist/${spotifyUri.removePrefix("spotify:playlist:")}"
                else -> "https://open.spotify.com"
            }
            context.startActivity(Intent(Intent.ACTION_VIEW, webUrl.toUri()))
        }
    }

    private suspend fun syncConnectPlaybackState(context: Context) {
        try {
            val resp = withValidToken(context) { auth ->
                SpotifyRetrofit.api.getPlaybackState(auth)
            }
            val state = resp.body() ?: return
            val item = state.item ?: return
            val track = item.toLibraryTrack() ?: return
            val art = loadArtworkBitmap(albumArtCache[track.albumId])
            MediaPlaybackState.updateFromLocalPlayer(
                isPlaying = state.isPlaying,
                title = track.title,
                artist = track.artist,
                album = track.album,
                positionMs = state.progressMs,
                durationMs = track.durationMs,
                canSkipNext = true,
                canSkipPrevious = true,
                albumArtBitmap = art,
                sourceApp = "Spotify"
            )
        } catch (e: Exception) {
            Log.w(TAG, "syncConnectPlaybackState skipped: ${e.message}")
        }
    }

    // ─── StreamingTransportDelegate Implementation ────────────────────────────

    override fun play() {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                val res = withValidToken(ctx) { auth ->
                    SpotifyRetrofit.api.startPlayback(auth, deviceId = _selectedDeviceId.value, body = null)
                }
                if (res.isSuccessful) {
                    delay(400)
                    syncConnectPlaybackState(ctx)
                }
            }
        }
    }

    override fun pause() {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                val res = withValidToken(ctx) { auth ->
                    SpotifyRetrofit.api.pausePlayback(auth, deviceId = _selectedDeviceId.value)
                }
                if (res.isSuccessful) {
                    delay(300)
                    syncConnectPlaybackState(ctx)
                }
            }
        }
    }

    override fun skipNext() {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                val res = withValidToken(ctx) { auth ->
                    SpotifyRetrofit.api.skipToNext(auth, deviceId = _selectedDeviceId.value)
                }
                if (res.isSuccessful) {
                    delay(600)
                    syncConnectPlaybackState(ctx)
                }
            }
        }
    }

    override fun skipPrevious() {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                val res = withValidToken(ctx) { auth ->
                    SpotifyRetrofit.api.skipToPrevious(auth, deviceId = _selectedDeviceId.value)
                }
                if (res.isSuccessful) {
                    delay(600)
                    syncConnectPlaybackState(ctx)
                }
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                withValidToken(ctx) { auth ->
                    SpotifyRetrofit.api.seekToPosition(
                        auth = auth,
                        positionMs = positionMs.coerceAtLeast(0L),
                        deviceId = _selectedDeviceId.value
                    )
                }
            }
        }
    }

    override fun onDeactivated() {
        pause()
    }

    // ─── Token & Helper Internals ─────────────────────────────────────────────

    private suspend fun <T> withValidToken(
        context: Context,
        isRetry: Boolean = false,
        block: suspend (bearerAuth: String) -> T
    ): T {
        val token = StreamingAuthState.spotifyAccessToken.value
        if (token.isEmpty()) throw IllegalStateException("Spotify not authenticated")
        return try {
            block("Bearer $token")
        } catch (e: HttpException) {
            if (e.code() == 401 && !isRetry) {
                val refreshed = tryRefreshToken(context)
                if (refreshed != null) {
                    return block("Bearer $refreshed")
                }
                StreamingAuthState.setSpotifyConnected(context, false)
                StreamingAuthState.clearSpotifyToken(context)
            }
            throw e
        }
    }

    private suspend fun tryRefreshToken(context: Context): String? {
        val refreshToken = StreamingAuthState.spotifyRefreshToken.value
        if (refreshToken.isEmpty()) {
            Log.w(TAG, "No refresh token stored — cannot refresh")
            return null
        }
        return try {
            val httpResponse = SpotifyRetrofit.auth.refreshToken(
                grantType    = "refresh_token",
                refreshToken = refreshToken,
                clientId     = SpotifyManager.resolvedClientId()
            )
            if (!httpResponse.isSuccessful) {
                val raw = httpResponse.errorBody()?.string()
                Log.e(TAG, "Refresh token HTTP ${httpResponse.code()}: ${parseTokenError(raw) ?: raw}")
                return null
            }
            val response = httpResponse.body()
            if (response == null || response.error != null || response.accessToken.isEmpty()) {
                Log.e(TAG, "Refresh token error: ${response?.errorDescription ?: response?.error}")
                null
            } else {
                val newRefresh = response.refreshToken ?: refreshToken
                StreamingAuthState.setSpotifyToken(context, response.accessToken, newRefresh)
                response.accessToken
            }
        } catch (e: Exception) {
            Log.e(TAG, "tryRefreshToken failed: ${e.message}")
            null
        }
    }

    private fun reportThrowableError(t: Throwable, fallback: String) {
        if (t is HttpException) {
            val detail = parseSpotifyApiErrorMessage(t.response()?.errorBody()?.string())
            Log.e(TAG, "Spotify HTTP ${t.code()}: ${detail ?: t.message()}")
            _errorMessage.value = describeSpotifyHttpError(t.code(), detail)
        } else {
            Log.e(TAG, "Spotify request failed: ${t.message}")
            _errorMessage.value = fallback
        }
    }

    private fun SpotifyPlaylistDto.toDomainPlaylist(): SpotifyPlaylist = SpotifyPlaylist(
        id         = id,
        name       = name.ifBlank { "Untitled Playlist" },
        coverUrl   = images?.firstOrNull()?.url?.takeIf { it.isNotBlank() },
        trackCount = resolvedTrackCount,
        ownerName  = owner?.displayName?.takeIf { it.isNotBlank() } ?: owner?.id?.takeIf { it.isNotBlank() }
    )

    private fun SpotifyTrackDto.toLibraryTrack(): LibraryTrack? {
        val trackId = id?.takeIf { it.isNotBlank() } ?: return null
        if (isLocal || name.isBlank()) return null
        val safeAlbum = album
        val albumKey = (safeAlbum?.id ?: trackId).hashCode().toLong()
        safeAlbum?.images?.firstOrNull()?.url?.takeIf { it.isNotBlank() }?.let {
            albumArtCache[albumKey] = it
        }
        return LibraryTrack(
            id         = trackId.hashCode().toLong(),
            title      = name,
            artist     = artists?.joinToString(", ") { it.name }?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
            albumId    = albumKey,
            album      = safeAlbum?.name.orEmpty(),
            uri        = spotifyUri.ifEmpty { "spotify:track:$trackId" }.toUri(),
            durationMs = durationMs
        )
    }

    private fun SpotifyDeviceDto.toConnectDevice(): SpotifyConnectDevice? {
        val deviceId = id?.takeIf { it.isNotBlank() } ?: return null
        if (isRestricted) return null
        return SpotifyConnectDevice(
            id = deviceId,
            name = name.ifBlank { type.ifBlank { "Spotify Device" } },
            type = type,
            isActive = isActive
        )
    }

    internal fun parseTokenError(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val parsed = SpotifyRetrofit.gson.fromJson(rawJson, SpotifyTokenResponse::class.java)
            parsed?.errorDescription?.takeIf { it.isNotBlank() } ?: parsed?.error?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    internal fun parseSpotifyApiErrorMessage(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        val jsonMessage = runCatching {
            val envelope = SpotifyRetrofit.gson.fromJson(rawJson, SpotifyErrorEnvelope::class.java)
            envelope?.error?.message?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: parseTokenError(rawJson)
        if (!jsonMessage.isNullOrBlank()) return jsonMessage
        // Spotify Development Mode 403 errors often return plain text (not JSON), e.g.
        // "User not registered in the Developer Dashboard" or Premium owner requirement.
        val plain = rawJson.trim().replace(Regex("\\s+"), " ")
        return plain.takeIf { it.isNotBlank() && !it.startsWith("<") && !it.startsWith("{") }
            ?.take(220)
    }

    internal fun describeSpotifyHttpError(code: Int, serverMessage: String? = null): String {
        val suffix = serverMessage?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return when (code) {
            400 -> "Spotify rejected the request (HTTP 400)$suffix. Verify your Client ID and Redirect URI in Spotify settings."
            401 -> "Spotify session expired. Please sign in again."
            403 -> "Spotify denied access (HTTP 403)$suffix. In Development Mode, make sure your email is added under User Management in Spotify Developer Dashboard and the app owner has Spotify Premium—or enter your own Client ID in Settings."
            404 -> "No active Spotify Connect device found. Open Spotify once on this phone or speaker."
            429 -> "Spotify rate limit reached. Please wait a moment and retry."
            else -> "Spotify API error (HTTP $code)$suffix."
        }
    }

    private suspend fun loadArtworkBitmap(url: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            conn.inputStream.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }

    fun clear() {
        MediaPlaybackState.clearStreamingDelegate(this)
        _userDisplayName.value         = null
        _tracks.value                  = emptyList()
        _playlists.value               = emptyList()
        _activePlaylist.value          = null
        _playlistTracks.value          = emptyList()
        _searchResults.value           = emptyList()
        _devices.value                 = emptyList()
        _selectedDeviceId.value        = null
        _hasMoreTracks.value           = false
        _hasMorePlaylists.value        = false
        _hasMorePlaylistTracks.value   = false
        playlistNextOffset             = 0
        activePlaylistNextOffset       = 0
        _errorMessage.value            = null
        _playbackNotice.value          = null
        albumArtCache.clear()
    }
}

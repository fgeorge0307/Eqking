package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.network.TidalJsonApiParser
import com.geofelixprimesolution.eqking.network.TidalPlaylistModel
import com.geofelixprimesolution.eqking.network.TidalRetrofit
import com.geofelixprimesolution.eqking.network.TidalTrackModel
import com.geofelixprimesolution.eqking.network.TidalUserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import retrofit2.HttpException

/**
 * Repository for TIDAL Open API v2 (JSON:API) user library, playlists, and catalog search,
 * paired with [TidalPlayerController] for native in-app Media3 streaming inside Eqking.
 */
object TidalRepository {

    private const val TAG = "TidalRepository"
    private const val BATCH_SIZE = 20

    private val _userProfile = MutableStateFlow<TidalUserProfile?>(null)
    val userProfile: StateFlow<TidalUserProfile?> = _userProfile

    private val _tracks = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val tracks: StateFlow<List<LibraryTrack>> = _tracks

    private val _playlists = MutableStateFlow<List<TidalPlaylistModel>>(emptyList())
    val playlists: StateFlow<List<TidalPlaylistModel>> = _playlists

    private val _activePlaylist = MutableStateFlow<TidalPlaylistModel?>(null)
    val activePlaylist: StateFlow<TidalPlaylistModel?> = _activePlaylist

    private val _playlistTracks = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val playlistTracks: StateFlow<List<LibraryTrack>> = _playlistTracks

    private val _searchResults = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val searchResults: StateFlow<List<LibraryTrack>> = _searchResults

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore

    private val _isPlaylistLoading = MutableStateFlow(false)
    val isPlaylistLoading: StateFlow<Boolean> = _isPlaylistLoading

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching

    private val _hasMoreTracks = MutableStateFlow(false)
    val hasMoreTracks: StateFlow<Boolean> = _hasMoreTracks

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private var nextTracksCursor: String? = null

    /** Album art URLs keyed by LibraryTrack.albumId */
    val albumArtCache = HashMap<Long, String>()

    fun clearError() {
        _errorMessage.value = null
    }

    /** Finalizes TIDAL OAuth 2.1 PKCE redirect and immediately syncs the user's TIDAL library. */
    suspend fun finalizeLoginAndLoad(context: Context, loginResponseQuery: String) {
        _isLoading.value = true
        _errorMessage.value = null
        val loginResult = TidalManager.finalizeLogin(context, loginResponseQuery)
        if (loginResult.isFailure) {
            _isLoading.value = false
            _errorMessage.value = loginResult.exceptionOrNull()?.message
                ?: "TIDAL login failed. Verify your TIDAL Client ID and redirect URI (eqking://tidal-callback)."
            return
        }
        loadLibrary(context)
    }

    /** Loads the authenticated user's profile, Liked Tracks (first page), and Saved Playlists. */
    suspend fun loadLibrary(context: Context) {
        if (!TidalManager.isConfigured()) {
            _errorMessage.value = "Add your TIDAL Developer Client ID in Settings to connect."
            return
        }
        val token = TidalManager.getValidAccessToken(context)
        if (token.isNullOrBlank()) {
            StreamingAuthState.setTidalConnected(context, false)
            _errorMessage.value = "TIDAL session expired. Please sign in again."
            return
        }

        _isLoading.value = true
        _errorMessage.value = null
        val auth = "Bearer $token"

        try {
            val userJson = TidalRetrofit.api.getCurrentUser(auth)
            val profile = TidalJsonApiParser.parseCurrentUser(userJson)
                ?: throw IllegalStateException("Could not resolve TIDAL user profile.")
            _userProfile.value = profile

            // ── Saved / Collection Tracks ─────────────────────────────────────
            val tracksRel = TidalRetrofit.api.getUserCollectionTracks(
                auth = auth,
                userId = profile.id,
                countryCode = profile.countryCode
            )
            val page = TidalJsonApiParser.parseRelationshipIds(tracksRel, expectedType = "tracks")
            nextTracksCursor = page.nextCursor
            _hasMoreTracks.value = !nextTracksCursor.isNullOrBlank()

            albumArtCache.clear()
            val hydratedTracks = hydrateTracksByIds(auth, profile.countryCode, page.ids)
            _tracks.value = hydratedTracks

            // ── Saved / Collection Playlists ──────────────────────────────────
            runCatching {
                val playlistsJson = TidalRetrofit.api.getUserCollectionPlaylists(
                    auth = auth,
                    userId = profile.id,
                    countryCode = profile.countryCode
                )
                _playlists.value = TidalJsonApiParser.parsePlaylists(playlistsJson)
            }.onFailure { err ->
                Log.w(TAG, "Playlists fetch failed: ${err.message}")
            }
        } catch (e: HttpException) {
            Log.e(TAG, "loadLibrary HTTP ${e.code()}: ${e.message()}")
            _errorMessage.value = describeTidalHttpError(e.code())
            if (e.code() == 401) {
                StreamingAuthState.setTidalConnected(context, false)
            }
        } catch (e: Exception) {
            Log.e(TAG, "loadLibrary failed: ${e.message}")
            _errorMessage.value = "Unable to sync TIDAL library. Check your connection and retry."
        } finally {
            _isLoading.value = false
        }
    }

    /** Loads the next cursor page of Liked Tracks from TIDAL. */
    suspend fun loadMoreTracks(context: Context) {
        val cursor = nextTracksCursor ?: return
        val profile = _userProfile.value ?: return
        if (_isLoadingMore.value) return
        val token = TidalManager.getValidAccessToken(context) ?: return

        _isLoadingMore.value = true
        try {
            val auth = "Bearer $token"
            val tracksRel = TidalRetrofit.api.getUserCollectionTracks(
                auth = auth,
                userId = profile.id,
                countryCode = profile.countryCode,
                cursor = cursor
            )
            val page = TidalJsonApiParser.parseRelationshipIds(tracksRel, expectedType = "tracks")
            nextTracksCursor = page.nextCursor
            _hasMoreTracks.value = !nextTracksCursor.isNullOrBlank()

            val more = hydrateTracksByIds(auth, profile.countryCode, page.ids)
            _tracks.value = (_tracks.value + more).distinctBy { it.uri.toString() }
        } catch (e: HttpException) {
            _errorMessage.value = describeTidalHttpError(e.code())
        } catch (e: Exception) {
            Log.e(TAG, "loadMoreTracks failed: ${e.message}")
        } finally {
            _isLoadingMore.value = false
        }
    }

    /** Drills down into a TIDAL playlist to browse and stream its tracks in-app. */
    suspend fun openPlaylist(context: Context, playlist: TidalPlaylistModel) {
        val profile = _userProfile.value
        val country = profile?.countryCode ?: "US"
        val token = TidalManager.getValidAccessToken(context) ?: return

        _activePlaylist.value = playlist
        _playlistTracks.value = emptyList()
        _isPlaylistLoading.value = true
        _errorMessage.value = null
        try {
            val auth = "Bearer $token"
            val itemsJson = TidalRetrofit.api.getPlaylistItems(
                auth = auth,
                playlistId = playlist.id,
                countryCode = country
            )
            val page = TidalJsonApiParser.parseRelationshipIds(itemsJson, expectedType = "tracks")
            _playlistTracks.value = hydrateTracksByIds(auth, country, page.ids)
        } catch (e: HttpException) {
            _errorMessage.value = describeTidalHttpError(e.code())
        } catch (e: Exception) {
            _errorMessage.value = "Failed to load tracks for ${playlist.name}."
        } finally {
            _isPlaylistLoading.value = false
        }
    }

    fun closePlaylist() {
        _activePlaylist.value = null
        _playlistTracks.value = emptyList()
    }

    /** Searches the TIDAL catalog in-app. */
    suspend fun search(context: Context, query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchResults.value = emptyList()
            return
        }
        val token = TidalManager.getValidAccessToken(context) ?: return
        val country = _userProfile.value?.countryCode ?: "US"
        _isSearching.value = true
        try {
            val json = TidalRetrofit.api.searchCatalog(
                auth = "Bearer $token",
                query = trimmed,
                countryCode = country
            )
            val parsed = TidalJsonApiParser.parseTracks(json)
            _searchResults.value = parsed.map { it.toLibraryTrack() }
        } catch (e: HttpException) {
            _errorMessage.value = describeTidalHttpError(e.code())
        } catch (e: Exception) {
            Log.e(TAG, "search failed: ${e.message}")
        } finally {
            _isSearching.value = false
        }
    }

    /** Plays a TIDAL track natively inside Eqking using the official TIDAL Media3 Player SDK. */
    fun playTrackInApp(
        context: Context,
        track: LibraryTrack,
        queueTracks: List<LibraryTrack> = _tracks.value
    ) {
        TidalPlayerController.playTrack(context, track, queueTracks)
    }

    suspend fun disconnect(context: Context) {
        TidalPlayerController.stopAndClear()
        TidalManager.logout(context)
        clear()
    }

    fun clear() {
        _userProfile.value    = null
        _tracks.value         = emptyList()
        _playlists.value      = emptyList()
        _activePlaylist.value = null
        _playlistTracks.value = emptyList()
        _searchResults.value  = emptyList()
        _hasMoreTracks.value  = false
        _errorMessage.value   = null
        nextTracksCursor      = null
        albumArtCache.clear()
    }

    private suspend fun hydrateTracksByIds(
        auth: String,
        countryCode: String,
        ids: List<String>
    ): List<LibraryTrack> {
        if (ids.isEmpty()) return emptyList()
        val hydrated = mutableListOf<LibraryTrack>()
        for (chunk in ids.distinct().chunked(BATCH_SIZE)) {
            val json = TidalRetrofit.api.getTracksByIds(
                auth = auth,
                countryCode = countryCode,
                ids = chunk
            )
            val models = TidalJsonApiParser.parseTracks(json)
            val byId = models.associateBy { it.id }
            for (id in chunk) {
                byId[id]?.toLibraryTrack()?.let { hydrated.add(it) }
            }
        }
        return hydrated
    }

    private fun TidalTrackModel.toLibraryTrack(): LibraryTrack {
        val albumKey = "tidal_album:$albumId".hashCode().toLong()
        coverUrl?.takeIf { it.isNotBlank() }?.let { albumArtCache[albumKey] = it }
        return LibraryTrack(
            id         = "tidal_track:$id".hashCode().toLong(),
            title      = title,
            artist     = artist,
            albumId    = albumKey,
            album      = album,
            uri        = "tidal:track:$id".toUri(),
            durationMs = durationMs
        )
    }

    internal fun describeTidalHttpError(code: Int): String = when (code) {
        401 -> "TIDAL session expired. Please sign in again."
        403 -> "TIDAL denied access (HTTP 403). Verify your TIDAL Developer app scopes (collection.read, playlists.read, playback)."
        429 -> "TIDAL rate limit reached. Please wait a moment and retry."
        else -> "TIDAL API error (HTTP $code)."
    }
}

package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.net.Uri
import android.util.Log
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.network.SpotifyRetrofit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import retrofit2.HttpException

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int
)

object SpotifyRepository {

    private val _tracks = MutableStateFlow<List<LibraryTrack>>(emptyList())
    val tracks: StateFlow<List<LibraryTrack>> = _tracks

    private val _playlists = MutableStateFlow<List<SpotifyPlaylist>>(emptyList())
    val playlists: StateFlow<List<SpotifyPlaylist>> = _playlists

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    /** Album art URLs keyed by the LibraryTrack.albumId (= album.id.hashCode().toLong()) */
    val albumArtCache = HashMap<Long, String>()

    // ─── Public API ───────────────────────────────────────────────────────────

    /**
     * Exchange the OAuth auth code for an access token (PKCE), persist it,
     * then immediately load the user's library.
     */
    suspend fun exchangeTokenAndLoad(context: Context, authCode: String) {
        try {
            val codeVerifier = SpotifyManager.getCodeVerifier(context)
            if (codeVerifier.isEmpty()) {
                Log.e(TAG, "PKCE code verifier missing — cannot exchange token")
                // Try to load with any stored token
                val stored = StreamingAuthState.spotifyAccessToken.value
                if (stored.isNotEmpty()) loadLibrary(context, stored)
                return
            }
            val response = SpotifyRetrofit.auth.exchangeCode(
                grantType    = "authorization_code",
                code         = authCode,
                redirectUri  = SpotifyManager.REDIRECT_URI,
                clientId     = SpotifyManager.CLIENT_ID,
                codeVerifier = codeVerifier
            )
            if (response.error != null || response.accessToken.isEmpty()) {
                Log.e(TAG, "Token exchange error: ${response.error}")
                return
            }
            StreamingAuthState.setSpotifyToken(context, response.accessToken, response.refreshToken)
            StreamingAuthState.setSpotifyConnected(context, true)
            loadLibrary(context, response.accessToken)
        } catch (e: Exception) {
            Log.e(TAG, "exchangeTokenAndLoad failed: ${e.message}")
            // Try stored token as fallback
            val stored = StreamingAuthState.spotifyAccessToken.value
            if (stored.isNotEmpty()) loadLibrary(context, stored)
        }
    }

    /** Load saved tracks + playlists using an existing access token.
     *  On 401, automatically tries to refresh the token once before giving up.
     */
    suspend fun loadLibrary(context: Context, token: String, isRetry: Boolean = false) {
        if (token.isEmpty()) return
        _isLoading.value = true
        val auth = "Bearer $token"
        try {
            // ── Liked Songs ───────────────────────────────────────────────────
            val savedResponse = SpotifyRetrofit.api.getSavedTracks(auth, limit = 50)
            albumArtCache.clear()
            _tracks.value = savedResponse.items.mapNotNull { item ->
                val t = item.track
                if (t.id.isEmpty()) null
                else {
                    val albumKey = t.album.id.hashCode().toLong()
                    t.album.images.firstOrNull()?.url?.let { albumArtCache[albumKey] = it }
                    LibraryTrack(
                        id        = t.id.hashCode().toLong(),
                        title     = t.name,
                        artist    = t.artists.joinToString(", ") { it.name },
                        albumId   = albumKey,
                        album     = t.album.name,
                        uri       = Uri.parse(t.spotifyUri.ifEmpty { "spotify:track:${t.id}" }),
                        durationMs = t.durationMs
                    )
                }
            }

            // ── Playlists ─────────────────────────────────────────────────────
            val playlistsResponse = SpotifyRetrofit.api.getPlaylists(auth, limit = 50)
            _playlists.value = playlistsResponse.items.map { pl ->
                SpotifyPlaylist(
                    id         = pl.id,
                    name       = pl.name,
                    coverUrl   = pl.images.firstOrNull()?.url,
                    trackCount = pl.tracks.total
                )
            }
        } catch (e: HttpException) {
            Log.e(TAG, "loadLibrary HTTP ${e.code()}: ${e.message()}")
            if (e.code() == 401 && !isRetry) {
                // Token expired — try to refresh once
                val newToken = tryRefreshToken(context)
                if (newToken != null) {
                    _isLoading.value = false
                    loadLibrary(context, newToken, isRetry = true)
                    return
                }
                // Refresh failed — force re-auth
                StreamingAuthState.setSpotifyConnected(context, false)
                StreamingAuthState.clearSpotifyToken(context)
            } else if (e.code() == 401) {
                // Second 401 even after refresh — clear everything
                StreamingAuthState.setSpotifyConnected(context, false)
                StreamingAuthState.clearSpotifyToken(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "loadLibrary failed: ${e.message}")
        } finally {
            _isLoading.value = false
        }
    }

    /**
     * Try to obtain a new access token using the stored refresh token.
     * Returns the new access token on success, null on failure.
     */
    private suspend fun tryRefreshToken(context: Context): String? {
        val refreshToken = StreamingAuthState.spotifyRefreshToken.value
        if (refreshToken.isEmpty()) {
            Log.w(TAG, "No refresh token stored — cannot refresh")
            return null
        }
        return try {
            val response = SpotifyRetrofit.auth.refreshToken(
                grantType    = "refresh_token",
                refreshToken = refreshToken,
                clientId     = SpotifyManager.CLIENT_ID
            )
            if (response.error != null || response.accessToken.isEmpty()) {
                Log.e(TAG, "Refresh token error: ${response.error}")
                null
            } else {
                Log.d(TAG, "Token refreshed successfully")
                // Spotify may rotate the refresh token
                val newRefresh = response.refreshToken ?: refreshToken
                StreamingAuthState.setSpotifyToken(context, response.accessToken, newRefresh)
                response.accessToken
            }
        } catch (e: Exception) {
            Log.e(TAG, "tryRefreshToken failed: ${e.message}")
            null
        }
    }

    fun clear() {
        _tracks.value    = emptyList()
        _playlists.value = emptyList()
        albumArtCache.clear()
    }

    private const val TAG = "SpotifyRepository"
}

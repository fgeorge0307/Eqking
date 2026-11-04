package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Singleton that holds streaming-service connection state backed by SharedPreferences.
 * Survives navigation changes and app restarts. Call [init] once from Application/MainActivity.
 */
object StreamingAuthState {

    private const val PREFS_NAME = "streaming_auth"
    private const val KEY_SPOTIFY         = "spotify_connected"
    private const val KEY_SPOTIFY_TOKEN   = "spotify_access_token"
    private const val KEY_SPOTIFY_REFRESH = "spotify_refresh_token"
    private const val KEY_TIDAL           = "tidal_connected"
    private const val KEY_DEEZER          = "deezer_connected"

    private val _isSpotifyConnected = MutableStateFlow(false)
    val isSpotifyConnected: StateFlow<Boolean> = _isSpotifyConnected

    private val _spotifyAccessToken = MutableStateFlow("")
    val spotifyAccessToken: StateFlow<String> = _spotifyAccessToken

    private val _spotifyRefreshToken = MutableStateFlow("")
    val spotifyRefreshToken: StateFlow<String> = _spotifyRefreshToken

    private val _isTidalConnected = MutableStateFlow(false)
    val isTidalConnected: StateFlow<Boolean> = _isTidalConnected

    private val _isDeezerConnected = MutableStateFlow(false)
    val isDeezerConnected: StateFlow<Boolean> = _isDeezerConnected

    /** Load persisted state. Call once in MainActivity.onCreate before setContent. */
    fun init(context: Context) {
        val prefs        = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val spotifyToken = prefs.getString(KEY_SPOTIFY_TOKEN, "") ?: ""
        val wasConnected = prefs.getBoolean(KEY_SPOTIFY, false)

        // Guard: if the app was previously marked connected without a real
        // OAuth token (left by the old simulated-auth dialog), clear that
        // stale flag so the user is shown the disconnected chip and prompted
        // to go through the real PKCE flow.
        if (wasConnected && spotifyToken.isEmpty()) {
            prefs.edit().putBoolean(KEY_SPOTIFY, false).apply()
            _isSpotifyConnected.value = false
        } else {
            _isSpotifyConnected.value = wasConnected
        }
        _spotifyAccessToken.value  = spotifyToken
        _spotifyRefreshToken.value = prefs.getString(KEY_SPOTIFY_REFRESH, "") ?: ""
        _isTidalConnected.value    = prefs.getBoolean(KEY_TIDAL,  false)
        _isDeezerConnected.value   = prefs.getBoolean(KEY_DEEZER, false)
    }

    fun setSpotifyConnected(context: Context, connected: Boolean) {
        _isSpotifyConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SPOTIFY, connected).apply()
    }

    fun setSpotifyToken(context: Context, accessToken: String, refreshToken: String? = null) {
        _spotifyAccessToken.value = accessToken
        if (refreshToken != null) _spotifyRefreshToken.value = refreshToken
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_SPOTIFY_TOKEN, accessToken)
            .apply {
                if (refreshToken != null) putString(KEY_SPOTIFY_REFRESH, refreshToken)
            }
            .apply()
    }

    fun clearSpotifyToken(context: Context) {
        _spotifyAccessToken.value  = ""
        _spotifyRefreshToken.value = ""
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_SPOTIFY_TOKEN)
            .remove(KEY_SPOTIFY_REFRESH)
            .apply()
    }

    fun setTidalConnected(context: Context, connected: Boolean) {
        _isTidalConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TIDAL, connected).apply()
    }

    fun setDeezerConnected(context: Context, connected: Boolean) {
        _isDeezerConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DEEZER, connected).apply()
    }
}


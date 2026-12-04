package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import androidx.core.content.edit
import com.geofelixprimesolution.eqking.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Singleton that holds streaming-service connection state and optional custom API client IDs
 * backed by SharedPreferences. Survives navigation changes and app restarts.
 * Call [init] once from Application/MainActivity.
 */
object StreamingAuthState {

    private const val PREFS_NAME = "streaming_auth"
    private const val KEY_SPOTIFY           = "spotify_connected"
    private const val KEY_SPOTIFY_TOKEN     = "spotify_access_token"
    private const val KEY_SPOTIFY_REFRESH   = "spotify_refresh_token"
    private const val KEY_SPOTIFY_CLIENT_ID = "spotify_custom_client_id"
    private const val KEY_SPOTIFY_REDIRECT_URI = "spotify_custom_redirect_uri"
    private const val KEY_TIDAL             = "tidal_connected"
    private const val KEY_TIDAL_CLIENT_ID   = "tidal_custom_client_id"
    private const val KEY_DEEZER            = "deezer_connected"

    private val _isSpotifyConnected = MutableStateFlow(false)
    val isSpotifyConnected: StateFlow<Boolean> = _isSpotifyConnected

    private val _spotifyAccessToken = MutableStateFlow("")
    val spotifyAccessToken: StateFlow<String> = _spotifyAccessToken

    private val _spotifyRefreshToken = MutableStateFlow("")
    val spotifyRefreshToken: StateFlow<String> = _spotifyRefreshToken

    private val _customSpotifyClientId = MutableStateFlow("")
    val customSpotifyClientId: StateFlow<String> = _customSpotifyClientId

    private val _customSpotifyRedirectUri = MutableStateFlow("")
    val customSpotifyRedirectUri: StateFlow<String> = _customSpotifyRedirectUri

    private val _isTidalConnected = MutableStateFlow(false)
    val isTidalConnected: StateFlow<Boolean> = _isTidalConnected

    private val _customTidalClientId = MutableStateFlow("")
    val customTidalClientId: StateFlow<String> = _customTidalClientId

    private val _isDeezerConnected = MutableStateFlow(false)
    val isDeezerConnected: StateFlow<Boolean> = _isDeezerConnected

    /** Load persisted state. Call once in MainActivity.onCreate before setContent. */
    fun init(context: Context) {
        val prefs        = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val spotifyToken = prefs.getString(KEY_SPOTIFY_TOKEN, "") ?: ""
        val wasConnected = prefs.getBoolean(KEY_SPOTIFY, false)

        if (wasConnected && spotifyToken.isEmpty()) {
            prefs.edit { putBoolean(KEY_SPOTIFY, false) }
            _isSpotifyConnected.value = false
        } else {
            _isSpotifyConnected.value = wasConnected
        }
        _spotifyAccessToken.value    = spotifyToken
        _spotifyRefreshToken.value   = prefs.getString(KEY_SPOTIFY_REFRESH, "") ?: ""
        _customSpotifyClientId.value = prefs.getString(KEY_SPOTIFY_CLIENT_ID, "")?.trim() ?: ""
        _customSpotifyRedirectUri.value = prefs.getString(KEY_SPOTIFY_REDIRECT_URI, "")?.trim() ?: ""
        _customTidalClientId.value   = prefs.getString(KEY_TIDAL_CLIENT_ID, "")?.trim() ?: ""
        _isTidalConnected.value      = prefs.getBoolean(KEY_TIDAL, false)
        _isDeezerConnected.value     = prefs.getBoolean(KEY_DEEZER, false)
    }

    /** Effective Spotify Client ID: user override in Settings > local.properties BuildConfig. */
    fun effectiveSpotifyClientId(): String =
        _customSpotifyClientId.value.ifBlank { BuildConfig.SPOTIFY_CLIENT_ID }.trim()

    /** Effective Spotify Redirect URI: optional user override > default HTTPS redirect URI. */
    fun effectiveSpotifyRedirectUri(defaultUri: String): String =
        _customSpotifyRedirectUri.value.ifBlank { defaultUri }.trim()

    /** Effective TIDAL Client ID: user override in Settings > local.properties BuildConfig. */
    fun effectiveTidalClientId(): String =
        _customTidalClientId.value.ifBlank { BuildConfig.TIDAL_CLIENT_ID }.trim()

    fun setCustomSpotifyClientId(context: Context, clientId: String) {
        val cleaned = clientId.trim()
        _customSpotifyClientId.value = cleaned
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_SPOTIFY_CLIENT_ID, cleaned)
        }
    }

    fun setCustomSpotifyRedirectUri(context: Context, redirectUri: String) {
        val cleaned = redirectUri.trim()
        _customSpotifyRedirectUri.value = cleaned
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_SPOTIFY_REDIRECT_URI, cleaned)
        }
    }

    fun setCustomTidalClientId(context: Context, clientId: String) {
        val cleaned = clientId.trim()
        _customTidalClientId.value = cleaned
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_TIDAL_CLIENT_ID, cleaned)
        }
    }

    fun setSpotifyConnected(context: Context, connected: Boolean) {
        _isSpotifyConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_SPOTIFY, connected)
        }
    }

    fun setSpotifyToken(context: Context, accessToken: String, refreshToken: String? = null) {
        _spotifyAccessToken.value = accessToken
        if (refreshToken != null) _spotifyRefreshToken.value = refreshToken
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_SPOTIFY_TOKEN, accessToken)
            if (refreshToken != null) putString(KEY_SPOTIFY_REFRESH, refreshToken)
        }
    }

    fun clearSpotifyToken(context: Context) {
        _spotifyAccessToken.value  = ""
        _spotifyRefreshToken.value = ""
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_SPOTIFY_TOKEN)
            remove(KEY_SPOTIFY_REFRESH)
        }
    }

    fun setTidalConnected(context: Context, connected: Boolean) {
        _isTidalConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_TIDAL, connected)
        }
    }

    fun setDeezerConnected(context: Context, connected: Boolean) {
        _isDeezerConnected.value = connected
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_DEEZER, connected)
        }
    }
}

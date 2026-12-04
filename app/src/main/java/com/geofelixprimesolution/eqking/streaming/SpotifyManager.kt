package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.edit
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

object SpotifyManager {
    /**
     * Native Android custom-scheme redirect URI registered on Eqking's Spotify Developer
     * Dashboard app. Delivers the PKCE authorization code straight back to MainActivity
     * with zero browser hops.
     */
    const val REDIRECT_URI = "eqking://callback"

    /**
     * Optional HTTPS Redirect URI for brand-new Spotify Developer Dashboard apps subject
     * to Spotify's 2025–2026 HTTPS-only redirect rule. Hosted via GitHub Pages
     * (`docs/spotify-callback.html`) which hands off the code & state to `eqking://callback`.
     */
    const val HTTPS_REDIRECT_URI = "https://fgeorge0307.github.io/Eqking/spotify-callback.html"

    private const val CALLBACK_HTTPS_HOST = "fgeorge0307.github.io"
    private const val CALLBACK_HTTPS_PATH_PREFIX = "/Eqking/spotify-callback"

    val SCOPES: List<String> = listOf(
        "user-read-private",
        "user-library-read",
        "playlist-read-private",
        "playlist-read-collaborative",
        "user-modify-playback-state",
        "user-read-playback-state",
        "user-read-currently-playing"
    )

    private const val PREFS_NAME = "spotify_pkce"
    private const val KEY_VERIFIER = "code_verifier"
    private const val KEY_STATE = "oauth_state"
    private const val KEY_USED_REDIRECT_URI = "used_redirect_uri"

    fun resolvedClientId(): String = StreamingAuthState.effectiveSpotifyClientId()

    fun resolvedRedirectUri(): String = StreamingAuthState.effectiveSpotifyRedirectUri(REDIRECT_URI)

    /**
     * Generates a 64-byte RFC 7636 PKCE code verifier and CSRF state token, persists them
     * along with the exact redirect URI used, and returns the Spotify OAuth 2.0 PKCE
     * authorization URL including library, playlist, and Spotify Connect scopes.
     */
    fun getAuthorizationUrl(
        context: Context,
        clientIdOverride: String? = null,
        redirectUriOverride: String? = null
    ): String {
        val verifier = generateCodeVerifier()
        val state = generateStateToken()
        val redirectUri = (redirectUriOverride ?: resolvedRedirectUri()).trim()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_VERIFIER, verifier)
            putString(KEY_STATE, state)
            putString(KEY_USED_REDIRECT_URI, redirectUri)
        }
        val challenge = generateCodeChallenge(verifier)
        return buildAuthorizationUrl(
            clientId = (clientIdOverride ?: resolvedClientId()).trim(),
            codeChallenge = challenge,
            redirectUri = redirectUri,
            state = state
        )
    }

    internal fun buildAuthorizationUrl(
        clientId: String,
        codeChallenge: String,
        redirectUri: String = resolvedRedirectUri(),
        state: String? = null
    ): String {
        val scopes = SCOPES.joinToString(" ")
        val base = "https://accounts.spotify.com/authorize?" +
            "client_id=${encodeParam(clientId)}" +
            "&response_type=code" +
            "&redirect_uri=${encodeParam(redirectUri)}" +
            "&scope=${encodeParam(scopes)}" +
            "&code_challenge_method=S256" +
            "&code_challenge=${encodeParam(codeChallenge)}" +
            "&show_dialog=true"
        return if (!state.isNullOrBlank()) "$base&state=${encodeParam(state)}" else base
    }

    fun getCodeVerifier(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VERIFIER, "") ?: ""

    fun getLastUsedRedirectUri(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_USED_REDIRECT_URI, "")
            ?.takeIf { it.isNotBlank() }
            ?: resolvedRedirectUri()

    /**
     * Validates the OAuth `state` returned by Spotify against the locally persisted state
     * to guard against CSRF attacks. Returns `true` if valid (or if no state was stored).
     */
    fun validateState(context: Context, intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (!isSpotifyCallbackUri(uri)) return false
        val expected = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STATE, "")
            .orEmpty()
        if (expected.isEmpty()) return true
        val received = uri.getQueryParameter("state").orEmpty()
        return received == expected
    }

    fun clearPendingAuthSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_VERIFIER)
            remove(KEY_STATE)
            remove(KEY_USED_REDIRECT_URI)
        }
    }

    internal fun isSpotifyCallbackUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val isCustomScheme = uri.scheme.equals("eqking", ignoreCase = true) &&
            uri.host.equals("callback", ignoreCase = true)
        val isHttpsCallback = uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals(CALLBACK_HTTPS_HOST, ignoreCase = true) &&
            (uri.path?.startsWith(CALLBACK_HTTPS_PATH_PREFIX) == true)
        return isCustomScheme || isHttpsCallback
    }

    fun extractCodeFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        return if (isSpotifyCallbackUri(uri)) uri.getQueryParameter("code") else null
    }

    fun extractErrorFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        return if (isSpotifyCallbackUri(uri)) uri.getQueryParameter("error") else null
    }

    private fun generateCodeVerifier(): String {
        // 64 random bytes -> 86 URL-safe Base64 chars (RFC 7636 requires 43..128 chars)
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateStateToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}

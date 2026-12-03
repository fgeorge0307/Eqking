package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

object SpotifyManager {
    const val REDIRECT_URI = "eqking://callback"

    val SCOPES: List<String> = listOf(
        "user-library-read",
        "playlist-read-private",
        "playlist-read-collaborative",
        "user-modify-playback-state",
        "user-read-playback-state",
        "user-read-currently-playing"
    )

    private const val PREFS_NAME = "spotify_pkce"
    private const val KEY_VERIFIER = "code_verifier"

    fun resolvedClientId(): String = StreamingAuthState.effectiveSpotifyClientId()

    /**
     * Generates a PKCE code verifier, persists it, and returns the full OAuth 2.0 PKCE
     * authorization URL including Spotify Connect playback scopes.
     */
    fun getAuthorizationUrl(context: Context, clientIdOverride: String? = null): String {
        val verifier = generateCodeVerifier()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_VERIFIER, verifier)
        }
        val challenge = generateCodeChallenge(verifier)
        return buildAuthorizationUrl(
            clientId = (clientIdOverride ?: resolvedClientId()).trim(),
            codeChallenge = challenge
        )
    }

    internal fun buildAuthorizationUrl(clientId: String, codeChallenge: String): String {
        val scopes = SCOPES.joinToString(" ")
        return "https://accounts.spotify.com/authorize?" +
                "client_id=${Uri.encode(clientId)}" +
                "&response_type=code" +
                "&redirect_uri=${Uri.encode(REDIRECT_URI)}" +
                "&scope=${Uri.encode(scopes)}" +
                "&code_challenge_method=S256" +
                "&code_challenge=$codeChallenge" +
                "&show_dialog=true"
    }

    fun getCodeVerifier(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VERIFIER, "") ?: ""

    fun extractCodeFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme == "eqking" && uri.host == "callback") {
            return uri.getQueryParameter("code")
        }
        return null
    }

    fun extractErrorFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme == "eqking" && uri.host == "callback") {
            return uri.getQueryParameter("error")
        }
        return null
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}

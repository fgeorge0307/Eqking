package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object SpotifyManager {
    const val CLIENT_ID = "996d4568e52247f0bdbe7f1532a247c4"
    const val REDIRECT_URI = "eqking://callback"

    private const val PREFS_NAME = "spotify_pkce"
    private const val KEY_VERIFIER = "code_verifier"

    /**
     * Generates a PKCE code verifier, persists it, and returns the full auth URL
     * including code_challenge so the token exchange works without a client secret.
     */
    fun getAuthorizationUrl(context: Context): String {
        val verifier = generateCodeVerifier()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_VERIFIER, verifier).apply()
        val challenge = generateCodeChallenge(verifier)
        val scopes = "user-library-read playlist-read-private playlist-read-collaborative"
        return "https://accounts.spotify.com/authorize?" +
                "client_id=$CLIENT_ID" +
                "&response_type=code" +
                "&redirect_uri=${Uri.encode(REDIRECT_URI)}" +
                "&scope=${Uri.encode(scopes)}" +
                "&code_challenge_method=S256" +
                "&code_challenge=$challenge" +
                "&show_dialog=true"
    }

    fun getCodeVerifier(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VERIFIER, "") ?: ""

    fun extractCodeFromIntent(intent: Intent?): String? {
        val uri = intent?.data
        if (uri != null && uri.scheme == "eqking" && uri.host == "callback") {
            return uri.getQueryParameter("code")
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


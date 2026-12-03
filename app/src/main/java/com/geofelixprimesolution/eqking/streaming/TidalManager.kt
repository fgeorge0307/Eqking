package com.geofelixprimesolution.eqking.streaming

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.tidal.sdk.auth.CredentialsProvider
import com.tidal.sdk.auth.TidalAuth
import com.tidal.sdk.auth.model.AuthConfig
import com.tidal.sdk.auth.model.AuthResult

/**
 * Official TIDAL OAuth 2.1 + PKCE manager backed by `com.tidal.sdk:auth`.
 *
 * Uses TIDAL third-party Open API v2 scopes (`user.read`, `collection.read`,
 * `playlists.read`, `playback`, `search.read`), encrypted credential storage,
 * and automatic access token refresh via [CredentialsProvider].
 */
object TidalManager {
    private const val TAG = "TidalManager"
    const val REDIRECT_URI = "eqking://tidal-callback"
    private const val CREDENTIALS_KEY = "eqking_tidal_credentials_v1"

    val SCOPES: Set<String> = setOf(
        "user.read",
        "collection.read",
        "playlists.read",
        "playback",
        "search.read"
    )

    @Volatile
    private var initializedClientId: String? = null

    fun resolvedClientId(): String = StreamingAuthState.effectiveTidalClientId()

    fun isConfigured(): Boolean {
        val id = resolvedClientId()
        return id.isNotBlank() && !id.startsWith("YOUR_")
    }

    /**
     * Returns the initialized [TidalAuth] singleton if a real TIDAL Developer Client ID
     * is configured (via `local.properties` `tidal.clientId` or Settings).
     */
    @Synchronized
    fun getTidalAuth(context: Context): TidalAuth? {
        val clientId = resolvedClientId()
        if (clientId.isBlank() || clientId.startsWith("YOUR_")) return null

        val config = AuthConfig(
            clientId = clientId,
            credentialsKey = CREDENTIALS_KEY,
            scopes = SCOPES,
            enableCertificatePinning = true
        )
        initializedClientId = clientId
        return TidalAuth.getInstance(config, context.applicationContext)
    }

    fun getCredentialsProvider(context: Context): CredentialsProvider? =
        getTidalAuth(context)?.credentialsProvider

    fun isUserLoggedIn(context: Context): Boolean =
        runCatching { getTidalAuth(context)?.credentialsProvider?.isUserLoggedIn() == true }
            .getOrDefault(false)

    /**
     * Generates the official OAuth 2.1 + PKCE login URI via `com.tidal.sdk.auth.Auth.initializeLogin`.
     * Returns null if TIDAL Client ID has not been configured yet.
     */
    fun createAuthorizationUri(context: Context): Uri? {
        val tidalAuth = getTidalAuth(context) ?: return null
        return tidalAuth.auth.initializeLogin(REDIRECT_URI, null)
    }

    /**
     * Extracts the untouched redirect query component from the `eqking://tidal-callback?...` intent
     * as required by `Auth.finalizeLogin(loginResponseQuery)`.
     */
    fun extractLoginQueryFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme == "eqking" && uri.host == "tidal-callback") {
            return uri.encodedQuery?.takeIf { it.isNotBlank() }
        }
        return null
    }

    /** Finalizes PKCE login and stores encrypted OAuth tokens inside the TIDAL Auth SDK. */
    suspend fun finalizeLogin(context: Context, loginResponseQuery: String): Result<Unit> {
        val tidalAuth = getTidalAuth(context)
            ?: return Result.failure(IllegalStateException("TIDAL Client ID is not configured."))
        return try {
            when (val result = tidalAuth.auth.finalizeLogin(loginResponseQuery)) {
                is AuthResult.Success -> {
                    StreamingAuthState.setTidalConnected(context, true)
                    Result.success(Unit)
                }
                is AuthResult.Failure -> {
                    val msg = result.message?.toString() ?: "TIDAL authorization failed"
                    Log.e(TAG, "finalizeLogin failed: $msg")
                    Result.failure(IllegalStateException(msg))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "finalizeLogin exception: ${e.message}")
            Result.failure(e)
        }
    }

    /** Fetches a valid, auto-refreshed OAuth access token from the TIDAL SDK. */
    suspend fun getValidAccessToken(context: Context): String? {
        val provider = getCredentialsProvider(context) ?: return null
        return try {
            val result = provider.getCredentials()
            result.successData?.token?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "getValidAccessToken failed: ${e.message}")
            null
        }
    }

    /** Logs out of TIDAL, clears encrypted SDK credentials, and updates persisted state. */
    suspend fun logout(context: Context) {
        try {
            getTidalAuth(context)?.auth?.logout()
        } catch (e: Exception) {
            Log.w(TAG, "logout warning: ${e.message}")
        } finally {
            StreamingAuthState.setTidalConnected(context, false)
        }
    }
}

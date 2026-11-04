package com.geofelixprimesolution.eqking.streaming

import android.content.Intent

object DeezerManager {
    // NOTE TO USER: Replace with your actual Deezer App ID
    const val APP_ID = "YOUR_DEEZER_APP_ID_HERE"
    const val REDIRECT_URI = "eqking://deezer-callback"

    fun isConfigured(): Boolean =
        APP_ID.isNotBlank() && !APP_ID.startsWith("YOUR_")
    
    fun getAuthorizationUrl(): String {
        return "https://connect.deezer.com/oauth/auth.php?" +
                "app_id=$APP_ID" +
                "&redirect_uri=$REDIRECT_URI" +
                "&perms=basic_access,email,listening_history"
    }
    
    fun extractCodeFromIntent(intent: Intent?): String? {
        val uri = intent?.data
        if (uri != null && uri.scheme == "eqking" && uri.host == "deezer-callback") {
            return uri.getQueryParameter("code")
        }
        return null
    }
}

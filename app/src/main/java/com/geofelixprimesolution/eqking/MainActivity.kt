package com.geofelixprimesolution.eqking

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import com.geofelixprimesolution.eqking.audio.EqRepository
import androidx.core.content.ContextCompat
import com.geofelixprimesolution.eqking.audio.EqService
import androidx.lifecycle.lifecycleScope
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.SpotifyRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.streaming.TidalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager
import com.geofelixprimesolution.eqking.ui.theme.LocalRefreshRateInfo
import com.geofelixprimesolution.eqking.ui.theme.RefreshRateInfo
import com.geofelixprimesolution.eqking.ui.dashboard.DashboardScreen
import com.geofelixprimesolution.eqking.ui.onboarding.OnboardingScreen
import com.geofelixprimesolution.eqking.ui.onboarding.isOnboardingComplete

class MainActivity : ComponentActivity() {

    private val refreshRateInfoState = mutableStateOf(RefreshRateInfo())

    private val requestPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { _ ->
            // If granted, the ViewModel's BluetoothScanner will work,
            // and the Foreground Service can post its notification.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Ensure repository preferences are loaded before display policy & UI read them
        EqRepository.init(this)

        // Bind app-wide 185Hz Ultra-Motion Engine to Activity lifecycle & DisplayManager
        HighRefreshRateManager.bindToActivity(
            activity = this,
            policyProvider = { EqRepository.refreshRatePreference.value },
            onStateChanged = { info -> refreshRateInfoState.value = info }
        )

        val permissionsToRequest = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val ungrantedPermissions = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (ungrantedPermissions.isNotEmpty()) {
            requestPermissionLauncher.launch(ungrantedPermissions.toTypedArray())
        }

        // Start the EQ Foreground Service so audio keeps processing even if the app is closed
        try {
            startForegroundService(Intent(this, EqService::class.java))
        } catch (e: Exception) {
            android.util.Log.e("Eqking", "Failed to start EqService from MainActivity", e)
        }

        // Load persisted streaming auth state and handle any auth callback in the launch intent
        StreamingAuthState.init(this)
        handleAuthIntent(intent)

        // If we already have a Spotify token, reload the library in the background
        val storedToken = StreamingAuthState.spotifyAccessToken.value
        if (storedToken.isNotEmpty()) {
            lifecycleScope.launch {
                SpotifyRepository.loadLibrary(this@MainActivity, storedToken)
            }
        }

        // Sync TIDAL SDK login state off the main thread (TidalAuth touches encrypted Keystore prefs)
        lifecycleScope.launch {
            val isLoggedIn = withContext(Dispatchers.IO) {
                TidalManager.isConfigured() && TidalManager.isUserLoggedIn(this@MainActivity)
            }
            if (isLoggedIn) {
                StreamingAuthState.setTidalConnected(this@MainActivity, true)
                TidalRepository.loadLibrary(this@MainActivity)
            } else if (StreamingAuthState.isTidalConnected.value) {
                // Clear stale legacy connected flag left before real OAuth 2.1 SDK integration
                StreamingAuthState.setTidalConnected(this@MainActivity, false)
            }
        }

        setContent {
            val themePreference by EqRepository.themePreference.collectAsState()
            val refreshRatePreference by EqRepository.refreshRatePreference.collectAsState()

            // Immediately re-negotiate display mode & frame rate whenever user changes preference
            LaunchedEffect(refreshRatePreference) {
                refreshRateInfoState.value = HighRefreshRateManager.applyRefreshRatePolicy(
                    activity = this@MainActivity,
                    policy = refreshRatePreference
                )
            }

            val darkTheme = when (themePreference) {
                "dark"  -> true
                "light" -> false
                else    -> isSystemInDarkTheme()
            }
            CompositionLocalProvider(LocalRefreshRateInfo provides refreshRateInfoState.value) {
                EqkingTheme(darkTheme = darkTheme) {
                    // Track onboarding state reactively so transitioning to Dashboard
                    // after onboarding completes happens smoothly without a restart.
                    var onboardingDone by remember {
                        mutableStateOf(isOnboardingComplete(this@MainActivity))
                    }

                    androidx.compose.animation.AnimatedContent(
                        targetState = onboardingDone,
                        transitionSpec = {
                            com.geofelixprimesolution.eqking.ui.theme.EqMotion.directionalTabTransition(isForward = targetState)
                        },
                        label = "OnboardingToDashboardTransition"
                    ) { done ->
                        if (done) {
                            DashboardScreen()
                        } else {
                            OnboardingScreen(
                                onComplete = { onboardingDone = true }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshRateInfoState.value = HighRefreshRateManager.applyRefreshRatePolicy(
                activity = this,
                policy = EqRepository.refreshRatePreference.value
            )
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.geofelixprimesolution.eqking.audio.LocalMediaController.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.geofelixprimesolution.eqking.audio.LocalMediaController.trimMemory(
            android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        )
    }

    /**
     * Called when the activity is already running and receives a new intent
     * (e.g. the OAuth redirect deep-link fires while the app is in the foreground).
     * launchMode="singleTask" guarantees this is called instead of a fresh onCreate.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        SpotifyManager.extractErrorFromIntent(intent)?.let { err ->
            android.util.Log.w("EqkingSpotify", "Auth error received: $err")
            SpotifyManager.clearPendingAuthSession(this)
            SpotifyRepository.reportAuthError(err)
        }
        SpotifyManager.extractCodeFromIntent(intent)?.let { code ->
            if (!SpotifyManager.validateState(this, intent)) {
                android.util.Log.w("EqkingSpotify", "OAuth state mismatch — ignoring callback")
                SpotifyManager.clearPendingAuthSession(this)
                SpotifyRepository.reportAuthError("state_mismatch")
            } else {
                android.util.Log.d("EqkingSpotify", "Auth code received")
                lifecycleScope.launch {
                    SpotifyRepository.exchangeTokenAndLoad(this@MainActivity, code)
                }
            }
        }
        TidalManager.extractLoginQueryFromIntent(intent)?.let { rawQuery ->
            android.util.Log.d("EqkingTidal", "OAuth 2.1 callback query received")
            lifecycleScope.launch {
                TidalRepository.finalizeLoginAndLoad(this@MainActivity, rawQuery)
            }
        }
    }
}
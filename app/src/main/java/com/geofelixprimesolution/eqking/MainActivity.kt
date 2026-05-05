package com.geofelixprimesolution.eqking

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.geofelixprimesolution.eqking.audio.EqService
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import com.geofelixprimesolution.eqking.ui.dashboard.DashboardScreen
import com.geofelixprimesolution.eqking.ui.onboarding.OnboardingScreen
import com.geofelixprimesolution.eqking.ui.onboarding.isOnboardingComplete

class MainActivity : ComponentActivity() {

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
        
        // Enforce maximum display refresh rate (e.g., 120Hz/165Hz) for fluid Compose animations
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            display?.supportedModes?.maxByOrNull { it.refreshRate }?.let { maxMode ->
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = maxMode.modeId
                }
            }
        }

        val permissionsToRequest = listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.POST_NOTIFICATIONS
        )

        val ungrantedPermissions = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (ungrantedPermissions.isNotEmpty()) {
            requestPermissionLauncher.launch(ungrantedPermissions.toTypedArray())
        }

        // Start the EQ Foreground Service so audio keeps processing even if the app is closed
        startForegroundService(Intent(this, EqService::class.java))

        setContent {
            EqkingTheme {
                // Track onboarding state reactively so transitioning to Dashboard
                // after onboarding completes happens without a restart.
                var onboardingDone by remember {
                    mutableStateOf(isOnboardingComplete(this@MainActivity))
                }

                if (onboardingDone) {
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
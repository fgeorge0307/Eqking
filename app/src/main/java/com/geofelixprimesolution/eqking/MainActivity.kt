package com.geofelixprimesolution.eqking

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.geofelixprimesolution.eqking.audio.EqService
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import com.geofelixprimesolution.eqking.ui.dashboard.DashboardScreen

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
                DashboardScreen()
            }
        }
    }
}
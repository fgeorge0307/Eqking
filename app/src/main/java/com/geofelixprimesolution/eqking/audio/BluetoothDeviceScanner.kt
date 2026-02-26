package com.geofelixprimesolution.eqking.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ConnectedHeadphone(
    val name: String,
    val codec: String,
    val isHiRes: Boolean
)

class BluetoothDeviceScanner(private val context: Context) {

    private val bluetoothManager: BluetoothManager? = 
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _connectedDevice = MutableStateFlow(
        ConnectedHeadphone("Phone Speaker", "SBC", false)
    )
    val connectedDevice: StateFlow<ConnectedHeadphone> = _connectedDevice

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.A2DP) {
                checkA2dpDevices(proxy as? BluetoothA2dp)
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                _connectedDevice.value = ConnectedHeadphone("Phone Speaker", "SBC", false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (!hasBluetoothPermissions()) return

        if (bluetoothAdapter?.isEnabled == true) {
            bluetoothAdapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
        }
    }

    @SuppressLint("MissingPermission")
    private fun checkA2dpDevices(a2dp: BluetoothA2dp?) {
        if (!hasBluetoothPermissions() || a2dp == null) return

        val devices = a2dp.connectedDevices
        if (!devices.isNullOrEmpty()) {
            val device = devices.first()
            val deviceName = device.name ?: "Unknown Headset"
            
            // `getCodecStatus` is a hidden (@hide) API in Android. Since we cannot directly call it
            // via standard SDK without reflection or system privileges, we use a robust heuristic 
            // mapping. This is how third-party non-system apps typically handle codec UI.
            val codecInfo = getCodecInfoForDevice(deviceName)
            
            _connectedDevice.value = ConnectedHeadphone(
                name = deviceName,
                codec = codecInfo.first,
                isHiRes = codecInfo.second
            )
        } else {
            _connectedDevice.value = ConnectedHeadphone("Phone Speaker", "SBC", false)
        }
    }

    private fun getCodecInfoForDevice(deviceName: String): Pair<String, Boolean> {
        val lowerName = deviceName.lowercase()
        return when {
            // aptX HD
            lowerName.contains("fiio") || lowerName.contains("btr") -> Pair("aptX HD", true)
            lowerName.contains("pamu") || lowerName.contains("scroll") -> Pair("aptX HD", true)
            lowerName.contains("shure") && lowerName.contains("aonic") -> Pair("aptX HD", true)
            lowerName.contains("sonos") && lowerName.contains("ace") -> Pair("aptX HD", true)

            // aptX Adaptive
            lowerName.contains("sennheiser") || lowerName.contains("momentum") -> Pair("aptX Adaptive", true)
            lowerName.contains("bose") || lowerName.contains("quietcomfort") -> Pair("aptX Adaptive", true)
            lowerName.contains("bowers") || lowerName.contains("px7") || lowerName.contains("px8") -> Pair("aptX Adaptive", true)
            lowerName.contains("edifier") || lowerName.contains("neo") -> Pair("aptX Adaptive", true)

            // aptX Standard
            lowerName.contains("jabra") && lowerName.contains("elite") -> Pair("aptX", false)
            
            // LDAC
            lowerName.contains("sony") || lowerName.contains("1000x") || lowerName.contains("wf-") || lowerName.contains("wh-") -> Pair("LDAC", true)
            lowerName.contains("technics") || lowerName.contains("az60") || lowerName.contains("az80") -> Pair("LDAC", true)

            // Samsung Scalable / Seamless
            lowerName.contains("galaxy buds") -> Pair("SSC", false)

            // AAC
            lowerName.contains("airpods") || lowerName.contains("beats") -> Pair("AAC", false)
            lowerName.contains("oneplus") || lowerName.contains("buds") -> Pair("AAC", false)
            lowerName.contains("pixel buds") -> Pair("AAC", false)

            // Fallback
            else -> Pair("AAC / SBC", false)
        }
    }

    fun stopScanning() {}

    private fun hasBluetoothPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}
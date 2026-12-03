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
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ConnectedHeadphone(
    val name: String,
    val codec: String,
    val sampleRate: String,
    val isHiRes: Boolean,
    val imageUrl: String? = null
)

class BluetoothDeviceScanner(private val context: Context) {

    private val bluetoothManager: BluetoothManager? = 
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var a2dpProxy: BluetoothA2dp? = null

    // When no Bluetooth headphones are connected, audio routes to the phone's internal DAC / speakers, 
    // which natively processes Lossless PCM. We highlight this high-quality direct routing.
    private val _connectedDevice = MutableStateFlow(
        ConnectedHeadphone("Phone Speaker", "PCM Lossless", "24-bit / 48kHz", true)
    )
    val connectedDevice: StateFlow<ConnectedHeadphone> = _connectedDevice

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = evaluateAudioRoute()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = evaluateAudioRoute()
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = proxy as? BluetoothA2dp
                evaluateAudioRoute()
            }
        }
        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
                evaluateAudioRoute()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        // Always register for hardware device routing changes (Wired/USB/Speaker)
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        // Setup Bluetooth proxy if permitted (guarded against mid-session revocation)
        if (hasBluetoothPermissions() && bluetoothAdapter?.isEnabled == true) {
            try {
                bluetoothAdapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
            } catch (_: SecurityException) {
                // Permission revoked mid-session; fall back to AudioManager output routing
            }
        }
        evaluateAudioRoute()
    }

    @SuppressLint("MissingPermission")
    private fun evaluateAudioRoute() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        // Priority 1: Bluetooth A2DP or Bluetooth LE Audio (Android 12+ LC3 headsets/speakers)
        val btDevice = outputs.find { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        if (btDevice != null) {
            val isLeAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (btDevice.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    btDevice.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            val a2dpDeviceName = if (!isLeAudio && hasBluetoothPermissions()) {
                try {
                    a2dpProxy?.connectedDevices?.firstOrNull()?.name
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }
            val deviceName = a2dpDeviceName?.takeIf { it.isNotBlank() }
                ?: btDevice.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "Bluetooth Audio"
            
            val codecInfo = getCodecInfoForDevice(deviceName)
            _connectedDevice.value = ConnectedHeadphone(
                name = deviceName,
                codec = if (isLeAudio) "LC3 LE Audio" else codecInfo.codec,
                sampleRate = if (isLeAudio) "24-bit / 48kHz" else codecInfo.sampleRate,
                isHiRes = isLeAudio || codecInfo.isHiRes,
                imageUrl = codecInfo.imageUrl
            )
            return
        }

        // Priority 2: Wired/USB-C DAC
        val wiredDevice = outputs.find { 
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || 
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || 
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (wiredDevice != null) {
            val isUsb = wiredDevice.type == AudioDeviceInfo.TYPE_USB_HEADSET || wiredDevice.type == AudioDeviceInfo.TYPE_USB_DEVICE
            val name = if (isUsb) "USB-C Audio DAC" else "Wired Headphones"
            _connectedDevice.value = ConnectedHeadphone(name, "PCM Lossless", "24-bit / 192kHz", true)
            return
        }

        // Fallback: Internal Speaker
        _connectedDevice.value = ConnectedHeadphone("Phone Speaker", "PCM Lossless", "24-bit / 48kHz", true)
    }

    private data class CodecConfig(
        val codec: String, 
        val sampleRate: String, 
        val isHiRes: Boolean, 
        val imageUrl: String? = null
    )

    private fun getCodecInfoForDevice(deviceName: String): CodecConfig {
        val lowerName = deviceName.lowercase()
        return when {
            // === APPLE ===
            lowerName.contains("airpods max") -> CodecConfig(
                codec = "AAC", sampleRate = "256 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/81jqUPkIVRL._AC_SL1500_.jpg"
            )
            lowerName.contains("airpods pro") -> CodecConfig(
                codec = "AAC", sampleRate = "256 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/61SUj2aKoEL._AC_SL1500_.jpg"
            )
            lowerName.contains("airpods") -> CodecConfig(
                codec = "AAC", sampleRate = "256 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/7120GgUKj3L._AC_SL1500_.jpg"
            )

            // B&O — require brand prefix to avoid false-matching generic "hx"/ "ex" etc.
            lowerName.contains("b&o") && lowerName.contains("h95") ||
            lowerName.contains("beoplay h95") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true,
                imageUrl = "https://m.media-amazon.com/images/I/71Y-aK3n63L._AC_SL1500_.jpg"
            )
            (lowerName.contains("b&o") || lowerName.contains("beoplay")) && lowerName.contains("portal") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true,
                imageUrl = "https://m.media-amazon.com/images/I/61r59r9DIfL._AC_SL1500_.jpg"
            )
            (lowerName.contains("b&o") || lowerName.contains("beoplay")) && lowerName.contains("hx") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true,
                imageUrl = "https://m.media-amazon.com/images/I/71wLpW4Xw8L._AC_SL1500_.jpg"
            )
            (lowerName.contains("b&o") || lowerName.contains("beoplay")) && lowerName.contains("ex") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true,
                imageUrl = "https://m.media-amazon.com/images/I/61T05lU6mPL._AC_SL1500_.jpg"
            )
            (lowerName.contains("b&o") || lowerName.contains("beoplay")) && lowerName.contains("eq") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true,
                imageUrl = "https://m.media-amazon.com/images/I/61J2yH6eZcL._AC_SL1500_.jpg"
            )

            // === BOWERS & WILKINS (B&W) ===
            lowerName.contains("px8") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61nQo9xN6bL._AC_SL1500_.jpg"
            )
            lowerName.contains("px7") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/71-3m5KjR8L._AC_SL1500_.jpg"
            )
            lowerName.contains("pi7") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/51d6tT7L9wL._AC_SL1500_.jpg"
            )

            // === BOSE ===
            lowerName.contains("quietcomfort ultra") && lowerName.contains("earbuds") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/51e36R+-s+L._AC_SL1500_.jpg"
            )
            lowerName.contains("quietcomfort ultra") || lowerName.contains("qc ultra") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/51bJVJAZE+L._AC_SL1500_.jpg"
            )
            lowerName.contains("quietcomfort 45") || lowerName.contains("qc45") -> CodecConfig(
                codec = "AAC", sampleRate = "256 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/51JbsHSjx6L._AC_SL1500_.jpg"
            )
            lowerName.contains("bose 700") || lowerName.contains("nc 700") -> CodecConfig(
                codec = "AAC", sampleRate = "256 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/51xsXTAxH8L._AC_SL1500_.jpg"
            )

            // === GOOGLE ===
            lowerName.contains("pixel buds pro") -> CodecConfig(
                codec = "AAC", sampleRate = "320 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/61lF6+BXXjL._AC_SL1500_.jpg"
            )
            lowerName.contains("pixel buds") -> CodecConfig(
                codec = "AAC", sampleRate = "320 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/51N-3Yj1HPL._AC_SL1500_.jpg"
            )

            // === NOTHING ===
            lowerName.contains("nothing ear (2)") || lowerName.contains("nothing ear 2") || lowerName.contains("ear (a)") || lowerName.matches(Regex(".*nothing ear.*")) -> CodecConfig(
                codec = "LHDC / LDAC", sampleRate = "900 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61-d1c9+0xL._AC_SL1500_.jpg"
            )
            lowerName.contains("nothing ear (1)") || lowerName.contains("ear (stick)") -> CodecConfig(
                codec = "AAC", sampleRate = "320 kbps", isHiRes = false, 
                imageUrl = "https://m.media-amazon.com/images/I/61H4eB2zHLL._AC_SL1500_.jpg"
            )

            // === KEF ===
            lowerName.contains("mu7") || lowerName.contains("kef") -> CodecConfig(
                codec = "aptX Adaptive", sampleRate = "420 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61jC8o-Z18L._AC_SL1500_.jpg"
            )

            // === SONOS ===
            lowerName.contains("sonos ace") || lowerName.contains("sonos") -> CodecConfig(
                codec = "aptX Lossless", sampleRate = "1.2 Mbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61vYfB8P-yL._AC_SL1500_.jpg"
            )

            // === SONY ===
            lowerName.contains("wh-1000xm5") -> CodecConfig(
                codec = "LDAC", sampleRate = "990 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/51aXvjzcukL._AC_SL1500_.jpg"
            )
            lowerName.contains("wf-1000xm5") -> CodecConfig(
                codec = "LDAC", sampleRate = "990 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61VIfxtJ2IL._AC_SL1500_.jpg"
            )
            lowerName.contains("wh-1000xm4") -> CodecConfig(
                codec = "LDAC", sampleRate = "990 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/71o8Q5XJS5L._AC_SL1500_.jpg"
            )
            lowerName.contains("wf-1000xm4") -> CodecConfig(
                codec = "LDAC", sampleRate = "990 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/71Z1e3z55qL._AC_SL1500_.jpg"
            )
            lowerName.contains("linkbuds") -> CodecConfig(
                codec = "LDAC", sampleRate = "990 kbps", isHiRes = true, 
                imageUrl = "https://m.media-amazon.com/images/I/61-zK7aA9mL._AC_SL1500_.jpg"
            )

            // General Fallbacks
            lowerName.contains("fiio") || lowerName.contains("btr") || lowerName.contains("pamu") -> CodecConfig("aptX HD", "576 kbps", true, "https://m.media-amazon.com/images/I/51bJVJAZE+L._AC_SL1500_.jpg")
            lowerName.contains("momentum") || lowerName.contains("px7") || lowerName.contains("edifier") -> CodecConfig("aptX Adaptive", "420 kbps", true, "https://m.media-amazon.com/images/I/71o8Q5XJS5L._AC_SL1500_.jpg")
            lowerName.contains("jabra") && lowerName.contains("elite") -> CodecConfig("aptX", "352 kbps", false, "https://m.media-amazon.com/images/I/61J2yH6eZcL._AC_SL1500_.jpg")
            lowerName.contains("technics") || lowerName.contains("az60") -> CodecConfig("LDAC", "990 kbps", true, "https://m.media-amazon.com/images/I/61VIfxtJ2IL._AC_SL1500_.jpg")
            lowerName.contains("galaxy buds") -> CodecConfig("SSC", "512 kbps", false, "https://m.media-amazon.com/images/I/51N-3Yj1HPL._AC_SL1500_.jpg")
            lowerName.contains("beats") || lowerName.contains("oneplus") -> CodecConfig("AAC", "320 kbps", false, "https://m.media-amazon.com/images/I/61T05lU6mPL._AC_SL1500_.jpg")

            else -> CodecConfig("AAC / SBC", "320 kbps", false, "https://m.media-amazon.com/images/I/71o8Q5XJS5L._AC_SL1500_.jpg")
        }
    }

    fun stopScanning() {
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        val proxy = a2dpProxy
        if (proxy != null && bluetoothAdapter != null) {
            try {
                bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            } catch (e: Exception) {
                // Device may have disconnected already — safe to ignore
            }
            a2dpProxy = null
        }
    }

    private fun hasBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}
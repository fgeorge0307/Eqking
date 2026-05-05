package com.geofelixprimesolution.eqking.ui.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.audio.MediaSessionCallback
import com.geofelixprimesolution.eqking.audio.NowPlayingInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    val nowPlaying: StateFlow<NowPlayingInfo> = MediaPlaybackState.nowPlaying
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NowPlayingInfo())

    // Tracks the interpolated position for smooth seekbar
    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs

    // Whether the user has granted Notification Listener permission
    private val _isListenerEnabled = MutableStateFlow(false)
    val isListenerEnabled: StateFlow<Boolean> = _isListenerEnabled

    init {
        checkListenerPermission()
        startPositionTracker()
    }

    /**
     * Smoothly interpolates the playback position between updates from the MediaSession.
     * This prevents the seekbar from jumping only when the service sends updates.
     */
    private fun startPositionTracker() {
        viewModelScope.launch {
            while (true) {
                val state = nowPlaying.value
                if (state.isPlaying && state.durationMs > 0) {
                    val elapsed = System.currentTimeMillis() - state.lastUpdateTimeMs
                    val interpolated = state.positionMs + (elapsed * state.playbackSpeed).toLong()
                    _currentPositionMs.value = interpolated.coerceIn(0, state.durationMs)
                } else {
                    _currentPositionMs.value = state.positionMs
                }
                delay(200) // 5 updates/sec for smooth seekbar
            }
        }
    }

    fun togglePlayPause() = MediaPlaybackState.togglePlayPause()
    fun toggleShuffle() = MediaPlaybackState.toggleShuffle()
    fun toggleRepeat() = MediaPlaybackState.toggleRepeat()
    fun skipNext() = MediaPlaybackState.skipNext()
    fun skipPrevious() = MediaPlaybackState.skipPrevious()
    fun seekTo(positionMs: Long) {
        _currentPositionMs.value = positionMs
        MediaPlaybackState.seekTo(positionMs)
    }

    fun checkListenerPermission() {
        _isListenerEnabled.value = isNotificationListenerEnabled()
    }

    fun getListenerSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val context = getApplication<Application>()
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        if (flat.isNullOrEmpty()) return false
        val componentName = ComponentName(context, MediaSessionCallback::class.java).flattenToString()
        return flat.split(":").any { it == componentName }
    }
}

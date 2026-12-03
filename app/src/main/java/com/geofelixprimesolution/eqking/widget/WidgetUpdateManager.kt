package com.geofelixprimesolution.eqking.widget

import android.content.Context
import android.util.Log
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Watches [EqRepository] and [MediaPlaybackState] flows and pushes DataStore state updates
 * + explicit Glance recompositions to all home screen widgets whenever state changes.
 *
 * PERF: Every flow is debounced + deduplicated so dragging an EQ band never floods
 * Glance DataStore / RemoteViews IPC mid-gesture.
 */
@OptIn(FlowPreview::class)
object WidgetUpdateManager {

    private const val TAG = "WidgetUpdateManager"
    private const val EQ_DEBOUNCE_MS = 350L
    private const val MEDIA_DEBOUNCE_MS = 300L

    private var job: Job? = null

    /** Coarse "what the widget actually shows" key so position ticks don't trigger redraws. */
    private data class NowPlayingWidgetKey(
        val title: String,
        val artist: String,
        val source: String,
        val isPlaying: Boolean,
        val artId: Int
    )

    fun start(context: Context) {
        if (job?.isActive == true) return
        val appContext = context.applicationContext
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            // Observe EQ bands + preset name + global power — update EQ/Mini/Power widgets
            launch {
                combine(
                    EqRepository.bands,
                    EqRepository.activePresetName,
                    EqRepository.isGlobalEqEnabled
                ) { bands, preset, enabled ->
                    Triple(bands, preset, enabled)
                }
                    .distinctUntilChanged()
                    .drop(1)
                    .debounce(EQ_DEBOUNCE_MS)
                    .collect {
                        pushEqUpdate(appContext)
                    }
            }

            // Observe media playback — update Now Playing widget only when visible content changes
            launch {
                MediaPlaybackState.nowPlaying
                    .map {
                        NowPlayingWidgetKey(
                            title = it.title,
                            artist = it.artist,
                            source = it.sourceApp,
                            isPlaying = it.isPlaying,
                            artId = System.identityHashCode(it.albumArt)
                        )
                    }
                    .distinctUntilChanged()
                    .debounce(MEDIA_DEBOUNCE_MS)
                    .collect {
                        pushNowPlayingUpdate(appContext)
                    }
            }
        }
    }

    /** Explicitly pushes DataStore state updates and triggers Glance recomposition for all EQ widgets. */
    suspend fun pushEqUpdate(context: Context) {
        val appContext = context.applicationContext
        runCatching { EqVisualizerWidget.notifyAll(appContext) }
            .onFailure { Log.w(TAG, "EqVisualizerWidget update failed: ${it.message}") }
        runCatching { MiniEqWidget.notifyAll(appContext) }
            .onFailure { Log.w(TAG, "MiniEqWidget update failed: ${it.message}") }
        runCatching { PowerToggleWidget.notifyAll(appContext) }
            .onFailure { Log.w(TAG, "PowerToggleWidget update failed: ${it.message}") }
    }

    /** Explicitly pushes DataStore state updates and triggers Glance recomposition for Now Playing widgets. */
    suspend fun pushNowPlayingUpdate(context: Context) {
        val appContext = context.applicationContext
        runCatching { NowPlayingWidget.notifyAll(appContext) }
            .onFailure { Log.w(TAG, "NowPlayingWidget update failed: ${it.message}") }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

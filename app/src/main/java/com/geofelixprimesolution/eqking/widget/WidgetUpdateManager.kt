package com.geofelixprimesolution.eqking.widget

import android.content.Context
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
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState

/**
 * Object that watches EqRepository and MediaPlaybackState flows and pushes
 * updates to all home screen widgets whenever state changes.
 *
 * PERF: Every flow is debounced + de-duplicated. Without this, dragging an EQ band
 * emitted 120–185 updates/sec, each rendering full-size bitmaps and pushing
 * RemoteViews over Binder IPC — a major source of jank while touching the EQ.
 *
 * Call [start] once from Application (or EqService) and [stop] when done.
 */
@OptIn(FlowPreview::class)
object WidgetUpdateManager {

    private const val EQ_DEBOUNCE_MS = 350L
    private const val MEDIA_DEBOUNCE_MS = 300L

    private var job: Job? = null

    /** Coarse "what the widget actually shows" key so position ticks don't trigger redraws. */
    private data class NowPlayingWidgetKey(
        val title: String,
        val artist: String,
        val source: String,
        val isPlaying: Boolean,
        val artId: Int,
        val durationMs: Long,
        val positionBucket: Long
    )

    fun start(context: Context) {
        if (job?.isActive == true) return
        val appContext = context.applicationContext
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            // Observe EQ bands + preset name — update EQ/Mini widgets (only after the user settles)
            launch {
                combine(EqRepository.bands, EqRepository.activePresetName) { bands, preset ->
                    bands to preset
                }
                    .distinctUntilChanged()
                    .drop(1) // widgets already render initial state in onUpdate
                    .debounce(EQ_DEBOUNCE_MS)
                    .collect {
                        EqVisualizerWidget.notifyAll(appContext)
                        MiniEqWidget.notifyAll(appContext)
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
                            artId = System.identityHashCode(it.albumArt),
                            durationMs = it.durationMs,
                            positionBucket = it.positionMs / 5_000L
                        )
                    }
                    .distinctUntilChanged()
                    .debounce(MEDIA_DEBOUNCE_MS)
                    .collect { NowPlayingWidget.notifyAll(appContext) }
            }

            // Observe master power switch — update Power Toggle Widget
            launch {
                EqRepository.isGlobalEqEnabled
                    .collect { PowerToggleWidget.notifyAll(appContext) }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

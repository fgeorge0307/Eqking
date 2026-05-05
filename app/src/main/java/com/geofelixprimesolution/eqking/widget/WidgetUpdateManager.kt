package com.geofelixprimesolution.eqking.widget

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState

/**
 * Object that watches EqRepository and MediaPlaybackState flows and pushes
 * updates to all home screen widgets whenever state changes.
 *
 * Call [start] once from Application (or EqService) and [stop] when done.
 */
object WidgetUpdateManager {

    private var job: Job? = null

    fun start(context: Context) {
        if (job?.isActive == true) return
        val appContext = context.applicationContext
        job = CoroutineScope(Dispatchers.IO).launch {
            // Observe EQ bands + preset name — update EQ/Mini widgets
            launch {
                combine(EqRepository.bands, EqRepository.activePresetName) { bands, preset ->
                    Pair(bands, preset)
                }.collect {
                    EqVisualizerWidget.notifyAll(appContext)
                    MiniEqWidget.notifyAll(appContext)
                }
            }

            // Observe media playback — update Now Playing widget
            launch {
                MediaPlaybackState.nowPlaying.collect {
                    NowPlayingWidget.notifyAll(appContext)
                }
            }

            // Observe master power switch — update Power Toggle Widget
            launch {
                EqRepository.isGlobalEqEnabled.collect {
                    PowerToggleWidget.notifyAll(appContext)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

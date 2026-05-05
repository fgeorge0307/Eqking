package com.geofelixprimesolution.eqking.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState

/**
 * Home screen widget that shows Now Playing info and media controls.
 * The widget is updated whenever the WidgetUpdateService pushes new
 * MediaPlaybackState to it via [notifyAll].
 */
class NowPlayingWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.geofelixprimesolution.eqking.widget.ACTION_PLAY_PAUSE"
        const val ACTION_SKIP_NEXT = "com.geofelixprimesolution.eqking.widget.ACTION_SKIP_NEXT"
        const val ACTION_SKIP_PREV = "com.geofelixprimesolution.eqking.widget.ACTION_SKIP_PREV"

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val state = MediaPlaybackState.nowPlaying.value
            val views = RemoteViews(context.packageName, R.layout.widget_now_playing)

            // Track info
            val title = state.title.takeIf { it.isNotEmpty() } ?: "Not Playing"
            val artist = state.artist.takeIf { it.isNotEmpty() } ?: "Open a music app to begin"
            val source = state.sourceApp.takeIf { it.isNotEmpty() } ?: "Eqking"

            views.setTextViewText(R.id.tv_title, title)
            views.setTextViewText(R.id.tv_artist, artist)
            views.setTextViewText(R.id.tv_source_app, source)

            // Progress bar
            val progress = if (state.durationMs > 0)
                ((state.positionMs.toFloat() / state.durationMs) * 1000).toInt()
            else 0
            views.setProgressBar(R.id.pb_progress, 1000, progress, false)

            // Album art (use scaled version or placeholder square)
            val albumBitmap = state.albumArt?.let { art ->
                val size = 160
                Bitmap.createScaledBitmap(art, size, size, true)
            } ?: makeAlbumArtPlaceholder(160)
            views.setImageViewBitmap(R.id.iv_album_art, roundAlbumArt(albumBitmap, 24f))

            // Play/Pause icon
            val playPauseIcon = if (state.isPlaying)
                R.drawable.ic_widget_pause
            else
                R.drawable.ic_widget_play
            views.setImageViewResource(R.id.btn_play_pause, playPauseIcon)

            // Control PendingIntents
            views.setOnClickPendingIntent(
                R.id.btn_play_pause,
                buildActionIntent(context, ACTION_PLAY_PAUSE, widgetId)
            )
            views.setOnClickPendingIntent(
                R.id.btn_next,
                buildActionIntent(context, ACTION_SKIP_NEXT, widgetId)
            )
            views.setOnClickPendingIntent(
                R.id.btn_previous,
                buildActionIntent(context, ACTION_SKIP_PREV, widgetId)
            )

            // Tap widget to open app
            val launchIntent = Intent(context, MainActivity::class.java)
            val launchPi = PendingIntent.getActivity(
                context, widgetId, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchPi)

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        fun notifyAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) updateWidget(context, manager, id)
            }
        }

        private fun buildActionIntent(context: Context, action: String, widgetId: Int): PendingIntent {
            val intent = Intent(context, NowPlayingWidget::class.java).apply {
                this.action = action
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 10 + action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun makeAlbumArtPlaceholder(size: Int): Bitmap {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#1A09090B"))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#40FFFFFF")
                textSize = size * 0.35f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("♪", size / 2f, size / 2f + paint.textSize / 3, paint)
            return bmp
        }

        private fun roundAlbumArt(src: Bitmap, cornerDp: Float): Bitmap {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = android.graphics.BitmapShader(src, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), cornerDp, cornerDp, paint)
            return out
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> MediaPlaybackState.togglePlayPause()
            ACTION_SKIP_NEXT -> MediaPlaybackState.skipNext()
            ACTION_SKIP_PREV -> MediaPlaybackState.skipPrevious()
        }
        // Refresh all widgets after the action
        notifyAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        updateWidget(context, appWidgetManager, appWidgetId)
    }
}

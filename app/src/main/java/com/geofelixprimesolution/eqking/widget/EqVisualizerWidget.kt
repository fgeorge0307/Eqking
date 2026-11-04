package com.geofelixprimesolution.eqking.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.EqRepository

/**
 * Home screen widget that displays the current 8-band EQ waveform.
 * Supports 4x2 (medium) and 4x4 (large) sizes.
 */
class EqVisualizerWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            EqRepository.init(context)
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val density = context.resources.displayMetrics.density
            val widthPx = (minW * density).toInt().coerceAtLeast(300)
            val heightPx = (minH * density).toInt().coerceAtLeast(120)

            val bands = EqRepository.bands.value
            val presetName = EqRepository.activePresetName.value

            val waveform = WidgetUtils.drawEqWaveform(bands, widthPx, heightPx)

            val views = RemoteViews(context.packageName, R.layout.widget_eq_visualizer)
            views.setImageViewBitmap(R.id.iv_eq_waveform, waveform)
            views.setTextViewText(R.id.tv_preset_name, presetName)

            // Tap to open app
            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, widgetId, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        /**
         * Call this to push fresh EQ state to all EQ Visualizer widgets.
         */
        fun notifyAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(context, EqVisualizerWidget::class.java)
            )
            if (ids.isNotEmpty()) {
                for (id in ids) updateWidget(context, manager, id)
            }
        }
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

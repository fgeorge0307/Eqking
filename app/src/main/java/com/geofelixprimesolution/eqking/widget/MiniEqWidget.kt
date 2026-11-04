package com.geofelixprimesolution.eqking.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.EqRepository

/**
 * Compact 2x1 home screen widget showing the current EQ curve and active preset name.
 * Tapping it opens the app directly.
 */
class MiniEqWidget : AppWidgetProvider() {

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
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 50)
            val density = context.resources.displayMetrics.density
            val widthPx = (minW * density).toInt().coerceAtLeast(200)
            val heightPx = (minH * density).toInt().coerceAtLeast(60)

            val bands = EqRepository.bands.value
            val presetName = EqRepository.activePresetName.value

            val waveform = WidgetUtils.drawEqWaveform(bands, widthPx, heightPx)

            val views = RemoteViews(context.packageName, R.layout.widget_mini_eq)
            views.setImageViewBitmap(R.id.iv_mini_eq_waveform, waveform)
            views.setTextViewText(R.id.tv_mini_preset, presetName)

            // Tap the whole widget or the EQ icon → open app
            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, widgetId, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            views.setOnClickPendingIntent(R.id.btn_open_app, pendingIntent)

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        fun notifyAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MiniEqWidget::class.java))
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

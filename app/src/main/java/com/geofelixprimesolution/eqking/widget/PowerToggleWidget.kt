package com.geofelixprimesolution.eqking.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.EqRepository
import android.graphics.Color

class PowerToggleWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE_POWER = "com.geofelixprimesolution.eqking.widget.ACTION_TOGGLE_POWER"

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            EqRepository.init(context)
            val isGlobalEqEnabled = EqRepository.isGlobalEqEnabled.value
            val views = RemoteViews(context.packageName, R.layout.widget_power_toggle)

            if (isGlobalEqEnabled) {
                views.setTextViewText(R.id.tv_power_status, "EQ ON")
                views.setTextColor(R.id.tv_power_status, Color.parseColor("#4CAF50"))
                views.setInt(R.id.iv_power_icon, "setColorFilter", Color.parseColor("#4CAF50"))
            } else {
                views.setTextViewText(R.id.tv_power_status, "EQ OFF")
                views.setTextColor(R.id.tv_power_status, Color.parseColor("#F44336"))
                views.setInt(R.id.iv_power_icon, "setColorFilter", Color.parseColor("#F44336"))
            }

            // Click pending intent
            val intent = Intent(context, PowerToggleWidget::class.java).apply {
                action = ACTION_TOGGLE_POWER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        fun notifyAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PowerToggleWidget::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) updateWidget(context, manager, id)
            }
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
        if (intent.action == ACTION_TOGGLE_POWER) {
            EqRepository.init(context)
            val currentState = EqRepository.isGlobalEqEnabled.value
            EqRepository.setGlobalEqEnabled(!currentState)
            // Immediately notify all widgets to reflect the new state visually
            notifyAll(context)
        }
    }
}

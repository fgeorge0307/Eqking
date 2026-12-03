package com.geofelixprimesolution.eqking.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.EqRepository

/**
 * Jetpack Glance receiver preserving the original [PowerToggleWidget] component name
 * so existing pinned widgets seamlessly upgrade to Material You Glance UI.
 */
class PowerToggleWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PowerToggleGlanceWidget()

    companion object {
        suspend fun notifyAll(context: Context) {
            PowerToggleGlanceWidget.pushUpdate(context)
        }
    }
}

class PowerToggleGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        EqRepository.init(context)
        val fallbackEnabled = EqRepository.isGlobalEqEnabled.value
        val fallbackPreset = EqRepository.activePresetName.value

        provideContent {
            val prefs = currentState<Preferences>()
            val isEnabled = prefs[KEY_EQ_ENABLED] ?: fallbackEnabled
            val presetName = prefs[KEY_PRESET_NAME] ?: fallbackPreset

            GlanceTheme {
                val accentColor = if (isEnabled) Color(0xFF4CAF50) else Color(0xFFF44336)
                val bgColor = if (isEnabled) {
                    GlanceTheme.colors.primaryContainer
                } else {
                    GlanceTheme.colors.surfaceVariant
                }
                val contentColor = if (isEnabled) {
                    GlanceTheme.colors.onPrimaryContainer
                } else {
                    GlanceTheme.colors.onSurfaceVariant
                }

                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(20.dp)
                        .background(bgColor)
                        .clickable(actionRunCallback<ToggleEqPowerAction>())
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_power),
                        contentDescription = context.getString(R.string.widget_power_toggle_desc),
                        colorFilter = ColorFilter.tint(ColorProvider(accentColor)),
                        modifier = GlanceModifier.size(32.dp)
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = if (isEnabled) "EQ ON" else "EQ OFF",
                        style = TextStyle(
                            color = ColorProvider(accentColor),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = presetName,
                        style = TextStyle(
                            color = contentColor,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Eqking EQ")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val KEY_PRESET_NAME = stringPreferencesKey("eq_preset_name")

        suspend fun pushUpdate(context: Context) {
            EqRepository.init(context)
            val widget = PowerToggleGlanceWidget()
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(PowerToggleGlanceWidget::class.java)
            if (glanceIds.isEmpty()) return
            val enabled = EqRepository.isGlobalEqEnabled.value
            val preset = EqRepository.activePresetName.value
            for (glanceId in glanceIds) {
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[KEY_EQ_ENABLED] = enabled
                    prefs[KEY_PRESET_NAME] = preset
                }
                widget.update(context, glanceId)
            }
        }
    }
}

/** Zero-argument Glance ActionCallback toggling global EQ power without exported broadcast actions. */
class ToggleEqPowerAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        EqRepository.init(context)
        EqRepository.setGlobalEqEnabled(!EqRepository.isGlobalEqEnabled.value)
        WidgetUpdateManager.pushEqUpdate(context)
    }
}

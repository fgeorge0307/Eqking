package com.geofelixprimesolution.eqking.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.EqRepository

/**
 * Jetpack Glance receiver preserving the [EqVisualizerWidget] component name.
 */
class EqVisualizerWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EqVisualizerGlanceWidget()

    companion object {
        suspend fun notifyAll(context: Context) {
            EqVisualizerGlanceWidget.pushUpdate(context)
        }
    }
}

class EqVisualizerGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        EqRepository.init(context)
        val initialEnabled = EqRepository.isGlobalEqEnabled.value
        val initialPreset = EqRepository.activePresetName.value
        val initialBands = EqRepository.bands.value
        var cachedRevision = -1
        var cachedWaveform = WidgetBitmapUtils.createBoundedEqWaveform(
            context = context,
            bands = initialBands,
            maxWidthDp = 300,
            maxHeightDp = 120,
            accentColor = if (initialEnabled) WidgetUtils.ACCENT_COLOR else 0xFF888888.toInt(),
            distinctImageCount = 1
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val isEnabled = prefs[KEY_EQ_ENABLED] ?: initialEnabled
            val presetName = prefs[KEY_PRESET_NAME] ?: initialPreset
            val bands = prefs[KEY_BANDS]?.split(",")?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.isNotEmpty() } ?: initialBands
            val size = LocalSize.current

            if (revision != cachedRevision) {
                cachedRevision = revision
                cachedWaveform = WidgetBitmapUtils.createBoundedEqWaveform(
                    context = context,
                    bands = bands,
                    maxWidthDp = 300,
                    maxHeightDp = 120,
                    accentColor = if (isEnabled) WidgetUtils.ACCENT_COLOR else 0xFF888888.toInt(),
                    distinctImageCount = 1
                )
            }

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(GlanceTheme.colors.widgetBackground)
                        .clickable(actionStartActivity<MainActivity>())
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = "EQKING",
                                style = TextStyle(
                                    color = GlanceTheme.colors.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = presetName,
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(14.dp)
                                .background(
                                    if (isEnabled) GlanceTheme.colors.primaryContainer
                                    else GlanceTheme.colors.surfaceVariant
                                )
                                .clickable(actionRunCallback<ToggleEqPowerAction>())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isEnabled) "ON" else "OFF",
                                style = TextStyle(
                                    color = if (isEnabled) GlanceTheme.colors.onPrimaryContainer
                                    else GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(8.dp))

                    Image(
                        provider = ImageProvider(cachedWaveform),
                        contentDescription = context.getString(R.string.widget_eq_waveform_desc),
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight()
                    )

                    if (size.height >= 120.dp) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            BAND_LABELS.forEach { label ->
                                Box(
                                    modifier = GlanceModifier.defaultWeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            color = GlanceTheme.colors.onSurfaceVariant,
                                            fontSize = 9.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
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
            setTextViewText(android.R.id.text1, "Eqking Visualizer")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        val KEY_REVISION = intPreferencesKey("viz_eq_revision")
        val KEY_EQ_ENABLED = booleanPreferencesKey("viz_eq_enabled")
        val KEY_PRESET_NAME = stringPreferencesKey("viz_eq_preset")
        val KEY_BANDS = stringPreferencesKey("viz_eq_bands")
        private val BAND_LABELS = listOf("60", "170", "310", "600", "1K", "3K", "6K", "16K")

        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(180.dp, 80.dp),
            DpSize(250.dp, 120.dp),
            DpSize(360.dp, 180.dp)
        )

        suspend fun pushUpdate(context: Context) {
            EqRepository.init(context)
            val widget = EqVisualizerGlanceWidget()
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(EqVisualizerGlanceWidget::class.java)
            if (glanceIds.isEmpty()) return
            val enabled = EqRepository.isGlobalEqEnabled.value
            val preset = EqRepository.activePresetName.value
            val bandsCsv = EqRepository.bands.value.joinToString(",")
            for (glanceId in glanceIds) {
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
                    prefs[KEY_EQ_ENABLED] = enabled
                    prefs[KEY_PRESET_NAME] = preset
                    prefs[KEY_BANDS] = bandsCsv
                }
                widget.update(context, glanceId)
            }
        }
    }
}

package com.geofelixprimesolution.eqking.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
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
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.geofelixprimesolution.eqking.MainActivity
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState

/**
 * Jetpack Glance receiver preserving the [NowPlayingWidget] component name.
 * Replaces exported custom broadcast actions with Glance [ActionCallback]s.
 */
class NowPlayingWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingGlanceWidget()

    companion object {
        suspend fun notifyAll(context: Context) {
            NowPlayingGlanceWidget.pushUpdate(context)
        }
    }
}

class NowPlayingGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialMedia = MediaPlaybackState.nowPlaying.value
        var cachedRevision = -1
        var cachedArt = WidgetBitmapUtils.createBoundedAlbumArt(
            context = context,
            source = initialMedia.albumArt,
            maxSizeDp = 72,
            distinctImageCount = 1
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val liveMedia by MediaPlaybackState.nowPlaying.collectAsState()
            val revision = prefs[KEY_REVISION] ?: 0
            val title = prefs[KEY_TITLE]?.ifBlank { null }
                ?: liveMedia.title.ifBlank { context.getString(R.string.widget_not_playing) }
            val artist = prefs[KEY_ARTIST]?.ifBlank { null }
                ?: liveMedia.artist.ifBlank { context.getString(R.string.widget_open_music_app_hint) }
            val source = prefs[KEY_SOURCE]?.ifBlank { null }
                ?: liveMedia.sourceApp.ifBlank { context.getString(R.string.app_name) }
            val isPlaying = prefs[KEY_IS_PLAYING] ?: liveMedia.isPlaying

            if (revision != cachedRevision) {
                cachedRevision = revision
                cachedArt = WidgetBitmapUtils.createBoundedAlbumArt(
                    context = context,
                    source = liveMedia.albumArt,
                    maxSizeDp = 72,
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
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            provider = ImageProvider(cachedArt),
                            contentDescription = context.getString(R.string.widget_album_art_desc),
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.size(64.dp).cornerRadius(14.dp)
                        )

                        Spacer(modifier = GlanceModifier.width(12.dp))

                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = source.uppercase(),
                                style = TextStyle(
                                    color = GlanceTheme.colors.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = title,
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = artist,
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(8.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(40.dp)
                                .cornerRadius(20.dp)
                                .clickable(actionRunCallback<WidgetSkipPreviousAction>()),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_skip_previous),
                                contentDescription = context.getString(R.string.widget_action_previous_desc),
                                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                                modifier = GlanceModifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(16.dp))

                        Box(
                            modifier = GlanceModifier
                                .size(44.dp)
                                .cornerRadius(22.dp)
                                .background(GlanceTheme.colors.primary)
                                .clickable(actionRunCallback<WidgetPlayPauseAction>()),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                                ),
                                contentDescription = context.getString(R.string.widget_action_play_pause_desc),
                                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                                modifier = GlanceModifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(16.dp))

                        Box(
                            modifier = GlanceModifier
                                .size(40.dp)
                                .cornerRadius(20.dp)
                                .clickable(actionRunCallback<WidgetSkipNextAction>()),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_skip_next),
                                contentDescription = context.getString(R.string.widget_action_next_desc),
                                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                                modifier = GlanceModifier.size(22.dp)
                            )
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
            setTextViewText(android.R.id.text1, "Eqking Now Playing")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        val KEY_REVISION = intPreferencesKey("np_revision")
        val KEY_TITLE = stringPreferencesKey("np_title")
        val KEY_ARTIST = stringPreferencesKey("np_artist")
        val KEY_SOURCE = stringPreferencesKey("np_source")
        val KEY_IS_PLAYING = booleanPreferencesKey("np_playing")

        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(180.dp, 110.dp),
            DpSize(250.dp, 130.dp),
            DpSize(360.dp, 160.dp)
        )

        suspend fun pushUpdate(context: Context) {
            val widget = NowPlayingGlanceWidget()
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(NowPlayingGlanceWidget::class.java)
            if (glanceIds.isEmpty()) return
            val state = MediaPlaybackState.nowPlaying.value
            for (glanceId in glanceIds) {
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
                    prefs[KEY_TITLE] = state.title
                    prefs[KEY_ARTIST] = state.artist
                    prefs[KEY_SOURCE] = state.sourceApp
                    prefs[KEY_IS_PLAYING] = state.isPlaying
                }
                widget.update(context, glanceId)
            }
        }
    }
}

class WidgetPlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        MediaPlaybackState.togglePlayPause()
        WidgetUpdateManager.pushNowPlayingUpdate(context)
    }
}

class WidgetSkipNextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        MediaPlaybackState.skipNext()
        WidgetUpdateManager.pushNowPlayingUpdate(context)
    }
}

class WidgetSkipPreviousAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        MediaPlaybackState.skipPrevious()
        WidgetUpdateManager.pushNowPlayingUpdate(context)
    }
}

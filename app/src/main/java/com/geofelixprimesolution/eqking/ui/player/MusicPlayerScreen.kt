package com.geofelixprimesolution.eqking.ui.player

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import androidx.compose.ui.graphics.luminance
import com.geofelixprimesolution.eqking.ui.theme.EqMotion
import com.geofelixprimesolution.eqking.ui.theme.ensureReadableAccent
import com.geofelixprimesolution.eqking.ui.theme.pressScale
import kotlin.math.absoluteValue
import kotlin.math.sin

// ═══════════════════════════════════════════════════════════════
//  Eqking Music Player — Material 3 Expressive Edition
//  Physics-based springs · Shape morphing · Hero FAB · Mesh gradient
//  Dynamic palette · Gradient visualizer · Squishy seekbar with thumb
// ═══════════════════════════════════════════════════════════════

// ─── YouTube Music Smooth Spring Tokens ───────────────────────
private val SpringSpatialFast    = spring<Float>(dampingRatio = 0.86f, stiffness = 720f)
private val SpringSpatialHero    = spring<Float>(dampingRatio = 0.88f, stiffness = 420f)

@Immutable
data class ArtPalette(
    val dominant:     Color = Color(0xFFFF5449),
    val vibrant:      Color = Color(0xFF7038D5),
    val muted:        Color = Color(0xFF534341),
    val darkVibrant:  Color = Color(0xFF2D2221),
    val lightVibrant: Color = Color(0xFFFFDAD4),
    val onDominant:   Color = Color.White
)

@Composable
fun rememberArtPalette(bitmap: Bitmap?): ArtPalette {
    val default = remember { ArtPalette() }
    val state by produceState(initialValue = default, key1 = bitmap) {
        if (bitmap == null) { value = default; return@produceState }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val p = Palette.from(bitmap)
                .resizeBitmapArea(112 * 112)
                .maximumColorCount(16)
                .generate()
            val dom = p.getDominantColor(0xFFFF5449.toInt())
            val vibRaw = p.getVibrantColor(p.getLightVibrantColor(dom))
            val vibColor = Color(vibRaw)
            val mut = p.getMutedColor(0xFF534341.toInt())
            val dv  = p.getDarkVibrantColor(0xFF2D2221.toInt())
            val lv  = p.getLightVibrantColor(0xFFFFDAD4.toInt())
            val vibLum = (0.299 * ((vibRaw shr 16) and 0xFF) + 0.587 * ((vibRaw shr 8) and 0xFF) + 0.114 * (vibRaw and 0xFF)) / 255.0
            ArtPalette(Color(dom), vibColor, Color(mut), Color(dv), Color(lv), if (vibLum > 0.52) Color.Black else Color.White)
        }
    }
    return state
}

// ═══════════════════════════════════════════════════════════════
// COMPACT CARD — Dashboard-embedded "Now Playing" strip
// ═══════════════════════════════════════════════════════════════

@Composable
fun NowPlayingCard(
    playerViewModel: MusicPlayerViewModel = viewModel(),
    onExpandClick: () -> Unit = {}
) {
    val nowPlaying by playerViewModel.nowPlaying.collectAsState()
    val isListenerEnabled by playerViewModel.isListenerEnabled.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    LaunchedEffect(Unit) { playerViewModel.checkListenerPermission() }

    if (!isListenerEnabled) {
        PermissionCard(onGrantClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            context.startActivity(playerViewModel.getListenerSettingsIntent())
        })
        return
    }
    if (!nowPlaying.hasActiveSession || nowPlaying.title.isEmpty()) {
        IdlePlayerCard()
        return
    }

    val palette = rememberArtPalette(nowPlaying.albumArt)

    val bgStart by animateColorAsState(palette.dominant.copy(alpha = 0.18f),    tween(700), label = "bgS")
    val bgMid   by animateColorAsState(palette.vibrant.copy(alpha = 0.10f),     tween(700), label = "bgM")
    val bgEnd   by animateColorAsState(palette.darkVibrant.copy(alpha = 0.05f), tween(700), label = "bgE")
    val accentColor by animateColorAsState(palette.vibrant, tween(600), label = "acc")

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDraggingCard by remember { mutableStateOf(false) }
    val animatedOffsetState = animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (isDraggingCard) snap() else spring(0.75f, 750f),
        label = "swipe"
    )

    Card(
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = animatedOffsetState.value }
            .pointerInput(nowPlaying.canSkipNext, nowPlaying.canSkipPrevious) {
                detectHorizontalDragGestures(
                    onDragStart = { isDraggingCard = true },
                    onDragEnd = {
                        isDraggingCard = false
                        when {
                            dragOffsetX < -130f && nowPlaying.canSkipNext     -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); playerViewModel.skipNext() }
                            dragOffsetX >  130f && nowPlaying.canSkipPrevious -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); playerViewModel.skipPrevious() }
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = {
                        isDraggingCard = false
                        dragOffsetX = 0f
                    }
                ) { _, delta -> dragOffsetX = (dragOffsetX + delta).coerceIn(-200f, 200f) }
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onExpandClick)
            .semantics { contentDescription = "Now playing: ${nowPlaying.title} by ${nowPlaying.artist}. Tap to expand, swipe to skip." }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(bgStart, bgMid, bgEnd)), RoundedCornerShape(36.dp))
                .drawBehind {
                    drawCircle(color = accentColor.copy(0.10f), radius = 110.dp.toPx(), center = Offset(80.dp.toPx(), size.height / 2))
                }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    VinylDisc(bitmap = nowPlaying.albumArt, isPlaying = nowPlaying.isPlaying, size = 72.dp, vinylRingColor = palette.darkVibrant, showGrooves = true)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (nowPlaying.sourceApp.isNotEmpty()) {
                            SourceBadge(name = nowPlaying.sourceApp, accentColor = accentColor)
                            Spacer(Modifier.height(3.dp))
                        }
                        Text(nowPlaying.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(nowPlaying.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    MiniVisualizer(isPlaying = nowPlaying.isPlaying, color = accentColor, modifier = Modifier.size(24.dp, 28.dp))
                    Spacer(Modifier.width(8.dp))
                    val ppInteraction = remember { MutableInteractionSource() }
                    val ppPressed by ppInteraction.collectIsPressedAsState()
                    val ppScaleState = animateFloatAsState(if (ppPressed) 0.88f else 1f, SpringSpatialFast, label = "ppScaleC")
                    Surface(
                        shape = CircleShape,
                        color = accentColor,
                        modifier = Modifier
                            .size(50.dp)
                            .graphicsLayer {
                                val s = ppScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                            .clickable(interactionSource = ppInteraction, indication = null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerViewModel.togglePlayPause()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Crossfade(targetState = nowPlaying.isPlaying, animationSpec = tween(200), label = "pp") { p ->
                                Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (p) "Pause" else "Play", tint = palette.onDominant, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
                IsolatedCompactProgressBlock(playerViewModel, nowPlaying, accentColor)
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// EXPANDED PLAYER — Full-screen M3 Expressive experience
// ═══════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedPlayerSheet(
    playerViewModel: MusicPlayerViewModel = viewModel(),
    bottomInset: Dp = 24.dp,
    onDismiss: () -> Unit
) {
    val nowPlaying by playerViewModel.nowPlaying.collectAsState()
    val haptic = LocalHapticFeedback.current
    val palette = rememberArtPalette(nowPlaying.albumArt)
    val context = LocalContext.current

    val defaultStation = remember { com.geofelixprimesolution.eqking.network.RadioRepository.CURATED_STREAMS.first() }
    val displayTitle = nowPlaying.title.ifEmpty { defaultStation.name }
    val displayArtist = if (nowPlaying.title.isEmpty()) {
        "${defaultStation.countryFlag} ${defaultStation.country} • Ready to stream"
    } else {
        nowPlaying.artist.ifEmpty { "Live Audio Stream" }
    }
    val effectivePlaylist = remember(nowPlaying.playlist) {
        if (nowPlaying.playlist.isNotEmpty()) {
            nowPlaying.playlist
        } else {
            com.geofelixprimesolution.eqking.network.RadioRepository.CURATED_STREAMS.map {
                com.geofelixprimesolution.eqking.audio.PlaylistItem(it.name, "${it.countryFlag} ${it.country}".trim())
            }
        }
    }

    var isLiked by remember(nowPlaying.title) { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }

    val audioPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) com.geofelixprimesolution.eqking.audio.LocalMediaController.playUris(context, uris) }

    val libraryViewModel = viewModel<com.geofelixprimesolution.eqking.ui.library.LibraryViewModel>(
        factory = com.geofelixprimesolution.eqking.ui.library.LibraryViewModel.Factory(context)
    )
    val playlists by libraryViewModel.playlists.collectAsState()
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }

    if (showAddToPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylistDialog = false },
            title = { Text("Add to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text("No playlists yet. Create one in the Library tab.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(
                            items = playlists,
                            key = { it.id },
                            contentType = { "playlist_picker_row" }
                        ) { pl ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        val track = com.geofelixprimesolution.eqking.audio.LibraryTrack(
                                            id = 0L, title = displayTitle, artist = displayArtist,
                                            albumId = 0L, album = nowPlaying.album,
                                            durationMs = nowPlaying.durationMs, uri = android.net.Uri.EMPTY
                                        )
                                        libraryViewModel.addTrackToPlaylist(pl.id, track)
                                        showAddToPlaylistDialog = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAddToPlaylistDialog = false }) { Text("Cancel") } }
        )
    }

    // M3 Effects springs for palette (no overshoot — colour/opacity)
    val dominantAnim by animateColorAsState(palette.dominant, tween(700), label = "dom")
    val vibrantAnim  by animateColorAsState(
        targetValue = palette.vibrant.ensureReadableAccent(isDarkBackground = true),
        animationSpec = tween(700),
        label = "vib"
    )
    val darkAnim     by animateColorAsState(palette.darkVibrant, tween(700), label = "dark")
    val lightAnim    by animateColorAsState(palette.lightVibrant.copy(alpha = 0.4f), tween(900), label = "light")

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var isDraggingDismiss by remember { mutableStateOf(false) }
    val animDismissDragYState = animateFloatAsState(
        targetValue = dismissDragY,
        animationSpec = if (isDraggingDismiss) snap() else spring(dampingRatio = 0.78f, stiffness = 750f),
        label = "fullPlayerDismissDragY"
    )

    val playerBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = playerBackState,
        isBackEnabled = true,
        onBackCompleted = onDismiss
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val dy = animDismissDragYState.value.coerceAtLeast(0f)
                val backTransition = playerBackState.transitionState
                val backEvent = (backTransition as? NavigationEventTransitionState.InProgress)?.latestEvent
                val backProgress = backEvent?.progress ?: 0f
                val backShiftX = when (backEvent?.swipeEdge) {
                    NavigationEvent.EDGE_RIGHT -> -backProgress * size.width * 0.06f
                    else -> backProgress * size.width * 0.06f
                }
                translationX = backShiftX
                translationY = dy
                alpha = (1f - (dy / 720f).coerceIn(0f, 0.75f)) * (1f - backProgress * 0.15f)
                val s = (1f - (dy / 3200f).coerceIn(0f, 0.08f)) * (1f - backProgress * 0.08f)
                scaleX = s
                scaleY = s
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDraggingDismiss = true },
                    onDragEnd = {
                        isDraggingDismiss = false
                        if (dismissDragY > 140f) {
                            onDismiss()
                        }
                        dismissDragY = 0f
                    },
                    onDragCancel = {
                        isDraggingDismiss = false
                        dismissDragY = 0f
                    }
                ) { _, delta ->
                    dismissDragY = (dismissDragY + delta).coerceIn(0f, 900f)
                }
            }
            .background(Color(0xFF06060B))
            .background(
                Brush.verticalGradient(
                    0.00f to dominantAnim.copy(alpha = 0.52f),
                    0.34f to darkAnim.copy(alpha = 0.88f),
                    0.68f to Color(0xFF0A0A12).copy(alpha = 0.96f),
                    1.00f to Color(0xFF050508)
                )
            )
            .drawWithCache {
                val w = size.width
                val h = size.height
                val topLeftCenter = Offset(w * 0.25f, h * 0.18f)
                val topLeftRadius = (w * 0.55f).coerceAtLeast(1f)
                val topLeftBrush = Brush.radialGradient(
                    colors = listOf(vibrantAnim.copy(alpha = 0.16f), Color.Transparent),
                    center = topLeftCenter,
                    radius = topLeftRadius
                )
                val rightCenter = Offset(w * 0.78f, h * 0.35f)
                val rightRadius = (w * 0.48f).coerceAtLeast(1f)
                val rightBrush = Brush.radialGradient(
                    colors = listOf(dominantAnim.copy(alpha = 0.12f), Color.Transparent),
                    center = rightCenter,
                    radius = rightRadius
                )
                onDrawBehind {
                    drawCircle(brush = topLeftBrush, radius = topLeftRadius, center = topLeftCenter)
                    drawCircle(brush = rightBrush, radius = rightRadius, center = rightCenter)
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val useTwoPane = (maxWidth >= 600.dp && maxWidth > maxHeight) || maxHeight < 520.dp
        val contentMaxWidth = if (useTwoPane) 960.dp else 560.dp
        val horizontalPad = if (maxWidth < 380.dp) 16.dp else 24.dp
        val portraitArtExpanded = (maxHeight * 0.30f).coerceIn(140.dp, 256.dp)
        val portraitArtCompact = (maxHeight * 0.16f).coerceIn(104.dp, 136.dp)
        val twoPaneArtSize = (maxHeight * 0.54f).coerceIn(136.dp, 220.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = contentMaxWidth)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = horizontalPad)
                .padding(bottom = bottomInset),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .background(Color.White.copy(0.32f), RoundedCornerShape(2.dp))
                    .clickable { onDismiss() }
            )
            Spacer(Modifier.height(8.dp))

            // Top bar with Swipe-down Close button + Source pill + Open Audio button
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = Color.White.copy(0.10f), modifier = Modifier.size(48.dp)) {
                    IconButton(
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onDismiss() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close Full Screen Player", tint = Color.White.copy(0.9f), modifier = Modifier.size(24.dp))
                    }
                }
                val badgeSource = nowPlaying.sourceApp.ifEmpty { "Eqking Studio Player" }
                AnimatedVisibility(visible = appeared, enter = fadeIn(tween(400, 200)) + slideInVertically { -20 }, modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(20.dp), color = Color.White.copy(0.10f)) {
                            Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    if (nowPlaying.isLiveStream || nowPlaying.title.isEmpty()) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = vibrantAnim,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(badgeSource, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                AnimatedVisibility(visible = appeared, enter = fadeIn(tween(400, 300)) + slideInVertically { -20 }) {
                    Surface(shape = CircleShape, color = Color.White.copy(0.10f), modifier = Modifier.size(48.dp)) {
                        IconButton(
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); audioPickerLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Load Local Audio", tint = Color.White.copy(0.9f), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (useTwoPane) {
                // ── Wide / Compact-Height Two-Pane: album art left, scrollable controls right ──
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Album Art
                    AnimatedVisibility(
                        visible = appeared,
                        enter = fadeIn(tween(220, easing = EqMotion.YtmDecelerateEasing)) +
                            scaleIn(initialScale = 0.92f, animationSpec = SpringSpatialHero)
                    ) {
                        ShapeMorphAlbumArt(
                            bitmap = nowPlaying.albumArt,
                            isPlaying = nowPlaying.isPlaying,
                            size = twoPaneArtSize,
                            glowColor = vibrantAnim,
                            shadowColor = palette.darkVibrant,
                            onSwipeNext = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipNext()
                            },
                            onSwipePrev = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipPrevious()
                            }
                        )
                    }
                    // Right: Track info + progress + controls
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AnimatedVisibility(
                            visible = appeared,
                            enter = fadeIn(tween(220, 40, easing = EqMotion.YtmDecelerateEasing)) +
                                slideInVertically(animationSpec = EqMotion.SpatialOffset) { 24 }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AnimatedContent(
                                        targetState = displayTitle to displayArtist,
                                        transitionSpec = { EqMotion.metadataSlideTransition() },
                                        label = "landscapeFullTitle"
                                    ) { (title, artist) ->
                                        Column {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
                                                color = Color.White,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = artist,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = Color.White.copy(0.68f),
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                val likeScaleLState = animateFloatAsState(
                                    targetValue = if (isLiked) 1.2f else 1f,
                                    animationSpec = EqMotion.SpatialBouncy,
                                    label = "likeScaleL"
                                )
                                IconButton(onClick = { isLiked = !isLiked }, modifier = Modifier.size(48.dp)) {
                                    Icon(
                                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Like",
                                        tint = if (isLiked) vibrantAnim else Color.White.copy(0.7f),
                                        modifier = Modifier.graphicsLayer {
                                            val s = likeScaleLState.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                    )
                                }
                                IconButton(onClick = { showAddToPlaylistDialog = true }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Add to Playlist", tint = Color.White.copy(0.7f))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        AnimatedVisibility(
                            visible = appeared && nowPlaying.isPlaying,
                            enter = fadeIn(tween(300, 80)),
                            exit  = fadeOut(tween(200))
                        ) {
                            GradientVisualizerBars(
                                colorFrom = dominantAnim, colorTo = vibrantAnim,
                                modifier = Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 4.dp)
                            )
                        }
                        IsolatedExpandedProgressBlock(playerViewModel, nowPlaying, vibrantAnim)
                        Spacer(Modifier.height(12.dp))
                        AnimatedVisibility(
                            visible = appeared,
                            enter = fadeIn(tween(240, 80, easing = EqMotion.YtmDecelerateEasing)) +
                                slideInVertically(animationSpec = EqMotion.SpatialOffset) { 30 }
                        ) {
                            TransportControlsBar(
                                nowPlaying = nowPlaying,
                                vibrantColor = vibrantAnim,
                                onColor = if (vibrantAnim.luminance() > 0.5f) Color.Black else Color.White,
                                haptic = haptic,
                                playerViewModel = playerViewModel
                            )
                        }
                    }
                }
            } else {
                // ── Portrait: Responsive Full-Screen Player Layout ──
                val heroArtSize by animateDpAsState(
                    targetValue = if (showQueue) portraitArtCompact else portraitArtExpanded,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                    label = "fullPlayerHeroArtSize"
                )

                if (!showQueue) {
                    Spacer(Modifier.weight(0.45f))
                } else {
                    Spacer(Modifier.height(10.dp))
                }

                // ── HERO: Shape-Morphing Album Art / Vinyl Stage ──
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(220, easing = EqMotion.YtmDecelerateEasing)) +
                        scaleIn(initialScale = 0.92f, animationSpec = SpringSpatialHero)
                ) {
                    ShapeMorphAlbumArt(
                        bitmap = nowPlaying.albumArt,
                        isPlaying = nowPlaying.isPlaying,
                        size = heroArtSize,
                        glowColor = vibrantAnim,
                        shadowColor = palette.darkVibrant,
                        onSwipeNext = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            playerViewModel.skipNext()
                        },
                        onSwipePrev = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            playerViewModel.skipPrevious()
                        }
                    )
                }

                if (!showQueue) {
                    Spacer(Modifier.weight(0.45f))
                } else {
                    Spacer(Modifier.height(12.dp))
                }

                // ── Track Info — Balanced Symmetric Row (Like | Centered Title | Add to Playlist) ──
                var titleSwipeX by remember { mutableFloatStateOf(0f) }
                var isDraggingFullTitle by remember { mutableStateOf(false) }
                val animTitleSwipeXState = animateFloatAsState(
                    targetValue = titleSwipeX,
                    animationSpec = if (isDraggingFullTitle) snap() else EqMotion.SpatialStandard,
                    label = "fullTitleSwipeX"
                )
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(220, 40, easing = EqMotion.YtmDecelerateEasing)) +
                        slideInVertically(animationSpec = EqMotion.SpatialOffset) { 24 }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationX = animTitleSwipeXState.value }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = { isDraggingFullTitle = true },
                                    onDragEnd = {
                                        isDraggingFullTitle = false
                                        when {
                                            titleSwipeX < -60f -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                playerViewModel.skipNext()
                                            }
                                            titleSwipeX > 60f -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                playerViewModel.skipPrevious()
                                            }
                                        }
                                        titleSwipeX = 0f
                                    },
                                    onDragCancel = {
                                        isDraggingFullTitle = false
                                        titleSwipeX = 0f
                                    }
                                ) { _, delta ->
                                    titleSwipeX = (titleSwipeX + delta).coerceIn(-120f, 120f)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val likeScalePState = animateFloatAsState(
                            targetValue = if (isLiked) 1.22f else 1f,
                            animationSpec = EqMotion.SpatialBouncy,
                            label = "likeScaleP"
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isLiked = !isLiked
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like Track",
                                tint = if (isLiked) vibrantAnim else Color.White.copy(0.65f),
                                modifier = Modifier.graphicsLayer {
                                    val s = likeScalePState.value
                                    scaleX = s
                                    scaleY = s
                                }
                            )
                        }

                        AnimatedContent(
                            targetState = displayTitle to displayArtist,
                            transitionSpec = { EqMotion.metadataSlideTransition() },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            label = "portraitFullTitle"
                        ) { (title, artist) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        IconButton(
                            onClick = { showAddToPlaylistDialog = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Add to Playlist",
                                tint = Color.White.copy(0.75f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // ── Gradient Frequency Visualizer ──
                AnimatedVisibility(
                    visible = appeared && nowPlaying.isPlaying && !showQueue,
                    enter = fadeIn(tween(500, 200)) + expandVertically(),
                    exit  = fadeOut(tween(250)) + shrinkVertically()
                ) {
                    GradientVisualizerBars(
                        colorFrom = dominantAnim, colorTo = vibrantAnim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 8.dp)
                    )
                }

                Spacer(Modifier.height(8.dp))

                // ── Seekbar / Live Stream Status ──
                IsolatedExpandedProgressBlock(playerViewModel, nowPlaying, vibrantAnim)

                Spacer(Modifier.height(16.dp))

                // ── Transport Controls in frosted-glass pill ──
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(400, 400)) + slideInVertically(animationSpec = spring(dampingRatio = 0.55f, stiffness = 400f)) { 50 }
                ) {
                    TransportControlsBar(
                        nowPlaying = nowPlaying,
                        vibrantColor = vibrantAnim,
                        onColor = if (vibrantAnim.luminance() > 0.5f) Color.Black else Color.White,
                        haptic = haptic,
                        playerViewModel = playerViewModel
                    )
                }

                Spacer(Modifier.height(12.dp))

                // ── Up Next / Live Station Queue Drawer Toggle ──
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showQueue = !showQueue
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = Color.White.copy(0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (showQueue) "Hide Up Next Queue" else "Up Next Queue (${effectivePlaylist.size})",
                            color = Color.White.copy(0.85f),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        val queueChevronRotState = animateFloatAsState(
                            targetValue = if (showQueue) 180f else 0f,
                            animationSpec = EqMotion.SpatialFast,
                            label = "queueChevronRot"
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = Color.White.copy(0.7f),
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = queueChevronRotState.value }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showQueue,
                    enter = expandVertically(spring(0.65f, 380f)) + fadeIn(),
                    exit = shrinkVertically(tween(220)) + fadeOut(),
                    modifier = Modifier.weight(1f, fill = true)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(
                            items = effectivePlaylist,
                            key = { idx, track -> "${idx}_${track.title}" },
                            contentType = { _, _ -> "queue_item" }
                        ) { idx, track ->
                            val isCurrent = idx == nowPlaying.currentPlaylistIndex && nowPlaying.title.isNotEmpty()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isCurrent) vibrantAnim.copy(0.22f) else Color.White.copy(0.07f),
                                border = if (isCurrent) androidx.compose.foundation.BorderStroke(1.dp, vibrantAnim.copy(0.5f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (nowPlaying.isLiveStream || nowPlaying.title.isEmpty()) {
                                            com.geofelixprimesolution.eqking.audio.LocalMediaController.playQueueIndex(idx)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${idx + 1}",
                                        color = if (isCurrent) vibrantAnim else Color.White.copy(0.35f),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            track.title,
                                            color = if (isCurrent) Color.White else Color.White.copy(0.85f),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (track.artist.isNotEmpty()) {
                                            Text(
                                                track.artist,
                                                color = Color.White.copy(0.5f),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isCurrent) {
                                        Spacer(Modifier.width(8.dp))
                                        MiniVisualizer(
                                            isPlaying = nowPlaying.isPlaying,
                                            color = vibrantAnim,
                                            modifier = Modifier.size(16.dp, 18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// TRANSPORT CONTROLS BAR — Frosted glass pill (M3 containment)
// ═══════════════════════════════════════════════════════════════

@Composable
fun TransportControlsBar(
    nowPlaying: com.geofelixprimesolution.eqking.audio.NowPlayingInfo,
    vibrantColor: Color,
    onColor: Color,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    playerViewModel: MusicPlayerViewModel
) {
    val prevEnabled = nowPlaying.canSkipPrevious || nowPlaying.isLiveStream || nowPlaying.title.isEmpty()
    val nextEnabled = nowPlaying.canSkipNext || nowPlaying.isLiveStream || nowPlaying.title.isEmpty()

    Surface(
        shape = RoundedCornerShape(48.dp),
        color = Color.White.copy(0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(48.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shuffle
            val shuffleActive = nowPlaying.isShuffleEnabled
            val shuffleScaleState = animateFloatAsState(if (shuffleActive) 1.15f else 1f, SpringSpatialFast, label = "shuf")
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playerViewModel.toggleShuffle()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleActive) vibrantColor else Color.White.copy(0.55f),
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = shuffleScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                )
            }
            // Previous
            val prevInteraction = remember { MutableInteractionSource() }
            val prevPressed by prevInteraction.collectIsPressedAsState()
            val prevScaleState = animateFloatAsState(if (prevPressed) 0.82f else if (prevEnabled) 1f else 0.7f, SpringSpatialFast, label = "prev")
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer {
                        val s = prevScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .clickable(interactionSource = prevInteraction, indication = null, enabled = prevEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        playerViewModel.skipPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = if (prevEnabled) Color.White else Color.White.copy(0.25f),
                    modifier = Modifier.size(32.dp)
                )
            }
            // Hero Play/Pause
            HeroPlayPauseFab(
                isPlaying = nowPlaying.isPlaying,
                vibrantColor = vibrantColor,
                onColor = onColor,
                haptic = haptic,
                onClick = { playerViewModel.togglePlayPause() }
            )
            // Next
            val nextInteraction = remember { MutableInteractionSource() }
            val nextPressed by nextInteraction.collectIsPressedAsState()
            val nextScaleState = animateFloatAsState(if (nextPressed) 0.82f else if (nextEnabled) 1f else 0.7f, SpringSpatialFast, label = "next")
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer {
                        val s = nextScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .clickable(interactionSource = nextInteraction, indication = null, enabled = nextEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        playerViewModel.skipNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = if (nextEnabled) Color.White else Color.White.copy(0.25f),
                    modifier = Modifier.size(32.dp)
                )
            }
            // Repeat
            val repeatActive = nowPlaying.repeatMode != 0
            val repeatOne    = nowPlaying.repeatMode == 1
            val repeatScaleState = animateFloatAsState(if (repeatActive) 1.15f else 1f, SpringSpatialFast, label = "rep")
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    playerViewModel.toggleRepeat()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatActive) vibrantColor else Color.White.copy(0.55f),
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            val s = repeatScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// HERO PLAY/PAUSE FAB — M3 Expressive crown moment
// Spring bounce on press, breathing glow rings when playing
// ═══════════════════════════════════════════════════════════════

@Composable
fun HeroPlayPauseFab(
    isPlaying: Boolean,
    vibrantColor: Color,
    onColor: Color,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(if (isPressed) 0.86f else 1f, SpringSpatialHero, label = "heroScale")
    val innerGlowAlphaState = animateFloatAsState(if (isPlaying) 0.36f else 0.14f, tween(350), label = "ig")
    val outerGlowAlphaState = animateFloatAsState(if (isPlaying) 0.14f else 0.04f, tween(400), label = "og")

    Box(
        modifier = Modifier
            .size(76.dp)
            .graphicsLayer {
                scaleX = scaleState.value
                scaleY = scaleState.value
            }
            .drawBehind {
                drawCircle(vibrantColor.copy(alpha = outerGlowAlphaState.value), radius = size.minDimension / 2f + 12.dp.toPx())
                drawCircle(vibrantColor.copy(alpha = innerGlowAlphaState.value), radius = size.minDimension / 2f + 5.dp.toPx())
            }
            .background(Brush.radialGradient(0f to vibrantColor, 0.7f to vibrantColor, 1f to vibrantColor.copy(0.78f)), CircleShape)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = { EqMotion.iconMorphTransition() },
            label = "heroFabPlayPauseMorph"
        ) { playing ->
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = onColor,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// SHAPE-MORPHING ALBUM ART — M3 Expressive shape tactic
// ═══════════════════════════════════════════════════════════════

@Composable
fun ShapeMorphAlbumArt(
    bitmap: Bitmap?,
    isPlaying: Boolean,
    size: Dp,
    glowColor: Color,
    shadowColor: Color,
    onSwipeNext: () -> Unit = {},
    onSwipePrev: () -> Unit = {}
) {
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDraggingHeroArt by remember { mutableStateOf(false) }
    val animDragXState = animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (isDraggingHeroArt) snap() else spring(dampingRatio = 0.78f, stiffness = 750f),
        label = "shapeMorphSwipeX"
    )
    val scaleState = animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "albumScale"
    )
    val activeGlowAlphaState = animateFloatAsState(if (isPlaying) 0.24f else 0.10f, tween(400), label = "activeGlow")
    val artShape = remember { RoundedCornerShape(32.dp) }

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                val dx = animDragXState.value
                val sc = scaleState.value
                scaleX = sc
                scaleY = sc
                translationX = dx
                rotationZ = (dx / 28f).coerceIn(-6f, 6f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDraggingHeroArt = true },
                    onDragEnd = {
                        isDraggingHeroArt = false
                        when {
                            dragOffsetX < -65f -> onSwipeNext()
                            dragOffsetX > 65f -> onSwipePrev()
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = {
                        isDraggingHeroArt = false
                        dragOffsetX = 0f
                    }
                ) { _, delta ->
                    dragOffsetX = (dragOffsetX + delta).coerceIn(-160f, 160f)
                }
            }
            .drawBehind {
                val glow = activeGlowAlphaState.value
                drawCircle(glowColor.copy(alpha = glow * 0.55f), radius = size.toPx() / 2f + 18.dp.toPx())
                drawCircle(glowColor.copy(alpha = glow * 0.22f), radius = size.toPx() / 2f + 36.dp.toPx())
            }
            .shadow(elevation = 24.dp, shape = artShape, spotColor = shadowColor, ambientColor = shadowColor)
            .clip(artShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        glowColor.copy(alpha = 0.28f),
                        Color(0xFF14141E),
                        Color(0xFF0A0A10)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val heroImageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
        if (heroImageBitmap != null) {
            Image(
                bitmap = heroImageBitmap,
                contentDescription = "Album Art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                VinylDisc(
                    bitmap = null,
                    isPlaying = isPlaying,
                    size = size * 0.76f,
                    vinylRingColor = Color(0xFF1C1C24),
                    showGrooves = true
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// ANIMATED AMBIENT ORBS — M3 fluid motion background
// ═══════════════════════════════════════════════════════════════

@Composable
fun AnimatedAmbientOrbs(color1: Color, color2: Color, color3: Color, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "orbs")
    val o1xState = inf.animateFloat(0.1f, 0.4f, infiniteRepeatable(tween(7000,    easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o1x")
    val o1yState = inf.animateFloat(0.0f, 0.3f, infiniteRepeatable(tween(9000,    easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o1y")
    val o2xState = inf.animateFloat(0.6f, 0.9f, infiniteRepeatable(tween(8500, 1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o2x")
    val o2yState = inf.animateFloat(0.1f, 0.5f, infiniteRepeatable(tween(6500,    easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o2y")
    val o3xState = inf.animateFloat(0.3f, 0.7f, infiniteRepeatable(tween(11000, 600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o3x")
    val o3yState = inf.animateFloat(0.4f, 0.8f, infiniteRepeatable(tween(8000,  300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "o3y")
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height; val r = (w * 0.45f).coerceAtLeast(1f)
        val c1 = Offset(w * o1xState.value, h * o1yState.value)
        val c2 = Offset(w * o2xState.value, h * o2yState.value)
        val c3 = Offset(w * o3xState.value, h * o3yState.value)
        drawCircle(Brush.radialGradient(listOf(color1.copy(0.18f), Color.Transparent), c1, r),         r,         c1, blendMode = BlendMode.Screen)
        drawCircle(Brush.radialGradient(listOf(color2.copy(0.14f), Color.Transparent), c2, r * 0.8f),  r * 0.8f,  c2, blendMode = BlendMode.Screen)
        drawCircle(Brush.radialGradient(listOf(color3.copy(0.10f), Color.Transparent), c3, r * 0.6f),  r * 0.6f,  c3, blendMode = BlendMode.Screen)
    }
}

// ═══════════════════════════════════════════════════════════════
// VINYL DISC — Spinning album art in a vinyl record
// ═══════════════════════════════════════════════════════════════

@Composable
fun VinylDisc(
    bitmap: Bitmap?,
    isPlaying: Boolean,
    size: Dp,
    vinylRingColor: Color = Color(0xFF1A1A1A),
    showGrooves: Boolean = false
) {
    val rotationState: State<Float>? = if (isPlaying) {
        val inf = rememberInfiniteTransition(label = "vinyl")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
            label = "vinylSpin"
        )
    } else null
    val discBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val sheenBrush = remember {
        Brush.linearGradient(listOf(Color.White.copy(0.07f), Color.Transparent, Color.White.copy(0.03f)))
    }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = rotationState?.value ?: 0f },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = vinylRingColor)
            if (showGrooves) {
                for (i in 1..8) {
                    val rad = (this.size.minDimension / 2f) * (0.42f + i * 0.065f)
                    if (rad < this.size.minDimension / 2f * 0.96f) {
                        drawCircle(Color.White.copy(0.035f), radius = rad, style = Stroke(0.8f))
                    }
                }
            }
            drawCircle(sheenBrush, radius = this.size.minDimension / 2f)
        }
        val artSize = size * 0.55f
        Box(modifier = Modifier.size(artSize).clip(CircleShape), contentAlignment = Alignment.Center) {
            if (discBitmap != null) {
                Image(discBitmap, contentDescription = "Album art", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(0.4f), modifier = Modifier.size(artSize * 0.35f))
                }
            }
            Box(modifier = Modifier.size(8.dp).background(vinylRingColor.copy(0.6f), CircleShape))
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// SEEKBAR WITH THUMB — Interactive M3 squishy seekbar
// ═══════════════════════════════════════════════════════════════

@Composable
fun SeekbarWithThumb(
    progress: Float,
    accentColor: Color,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    // PERF: progress already ticks smoothly at ~30fps from the ViewModel; wrapping it in
    // animateFloatAsState launched a new animation coroutine on every tick.
    val animatedProgressState = rememberUpdatedState(progress.coerceIn(0f, 1f))
    val trackHeightState = animateFloatAsState(if (isDragging) 20f else 10f, spring(0.75f, 700f), label = "trackH")
    val thumbRadiusState = animateFloatAsState(if (isDragging) 12f else 8f, spring(0.75f, 600f), label = "thumbR")
    val unplayed = Color.White.copy(0.15f)
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { isDragging = true; tryAwaitRelease(); isDragging = false },
                    onTap = { offset -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSeek((offset.x / size.width).coerceIn(0f, 1f)) }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                ) { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val animProgress = animatedProgressState.value
        val trackHeight = trackHeightState.value
        val thumbRadius = thumbRadiusState.value
        val cy = size.height / 2f
        val ty = cy - trackHeight / 2f
        drawRoundRect(color = unplayed, topLeft = Offset(0f, ty), size = Size(size.width, trackHeight), cornerRadius = CornerRadius(trackHeight / 2, trackHeight / 2))
        val fw = animProgress * size.width
        if (fw > 0f) {
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(0f, ty), size = Size(fw, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2, trackHeight / 2)
            )
        }
        val tx = fw.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
        drawCircle(Color.White, thumbRadius, Offset(tx, cy))
        drawCircle(accentColor, thumbRadius * 0.45f, Offset(tx, cy))
    }
}

// ═══════════════════════════════════════════════════════════════
// WAVEFORM PROGRESS BAR — compact card
// ═══════════════════════════════════════════════════════════════

@Composable
fun WaveformProgressBar(progress: Float, accentColor: Color, modifier: Modifier = Modifier) {
    val animProgState = rememberUpdatedState(progress.coerceIn(0f, 1f))
    val unplayed = MaterialTheme.colorScheme.onSurface.copy(0.12f)
    Canvas(modifier = modifier) {
        val animProg = animProgState.value
        val barCount = 32
        val gap = 2.5.dp.toPx()
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val maxH = size.height * 0.85f
        for (i in 0 until barCount) {
            val seed = (i * 7 + 3) % 13
            val barH = maxH * (0.2f + seed / 13f * 0.8f)
            val x = i * (barWidth + gap)
            val col = if ((i + 0.5f) / barCount <= animProg) accentColor else unplayed
            drawRoundRect(color = col, topLeft = Offset(x, (size.height - barH) / 2), size = Size(barWidth, barH), cornerRadius = CornerRadius(barWidth / 2, barWidth / 2))
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// GRADIENT VISUALIZER BARS — zero-allocation draw-phase spectrum
// ═══════════════════════════════════════════════════════════════

@Composable
fun GradientVisualizerBars(colorFrom: Color, colorTo: Color, modifier: Modifier = Modifier, barCount: Int = 28) {
    val inf = rememberInfiniteTransition(label = "specViz")
    val phaseState = inf.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "vizPhase"
    )
    val barBrush = remember(colorFrom, colorTo) {
        Brush.verticalGradient(listOf(colorTo, colorFrom))
    }
    val reflectionColor = remember(colorFrom) { colorFrom.copy(alpha = 0.14f) }

    Canvas(modifier = modifier) {
        val phase = phaseState.value
        val gap = 2.5.dp.toPx()
        val bw = (size.width - gap * (barCount - 1)) / barCount
        val halfH = size.height / 2f
        val radius = CornerRadius(bw / 2f, bw / 2f)
        for (i in 0 until barCount) {
            val n = i.toFloat() / barCount
            val w1 = sin(n * 4f * Math.PI.toFloat() + phase).absoluteValue
            val w2 = sin(n * 7f * Math.PI.toFloat() - phase * 1.3f).absoluteValue * 0.6f
            val w3 = sin(n * 2.5f * Math.PI.toFloat() + phase * 0.7f).absoluteValue * 0.3f
            val combined = ((w1 + w2 + w3) / 1.9f).coerceIn(0.06f, 1f)
            val barH = halfH * combined
            val x = i * (bw + gap)
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, halfH - barH),
                size = Size(bw, barH),
                cornerRadius = radius
            )
            drawRoundRect(
                color = reflectionColor,
                topLeft = Offset(x, halfH),
                size = Size(bw, barH * 0.38f),
                cornerRadius = radius
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// MINI VISUALIZER — Animated frequency bars (only ticks when playing!)
// ═══════════════════════════════════════════════════════════════

@Composable
fun MiniVisualizer(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    if (!isPlaying) {
        Canvas(modifier = modifier) {
            val gap = 2.dp.toPx()
            val bw = (size.width - gap * 3) / 4f
            val bh = size.height * 0.18f
            val radius = CornerRadius(bw / 2f, bw / 2f)
            val barColor = color.copy(alpha = 0.55f)
            for (i in 0 until 4) {
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(i * (bw + gap), size.height - bh),
                    size = Size(bw, bh),
                    cornerRadius = radius
                )
            }
        }
        return
    }

    val inf = rememberInfiniteTransition(label = "miniViz")
    val phaseState = inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "mvPhase"
    )
    val barColor = remember(color) { color.copy(alpha = 0.85f) }

    Canvas(modifier = modifier) {
        val phase = phaseState.value
        val gap = 2.dp.toPx()
        val bw = (size.width - gap * 3) / 4f
        val radius = CornerRadius(bw / 2f, bw / 2f)
        for (i in 0 until 4) {
            val wave = (sin(phase + i * 1.45f) * 0.35f + 0.6f).coerceIn(0.22f, 1f)
            val bh = size.height * wave
            drawRoundRect(
                color = barColor,
                topLeft = Offset(i * (bw + gap), size.height - bh),
                size = Size(bw, bh),
                cornerRadius = radius
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// SOURCE BADGE
// ═══════════════════════════════════════════════════════════════

@Composable
fun SourceBadge(name: String, accentColor: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = accentColor.copy(0.12f), modifier = Modifier.padding(bottom = 2.dp)) {
        Text(text = name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp), color = accentColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
    }
}

// ═══════════════════════════════════════════════════════════════
// PERMISSION CARD
// ═══════════════════════════════════════════════════════════════

@Composable
fun PermissionCard(onGrantClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "permPulse")
    val glowAlphaState = inf.animateFloat(0.05f, 0.16f, infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(0.7f)),
        modifier = Modifier.fillMaxWidth().drawBehind {
            drawRoundRect(Color(0xFF006C5B).copy(glowAlphaState.value), cornerRadius = CornerRadius(32.dp.toPx()), size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()))
        }
    ) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiary.copy(0.15f), modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Control Your Music", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onTertiaryContainer, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("Grant notification access to control Spotify, YouTube Music, Deezer and more \u2014 right from Eqking.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(0.65f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.height(18.dp))
            Button(onClick = onGrantClick, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary), modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Grant Access", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// IDLE CARD — Ambient state when no music is active
// ═══════════════════════════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdlePlayerCard() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val inf = rememberInfiniteTransition(label = "idlePulse")
    val noteAlphaState = inf.animateFloat(0.2f, 0.5f, infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "idleNote")
    val audioPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) com.geofelixprimesolution.eqking.audio.LocalMediaController.playUris(context, uris)
    }
    Card(shape = RoundedCornerShape(32.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(0.35f)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { alpha = noteAlphaState.value }
                )
                Spacer(Modifier.width(12.dp))
                Text("Play music from any app to control it here", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.65f))
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickLaunchButton("Apple Music", "com.apple.android.music", context, haptic)
                QuickLaunchButton("Spotify", "com.spotify.music", context, haptic)
                QuickLaunchButton("YT Music", "com.google.android.apps.youtube.music", context, haptic)
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); audioPickerLauncher.launch(arrayOf("audio/*")) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Play Local Audio Files", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
fun QuickLaunchButton(text: String, packageName: String, context: android.content.Context, haptic: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(0.3f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                if (intent != null) { context.startActivity(intent) } else {
                    try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())) }
                    catch (_: android.content.ActivityNotFoundException) { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri())) }
                }
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// UTILITIES
// ═══════════════════════════════════════════════════════════════

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    return "${totalSec / 60}:${(totalSec % 60).toString().padStart(2, '0')}"
}

@Composable
fun IsolatedCompactProgressBlock(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: com.geofelixprimesolution.eqking.audio.NowPlayingInfo,
    accentColor: Color
) {
    val pos by playerViewModel.currentPositionMs.collectAsState()
    if (nowPlaying.isLiveStream) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFF0033)))
                Text("LIVE STREAM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accentColor)
            }
            Text(nowPlaying.sourceApp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f))
        }
    } else if (nowPlaying.durationMs > 0) {
        Spacer(Modifier.height(10.dp))
        WaveformProgressBar(progress = (pos.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f), accentColor = accentColor, modifier = Modifier.fillMaxWidth().height(22.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(pos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.5f))
            Text(formatDuration(nowPlaying.durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.5f))
        }
    }
}

@Composable
fun IsolatedExpandedProgressBlock(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: com.geofelixprimesolution.eqking.audio.NowPlayingInfo,
    vibrantColor: Color
) {
    val pos by playerViewModel.currentPositionMs.collectAsState()
    if (nowPlaying.isLiveStream) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(vibrantColor)
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF0033)))
                    Text("LIVE BROADCAST", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(0.85f))
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { com.geofelixprimesolution.eqking.audio.LocalMediaController.stopRadioStream() }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "STOP STREAM",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = vibrantColor
                    )
                }
            }
        }
    } else if (nowPlaying.durationMs > 0) {
        SeekbarWithThumb(
            progress = (pos.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f),
            accentColor = vibrantColor,
            onSeek = { fraction -> playerViewModel.seekTo((fraction * nowPlaying.durationMs).toLong()) },
            modifier = Modifier.fillMaxWidth().height(38.dp)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(pos), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.55f))
            Text(formatDuration(nowPlaying.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.55f))
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(0.18f))
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(vibrantColor))
                    Text("READY TO STREAM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(0.75f))
                }
                Text(
                    text = "8-BAND DSP ACTIVE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(0.55f)
                )
            }
        }
    }
}

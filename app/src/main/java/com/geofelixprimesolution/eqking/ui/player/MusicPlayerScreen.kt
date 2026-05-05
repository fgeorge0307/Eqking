package com.geofelixprimesolution.eqking.ui.player

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import kotlin.math.absoluteValue
import kotlin.math.sin

// ═══════════════════════════════════════════════════════════════
//  Music Player — Eqking Signature Design
//  Dynamic palette, vinyl animation, waveform seekbar,
//  audio visualizer, gesture-driven controls
// ═══════════════════════════════════════════════════════════════

/**
 * Extracts a color palette from a Bitmap using AndroidX Palette.
 * Returns dominant, vibrant, muted tones for theming the player.
 */
data class ArtPalette(
    val dominant: Color = Color(0xFFFF5449),
    val vibrant: Color = Color(0xFF7038D5),
    val muted: Color = Color(0xFF534341),
    val darkVibrant: Color = Color(0xFF2D2221),
    val lightVibrant: Color = Color(0xFFFFDAD4),
    val onDominant: Color = Color.White
)

@Composable
fun rememberArtPalette(bitmap: Bitmap?): ArtPalette {
    val defaultPalette = remember { ArtPalette() }
    val paletteState by androidx.compose.runtime.produceState(initialValue = defaultPalette, key1 = bitmap) {
        if (bitmap == null) {
            value = defaultPalette
            return@produceState
        }
        
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val dominant = palette.getDominantColor(0xFFFF5449.toInt())
            val vibrant = palette.getVibrantColor(dominant)
            val muted = palette.getMutedColor(0xFF534341.toInt())
            val darkVibrant = palette.getDarkVibrantColor(0xFF2D2221.toInt())
            val lightVibrant = palette.getLightVibrantColor(0xFFFFDAD4.toInt())

            // Calculate contrast for text on dominant
            val luminance = (0.299 * ((dominant shr 16) and 0xFF) +
                    0.587 * ((dominant shr 8) and 0xFF) +
                    0.114 * (dominant and 0xFF)) / 255.0
            val onDominant = if (luminance > 0.5) Color.Black else Color.White

            ArtPalette(
                dominant = Color(dominant),
                vibrant = Color(vibrant),
                muted = Color(muted),
                darkVibrant = Color(darkVibrant),
                lightVibrant = Color(lightVibrant),
                onDominant = onDominant
            )
        }
    }
    return paletteState
}

// ─────────────────────────────────────────────────────────
// COMPACT CARD — Dashboard-embedded "Now Playing" widget
// ─────────────────────────────────────────────────────────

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

    // Notification listener permission prompt
    if (!isListenerEnabled) {
        PermissionCard(
            onGrantClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                context.startActivity(playerViewModel.getListenerSettingsIntent())
            }
        )
        return
    }

    // Idle state
    if (!nowPlaying.hasActiveSession || nowPlaying.title.isEmpty()) {
        IdlePlayerCard()
        return
    }

    val palette = rememberArtPalette(nowPlaying.albumArt)

    // Animated palette transitions (smoothly morph when track changes)
    val bgStart by animateColorAsState(
        palette.dominant.copy(alpha = 0.15f),
        animationSpec = tween(800), label = "bgS"
    )
    val bgEnd by animateColorAsState(
        palette.vibrant.copy(alpha = 0.08f),
        animationSpec = tween(800), label = "bgE"
    )
    val accentColor by animateColorAsState(
        palette.vibrant, animationSpec = tween(600), label = "acc"
    )

    // Swipe-to-skip gesture
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "swipe"
    )

    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = animatedOffset }
            .pointerInput(nowPlaying.canSkipNext, nowPlaying.canSkipPrevious) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragOffsetX < -120f && nowPlaying.canSkipNext -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipNext()
                            }
                            dragOffsetX > 120f && nowPlaying.canSkipPrevious -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipPrevious()
                            }
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = { dragOffsetX = 0f }
                ) { _, dragAmount ->
                    dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-200f, 200f)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onExpandClick
            )
            .semantics {
                contentDescription =
                    "Now playing: ${nowPlaying.title} by ${nowPlaying.artist}. Tap to expand, swipe to skip."
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(bgStart, bgEnd)),
                    RoundedCornerShape(32.dp)
                )
                .drawBehind {
                    // Subtle glow bloom behind album art area
                    drawCircle(
                        color = accentColor.copy(alpha = 0.08f),
                        radius = 100.dp.toPx(),
                        center = Offset(80.dp.toPx(), size.height / 2)
                    )
                }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // ── Vinyl Disc (compact) ──
                    VinylDisc(
                        bitmap = nowPlaying.albumArt,
                        isPlaying = nowPlaying.isPlaying,
                        size = 68.dp,
                        vinylRingColor = palette.darkVibrant
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        // Source badge
                        if (nowPlaying.sourceApp.isNotEmpty()) {
                            SourceBadge(
                                name = nowPlaying.sourceApp,
                                accentColor = accentColor
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                        }

                        Text(
                            text = nowPlaying.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = nowPlaying.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // ── Mini Visualizer ──
                    MiniVisualizer(
                        isPlaying = nowPlaying.isPlaying,
                        color = accentColor,
                        modifier = Modifier.size(24.dp, 28.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Play/Pause
                    Surface(
                        shape = CircleShape,
                        color = accentColor,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerViewModel.togglePlayPause()
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Crossfade(
                                targetState = nowPlaying.isPlaying,
                                animationSpec = tween(180),
                                label = "pp"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause
                                    else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = palette.onDominant,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // ── Waveform Progress Bar ──
                IsolatedCompactProgressBlock(playerViewModel, nowPlaying, accentColor)
            }
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// EXPANDED PLAYER — Full-screen immersive experience
// ═══════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedPlayerSheet(
    playerViewModel: MusicPlayerViewModel = viewModel(),
    onDismiss: () -> Unit
) {
    val nowPlaying by playerViewModel.nowPlaying.collectAsState()
    val haptic = LocalHapticFeedback.current
    val palette = rememberArtPalette(nowPlaying.albumArt)

    val context = LocalContext.current
    val audioPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            com.geofelixprimesolution.eqking.audio.LocalMediaController.playUris(context, uris)
        }
    }

    val libraryViewModel = viewModel<com.geofelixprimesolution.eqking.ui.library.LibraryViewModel>(
        factory = com.geofelixprimesolution.eqking.ui.library.LibraryViewModel.Factory(context)
    )
    val playlists by libraryViewModel.playlists.collectAsState()
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }

    if (showAddToPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylistDialog = false },
            title = { Text("Add Track to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text("No local playlists found. Please create one in the Library tab first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn {
                        items(playlists) { playlist ->
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val track = com.geofelixprimesolution.eqking.audio.LibraryTrack(
                                        id = 0L,
                                        title = nowPlaying.title,
                                        artist = nowPlaying.artist,
                                        albumId = 0L,
                                        album = nowPlaying.album,
                                        durationMs = nowPlaying.durationMs,
                                        uri = android.net.Uri.EMPTY
                                    )
                                    libraryViewModel.addTrackToPlaylist(playlist.id, track)
                                    showAddToPlaylistDialog = false
                                }.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddToPlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Animated palette
    val dominantAnim by animateColorAsState(
        palette.dominant, tween(700), label = "dom"
    )
    val vibrantAnim by animateColorAsState(
        palette.vibrant, tween(700), label = "vib"
    )
    val darkAnim by animateColorAsState(
        palette.darkVibrant, tween(700), label = "dark"
    )
    val mutedAnim by animateColorAsState(
        palette.muted, tween(700), label = "mut"
    )

    // Entry animation
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        windowInsets = WindowInsets(0),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .background(
                    Brush.verticalGradient(
                        0f to darkAnim.copy(alpha = 0.95f),
                        0.3f to dominantAnim.copy(alpha = 0.6f),
                        0.7f to mutedAnim.copy(alpha = 0.7f),
                        1f to Color.Black.copy(alpha = 0.92f)
                    ),
                    RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
                )
        ) {
            // ── Blurred album art backdrop ──
            if (nowPlaying.albumArt != null) {
                Image(
                    bitmap = nowPlaying.albumArt!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.15f)
                        .graphicsLayer {
                            renderEffect = RenderEffect
                                .createBlurEffect(80f, 80f, Shader.TileMode.MIRROR)
                                .asComposeRenderEffect()
                        }
                        .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp)
                    .systemBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── Drag Handle ──
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(4.dp)
                        .background(
                            Color.White.copy(alpha = 0.3f),
                            RoundedCornerShape(2.dp)
                        )
                )

                Spacer(modifier = Modifier.height(16.dp))

                // ── Top Bar: Source App + Local Files ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Source App Badge
                    androidx.compose.animation.AnimatedVisibility(
                        visible = appeared && nowPlaying.sourceApp.isNotEmpty(),
                        enter = fadeIn(tween(400, 200)) + slideInVertically { -20 },
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.CenterStart) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.12f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        "Playing from ${nowPlaying.sourceApp}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Right: Load Local Files Action
                    AnimatedVisibility(
                        visible = appeared,
                        enter = fadeIn(tween(400, 300)) + slideInVertically { -20 }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = "Load Local Audio",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // ── Expressive Album Art ──
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(300)) + scaleIn(
                        initialScale = 0.8f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
                    )
                ) {
                    ExpressiveAlbumArt(
                        bitmap = nowPlaying.albumArt,
                        isPlaying = nowPlaying.isPlaying,
                        size = 300.dp,
                        shadowColor = palette.darkVibrant
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                // ── Track Info ──
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(400, 300)) + slideInVertically { 30 }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.size(48.dp)) // Padding to keep text centered visually

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = nowPlaying.title.ifEmpty { "Not Playing" },
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = nowPlaying.artist.ifEmpty { "---" },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                            if (nowPlaying.album.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = nowPlaying.album,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.4f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ── Audio Visualizer ──
                AnimatedVisibility(
                    visible = appeared && nowPlaying.isPlaying,
                    enter = fadeIn(tween(600, 400)),
                    exit = fadeOut(tween(300))
                ) {
                    AudioVisualizerBars(
                        accentColor = vibrantAnim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Waveform Seekbar ──
                IsolatedExpandedProgressBlock(playerViewModel, nowPlaying, vibrantAnim)
                
                Spacer(modifier = Modifier.height(20.dp))

                // ── Transport Controls ──
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn(tween(400, 500)) + slideInVertically { 40 }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Shuffle
                        IconButton(onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerViewModel.toggleShuffle() 
                        }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (nowPlaying.isShuffleEnabled) vibrantAnim else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Previous
                        val prevScale by animateFloatAsState(
                            if (nowPlaying.canSkipPrevious) 1f else 0.85f,
                            spring(dampingRatio = 0.6f), label = "pscl"
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipPrevious()
                            },
                            enabled = nowPlaying.canSkipPrevious,
                            modifier = Modifier
                                .size(52.dp)
                                .scale(prevScale)
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (nowPlaying.canSkipPrevious) Color.White
                                else Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        // ── Play/Pause Hero FAB ──
                        val ppScale by animateFloatAsState(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.4f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "ppS"
                        )
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .scale(ppScale)
                                .drawBehind {
                                    // Glow ring
                                    drawCircle(
                                        color = vibrantAnim.copy(alpha = 0.25f),
                                        radius = size.minDimension / 2 + 8.dp.toPx()
                                    )
                                }
                                .background(vibrantAnim, CircleShape)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    playerViewModel.togglePlayPause()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Crossfade(
                                targetState = nowPlaying.isPlaying,
                                animationSpec = tween(180),
                                label = "ppIco"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause
                                    else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = palette.onDominant,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }

                        // Next
                        val nextScale by animateFloatAsState(
                            if (nowPlaying.canSkipNext) 1f else 0.85f,
                            spring(dampingRatio = 0.6f), label = "nscl"
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipNext()
                            },
                            enabled = nowPlaying.canSkipNext,
                            modifier = Modifier
                                .size(52.dp)
                                .scale(nextScale)
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = if (nowPlaying.canSkipNext) Color.White
                                else Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        // Repeat
                        IconButton(onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerViewModel.toggleRepeat() 
                        }) {
                            // Player == 1 is REPEAT_MODE_ONE, == 2 is REPEAT_MODE_ALL
                            val isRepeatActive = nowPlaying.repeatMode != 0
                            val isRepeatOne = nowPlaying.repeatMode == 1
                            Icon(
                                imageVector = if (isRepeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (isRepeatActive) vibrantAnim else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // ── Interactive Playlist Queue ──
                Spacer(modifier = Modifier.height(24.dp))
                AnimatedVisibility(
                    visible = appeared && nowPlaying.playlist.isNotEmpty(),
                    enter = fadeIn(tween(400, 300)) + slideInVertically { 30 }
                ) {
                    var showQueue by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TextButton(
                            onClick = { 
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showQueue = !showQueue 
                            }
                        ) {
                            Icon(
                                Icons.Rounded.QueueMusic, 
                                contentDescription = null, 
                                tint = Color.White.copy(0.7f), 
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (showQueue) "Hide Queue" else "Show Queue", 
                                color = Color.White.copy(0.7f),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        
                        AnimatedVisibility(
                            visible = showQueue,
                            enter = expandVertically(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)),
                            exit = shrinkVertically()
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(nowPlaying.playlist) { index, track ->
                                    val isCurrent = index == nowPlaying.currentPlaylistIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                color = if (isCurrent) vibrantAnim.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.05f), 
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${index + 1}.", 
                                            color = if (isCurrent) vibrantAnim else Color.White.copy(alpha = 0.3f), 
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = track.title, 
                                                color = if (isCurrent) vibrantAnim else Color.White.copy(alpha = 0.8f), 
                                                style = MaterialTheme.typography.bodyMedium, 
                                                maxLines = 1, 
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (track.artist.isNotEmpty()) {
                                                Text(
                                                    text = track.artist, 
                                                    color = Color.White.copy(alpha = 0.4f), 
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                        if (isCurrent) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(
                                                Icons.Rounded.PlayArrow, 
                                                contentDescription = "Playing", 
                                                tint = vibrantAnim, 
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// VINYL DISC — Spinning album art embedded in a vinyl record
// ═══════════════════════════════════════════════════════════════

@Composable
fun VinylDisc(
    bitmap: Bitmap?,
    isPlaying: Boolean,
    size: Dp,
    vinylRingColor: Color = Color(0xFF1A1A1A),
    showGrooves: Boolean = false
) {
    // Continuous rotation — keeps spinning when playing, holds angle on pause
    val infiniteTransition = rememberInfiniteTransition(label = "vinyl")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylSpin"
    )

    // Smooth transition: spin when playing, freeze when paused
    val displayRotation by animateFloatAsState(
        targetValue = if (isPlaying) rotation else rotation,
        animationSpec = if (isPlaying) snap() else tween(600),
        label = "smoothRot"
    )

    Box(
        modifier = Modifier
            .size(size)
            .rotate(if (isPlaying) rotation else displayRotation),
        contentAlignment = Alignment.Center
    ) {
        // Vinyl record background
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Outer disc
            drawCircle(color = vinylRingColor)

            // Grooves (subtle concentric rings for realism)
            if (showGrooves) {
                val grooveCount = 12
                for (i in 1..grooveCount) {
                    val radius = (this.size.minDimension / 2f) * (0.4f + (i * 0.05f))
                    if (radius < this.size.minDimension / 2f * 0.95f) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.04f),
                            radius = radius,
                            style = Stroke(width = 0.5f)
                        )
                    }
                }
            }

            // Highlight reflection on vinyl
            drawCircle(
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.06f),
                    0.5f to Color.Transparent,
                    1f to Color.White.copy(alpha = 0.03f)
                ),
                radius = this.size.minDimension / 2f
            )
        }

        // Album art in center (55% of disc size)
        val artSize = size * 0.55f
        Box(
            modifier = Modifier
                .size(artSize)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Album art",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.secondaryContainer
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.size(artSize * 0.35f)
                    )
                }
            }

            // Center spindle hole overlay
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(vinylRingColor.copy(alpha = 0.6f), CircleShape)
            )
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// WAVEFORM PROGRESS BAR — Custom Canvas-drawn audio waveform
// ═══════════════════════════════════════════════════════════════

@Composable
fun WaveformProgressBar(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(200, easing = LinearEasing),
        label = "wvProg"
    )

    val unplayedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Canvas(modifier = modifier) {
        val barCount = 40
        val gap = 2.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = (size.width - totalGap) / barCount
        val maxBarHeight = size.height * 0.85f

        for (i in 0 until barCount) {
            // Deterministic pseudo-random heights from a seed pattern
            val seed = (i * 7 + 3) % 13
            val heightFraction = 0.2f + (seed / 13f) * 0.8f
            val barHeight = maxBarHeight * heightFraction
            val x = i * (barWidth + gap)
            val barFraction = (i + 0.5f) / barCount

            val color = if (barFraction <= animatedProgress) accentColor
            else unplayedColor

            val yOffset = (size.height - barHeight) / 2
            drawRoundRect(
                color = color,
                topLeft = Offset(x, yOffset),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}

/**
 * Interactive version — supports tap-to-seek in the expanded player.
 */
@Composable
fun InteractiveSquishySeekbar(
    progress: Float,
    accentColor: Color,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "iwvProg"
    )

    val unplayedColor = Color.White.copy(alpha = 0.15f)
    val squishyHeight by animateFloatAsState(
        targetValue = if (isDragging) 48f else 16f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow),
        label = "squish"
    )

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isDragging = true
                        tryAwaitRelease()
                        isDragging = false
                    },
                    onTap = { offset ->
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeek(fraction)
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                ) { change, _ ->
                    val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
    ) {
        val yOffset = (size.height - squishyHeight) / 2
        
        // Background track (pill)
        drawRoundRect(
            color = unplayedColor,
            topLeft = Offset(0f, yOffset),
            size = Size(size.width, squishyHeight),
            cornerRadius = CornerRadius(squishyHeight / 2, squishyHeight / 2)
        )
        
        // Filled track (pill)
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(0f, yOffset),
            size = Size(animatedProgress * size.width, squishyHeight),
            cornerRadius = CornerRadius(squishyHeight / 2, squishyHeight / 2)
        )
    }
}

@Composable
fun ExpressiveAlbumArt(
    bitmap: Bitmap?,
    isPlaying: Boolean,
    size: Dp,
    shadowColor: Color
) {
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.82f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
        label = "albumScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPlaying) 48.dp else 12.dp,
                shape = RoundedCornerShape(32.dp),
                spotColor = shadowColor,
                ambientColor = shadowColor
            )
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Album Art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.MusicNote, 
                    contentDescription = null, 
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}



// ═══════════════════════════════════════════════════════════════
// MINI VISUALIZER — Animated frequency bars (compact card)
// ═══════════════════════════════════════════════════════════════

@Composable
fun MiniVisualizer(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "miniViz")

    val bar1 by infiniteTransition.animateFloat(
        initialValue = 0.3f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(400, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "b1"
    )
    val bar2 by infiniteTransition.animateFloat(
        initialValue = 0.7f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "b2"
    )
    val bar3 by infiniteTransition.animateFloat(
        initialValue = 0.5f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            tween(350, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "b3"
    )
    val bar4 by infiniteTransition.animateFloat(
        initialValue = 0.8f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "b4"
    )

    val bars = if (isPlaying) listOf(bar1, bar2, bar3, bar4)
    else listOf(0.15f, 0.15f, 0.15f, 0.15f)

    Canvas(modifier = modifier) {
        val barCount = 4
        val gap = 2.dp.toPx()
        val barWidth = (size.width - (gap * (barCount - 1))) / barCount

        bars.forEachIndexed { index, height ->
            val barHeight = size.height * height
            val x = index * (barWidth + gap)
            drawRoundRect(
                color = color.copy(alpha = 0.8f),
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// AUDIO VISUALIZER BARS — Expanded player spectrum display
// ═══════════════════════════════════════════════════════════════

@Composable
fun AudioVisualizerBars(
    accentColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 32
) {
    val infiniteTransition = rememberInfiniteTransition(label = "specViz")

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vizPhase"
    )

    Canvas(modifier = modifier) {
        val gap = 2.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = (size.width - totalGap) / barCount

        for (i in 0 until barCount) {
            val normalizedI = i.toFloat() / barCount
            val wave1 = sin(normalizedI * 4f * Math.PI.toFloat() + phase).absoluteValue
            val wave2 = sin(normalizedI * 7f * Math.PI.toFloat() - phase * 1.3f).absoluteValue * 0.6f
            val wave3 = sin(normalizedI * 2f * Math.PI.toFloat() + phase * 0.7f).absoluteValue * 0.3f
            val combined = ((wave1 + wave2 + wave3) / 1.9f).coerceIn(0.08f, 1f)

            val barHeight = size.height * combined
            val x = i * (barWidth + gap)
            val alpha = 0.4f + combined * 0.6f

            drawRoundRect(
                color = accentColor.copy(alpha = alpha),
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// SOURCE BADGE — Shows which app the music is coming from
// ═══════════════════════════════════════════════════════════════

@Composable
fun SourceBadge(name: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accentColor.copy(alpha = 0.12f),
        modifier = Modifier.padding(bottom = 2.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp
            ),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}


// ═══════════════════════════════════════════════════════════════
// PERMISSION CARD — Animated prompt for notification access
// ═══════════════════════════════════════════════════════════════

@Composable
fun PermissionCard(onGrantClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "permPulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.05f, targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "glow"
    )

    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = Color(0xFF006C5B).copy(alpha = glowAlpha),
                    cornerRadius = CornerRadius(32.dp.toPx()),
                    size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()),
                    topLeft = Offset(-4.dp.toPx(), -4.dp.toPx())
                )
            }
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f),
                modifier = Modifier.size(56.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                "Control Your Music",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Grant notification access to control Spotify, YouTube Music, Deezer and more \u2014 right from Eqking.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onGrantClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Grant Access", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// IDLE CARD — Ambient state when no music is active
// ═══════════════════════════════════════════════════════════════

@Composable
fun IdlePlayerCard() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val infiniteTransition = rememberInfiniteTransition(label = "idlePulse")
    val noteAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ), label = "idleNote"
    )

    val audioPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            com.geofelixprimesolution.eqking.audio.LocalMediaController.playUris(context, uris)
        }
    }

    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = noteAlpha),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    "Play music from any app to control it here",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Quick Launch Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickLaunchButton(
                    text = "Apple Music",
                    packageName = "com.apple.android.music",
                    context = context,
                    haptic = haptic
                )
                QuickLaunchButton(
                    text = "Spotify",
                    packageName = "com.spotify.music",
                    context = context,
                    haptic = haptic
                )
                QuickLaunchButton(
                    text = "YT Music",
                    packageName = "com.google.android.apps.youtube.music",
                    context = context,
                    haptic = haptic
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            // Local Files Button
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Play Local Audio Files",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
fun QuickLaunchButton(
    text: String,
    packageName: String,
    context: android.content.Context,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = Modifier.clickable {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                context.startActivity(intent)
            } else {
                // Fallback to Play Store if app is not installed
                try {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()))
                } catch (_: android.content.ActivityNotFoundException) {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()))
                }
            }
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}


// ═══════════════════════════════════════════════════════════════
// UTILITIES
// ═══════════════════════════════════════════════════════════════

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

@Composable
fun IsolatedCompactProgressBlock(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: com.geofelixprimesolution.eqking.audio.NowPlayingInfo,
    accentColor: Color
) {
    val currentPosition by playerViewModel.currentPositionMs.collectAsState()
    if (nowPlaying.durationMs > 0) {
        Spacer(modifier = Modifier.height(10.dp))
        WaveformProgressBar(
            progress = (currentPosition.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f),
            accentColor = accentColor,
            modifier = Modifier.fillMaxWidth().height(24.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPosition),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Text(
                text = formatDuration(nowPlaying.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun IsolatedExpandedProgressBlock(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: com.geofelixprimesolution.eqking.audio.NowPlayingInfo,
    vibrantAnim: Color
) {
    val currentPosition by playerViewModel.currentPositionMs.collectAsState()
    if (nowPlaying.durationMs > 0) {
        val progress = (currentPosition.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f)
        InteractiveSquishySeekbar(
            progress = progress,
            accentColor = vibrantAnim,
            onSeek = { fraction ->
                playerViewModel.seekTo((fraction * nowPlaying.durationMs).toLong())
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPosition),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.5f)
            )
            Text(
                text = formatDuration(nowPlaying.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}
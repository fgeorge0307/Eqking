package com.geofelixprimesolution.eqking.ui.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.audio.LibraryAlbum
import com.geofelixprimesolution.eqking.audio.LibraryArtist
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.audio.LocalMediaController
import com.geofelixprimesolution.eqking.audio.LocalMusicRepository
import com.geofelixprimesolution.eqking.audio.NowPlayingInfo
import com.geofelixprimesolution.eqking.data.PlaylistEntity
import com.geofelixprimesolution.eqking.network.RadioRepository
import com.geofelixprimesolution.eqking.network.RadioStation
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.SpotifyRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.ui.library.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// YouTube Music signature brand accent
private val YtmRed = Color(0xFFFF0033)
private val YtmDarkCanvas = Color(0xFF030303)
private val YtmDarkSheet = Color(0xFF121212)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomePlayerScreen(
    playerViewModel: MusicPlayerViewModel = viewModel(),
    paddingValues: PaddingValues,
    onFullScreenVisibilityChanged: (Boolean) -> Unit = {}
) {
    val nowPlaying by playerViewModel.nowPlaying.collectAsState()
    val isListenerEnabled by playerViewModel.isListenerEnabled.collectAsState()
    val isLocalBuffering by LocalMediaController.isBuffering.collectAsState()
    val streamError by LocalMediaController.streamError.collectAsState()
    val activeEqPreset by EqRepository.activePresetName.collectAsState()
    val isGlobalEqEnabled by EqRepository.isGlobalEqEnabled.collectAsState()

    val palette = rememberArtPalette(nowPlaying.albumArt)
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Bind application context immediately so Play/Next/Previous work from cold start
    LaunchedEffect(Unit) {
        LocalMediaController.bindContext(context)
    }

    // Re-check Notification Listener permission whenever returning from Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                playerViewModel.checkListenerPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hasArt = nowPlaying.albumArt != null
    val baseBg = if (isDark) YtmDarkCanvas else MaterialTheme.colorScheme.background
    val sheetBg = if (isDark) YtmDarkSheet else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val onBase = MaterialTheme.colorScheme.onBackground
    val pillBg = onBase.copy(alpha = if (isDark) 0.10f else 0.08f)

    val dominantAnim by animateColorAsState(
        targetValue = if (hasArt) palette.dominant else YtmRed.copy(alpha = 0.65f),
        animationSpec = tween(700),
        label = "ytmDom"
    )
    val vibrantAnim by animateColorAsState(
        targetValue = if (hasArt) palette.vibrant else YtmRed,
        animationSpec = tween(700),
        label = "ytmVib"
    )
    val darkAnim by animateColorAsState(
        targetValue = if (hasArt) palette.darkVibrant else baseBg,
        animationSpec = tween(700),
        label = "ytmDark"
    )

    // YouTube Music Top Mode Toggle: 0 = Song (Artwork), 1 = Visualizer
    var stageMode by remember { mutableIntStateOf(0) }
    // YouTube Music Bottom Tabs: 0 = UP NEXT, 1 = LIBRARY, 2 = STREAMING
    var selectedBottomTab by remember { mutableIntStateOf(2) } // Default to STREAMING so streams are immediately accessible
    val bottomPagerState = rememberPagerState(initialPage = selectedBottomTab, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(bottomPagerState.currentPage) {
        selectedBottomTab = bottomPagerState.currentPage
    }
    // Whether the bottom drawer is expanded to full-screen browsing (with Mini-Player)
    var isDrawerExpanded by remember { mutableStateOf(false) }
    var isLiked by remember(nowPlaying.title) { mutableStateOf(false) }

    var showExpandedSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showExpandedSheet) {
        onFullScreenVisibilityChanged(showExpandedSheet)
    }
    DisposableEffect(Unit) {
        onDispose { onFullScreenVisibilityChanged(false) }
    }
    var fullScreenSwipeProgress by remember { mutableFloatStateOf(0f) }
    val animFullScreenFadeState = animateFloatAsState(
        targetValue = if (showExpandedSheet) 0f else (1f - fullScreenSwipeProgress * 0.65f).coerceIn(0.25f, 1f),
        animationSpec = if (fullScreenSwipeProgress > 0f && !showExpandedSheet) snap() else tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "homePlayerToFullFade"
    )
    val animFullScreenScaleState = animateFloatAsState(
        targetValue = if (showExpandedSheet) 0.94f else (1f - fullScreenSwipeProgress * 0.05f).coerceIn(0.94f, 1f),
        animationSpec = if (fullScreenSwipeProgress > 0f && !showExpandedSheet) snap() else tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "homePlayerToFullScale"
    )
    var showCustomStreamDialog by remember { mutableStateOf(false) }
    var showEqQuickSheet by remember { mutableStateOf(false) }
    var showSaveCurrentToPlaylist by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) LocalMediaController.playUris(context, uris)
    }

    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(context))
    val playlists by libraryViewModel.playlists.collectAsState()

    if (showCustomStreamDialog) {
        CustomStreamUrlDialog(
            onDismiss = { showCustomStreamDialog = false },
            onPlayStream = { name, url ->
                showCustomStreamDialog = false
                LocalMediaController.playRadioStream(
                    context = context,
                    url = url,
                    stationName = name.ifBlank { "Custom Audio Stream" },
                    country = "Direct Stream"
                )
            }
        )
    }

    if (showEqQuickSheet) {
        QuickEqPresetModal(
            activePreset = activeEqPreset,
            isGlobalEqEnabled = isGlobalEqEnabled,
            accentColor = vibrantAnim,
            onDismiss = { showEqQuickSheet = false }
        )
    }

    if (showSaveCurrentToPlaylist) {
        AlertDialog(
            onDismissRequest = { showSaveCurrentToPlaylist = false },
            title = { Text("Save to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text(
                        "No playlists yet. Switch to the LIBRARY → Playlists tab to create one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        playlists.forEach { pl ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val track = LibraryTrack(
                                            id = nowPlaying.title.hashCode().toLong(),
                                            title = nowPlaying.title.ifEmpty { "Unknown Track" },
                                            artist = nowPlaying.artist.ifEmpty { "Unknown Artist" },
                                            albumId = 0L,
                                            album = nowPlaying.album,
                                            durationMs = nowPlaying.durationMs,
                                            uri = Uri.EMPTY
                                        )
                                        libraryViewModel.addTrackToPlaylist(pl.id, track)
                                        showSaveCurrentToPlaylist = false
                                        Toast.makeText(context, "Saved to ${pl.name}", Toast.LENGTH_SHORT).show()
                                    }
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSaveCurrentToPlaylist = false
                    selectedBottomTab = 1
                    coroutineScope.launch { bottomPagerState.animateScrollToPage(1) }
                    isDrawerExpanded = true
                }) {
                    Text("Open Library")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveCurrentToPlaylist = false }) { Text("Close") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        // ── YouTube Music Ambient Diffused Palette Backdrop (zero-cost GPU gradient) ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to dominantAnim.copy(alpha = if (isDark) 0.56f else 0.26f),
                        0.28f to darkAnim.copy(alpha = if (isDark) 0.74f else 0.36f),
                        0.62f to baseBg.copy(alpha = 0.96f),
                        1.00f to baseBg
                    )
                )
        )

        if (isLandscape) {
            // ── Landscape: YouTube Music Two-Pane (Left: Artwork + Controls, Right: Tabs) ──
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pane: Now Playing
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    YtmTopBar(
                        stageMode = stageMode,
                        onStageModeChange = { stageMode = it },
                        sourceApp = nowPlaying.sourceApp,
                        accentColor = vibrantAnim,
                        onBase = onBase,
                        pillBg = pillBg,
                        onOpenStreamUrl = { showCustomStreamDialog = true },
                        onOpenFullSheet = { showExpandedSheet = true }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        YtmArtworkStage(
                            nowPlaying = nowPlaying,
                            stageMode = stageMode,
                            size = 140.dp,
                            dominantColor = dominantAnim,
                            vibrantColor = vibrantAnim,
                            activeEqPreset = activeEqPreset,
                            onSwipeNext = { playerViewModel.skipNext() },
                            onSwipePrev = { playerViewModel.skipPrevious() },
                            onSwipeUp = { showExpandedSheet = true },
                            onSwipeDown = { showExpandedSheet = true },
                            onVerticalDragProgress = { fullScreenSwipeProgress = it },
                            onClick = { showExpandedSheet = true }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            YtmTrackTitleRow(
                                nowPlaying = nowPlaying,
                                isLiked = isLiked,
                                onToggleLike = { isLiked = !isLiked },
                                onSaveToPlaylist = { showSaveCurrentToPlaylist = true },
                                onBase = onBase,
                                accentColor = vibrantAnim
                            )
                            Spacer(Modifier.height(8.dp))
                            YtmScrubberSection(
                                playerViewModel = playerViewModel,
                                nowPlaying = nowPlaying,
                                isBuffering = nowPlaying.isBuffering || isLocalBuffering,
                                accentColor = vibrantAnim,
                                onBase = onBase
                            )
                            Spacer(Modifier.height(6.dp))
                            YtmTransportControls(
                                nowPlaying = nowPlaying,
                                isBuffering = nowPlaying.isBuffering || isLocalBuffering,
                                accentColor = vibrantAnim,
                                onBase = onBase,
                                haptic = haptic,
                                playerViewModel = playerViewModel,
                                compact = true
                            )
                        }
                    }
                }

                // Right Pane: UP NEXT / LIBRARY / STREAMING
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = sheetBg,
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        YtmBottomTabsHeader(
                            selectedTab = selectedBottomTab,
                            onSelectTab = { tab ->
                                selectedBottomTab = tab
                                coroutineScope.launch { bottomPagerState.animateScrollToPage(tab) }
                            },
                            isExpanded = true,
                            onToggleExpand = {},
                            showExpandButton = false,
                            accentColor = vibrantAnim,
                            onBase = onBase
                        )
                        HorizontalPager(
                            state = bottomPagerState,
                            beyondBoundsPageCount = 1,
                            modifier = Modifier.weight(1f)
                        ) { page ->
                            when (page) {
                                0 -> YtmUpNextTab(
                                    nowPlaying = nowPlaying,
                                    accentColor = vibrantAnim,
                                    onBase = onBase,
                                    onOpenStreams = {
                                        selectedBottomTab = 2
                                        coroutineScope.launch { bottomPagerState.animateScrollToPage(2) }
                                    }
                                )
                                1 -> EmbeddedLocalLibrary(accentColor = vibrantAnim)
                                2 -> EmbeddedStreamingLibrary(
                                    nowPlaying = nowPlaying,
                                    accentColor = vibrantAnim,
                                    onOpenCustomUrl = { showCustomStreamDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // ── Portrait: Authentic YouTube Music Mobile Layout ──────────────
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
            ) {
                // ── 1. YouTube Music Top Header with Song | Visualizer Pill ──
                YtmTopBar(
                    stageMode = stageMode,
                    onStageModeChange = { stageMode = it },
                    sourceApp = nowPlaying.sourceApp,
                    accentColor = vibrantAnim,
                    onBase = onBase,
                    pillBg = pillBg,
                    onOpenStreamUrl = { showCustomStreamDialog = true },
                    onOpenFullSheet = { showExpandedSheet = true },
                    onVerticalDragProgress = { fullScreenSwipeProgress = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )

                // Notification Listener Banner when missing (compact YT Music bar)
                AnimatedVisibility(visible = !isListenerEnabled) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = onBase.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                context.startActivity(playerViewModel.getListenerSettingsIntent())
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = vibrantAnim,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Grant Notification Access to sync external apps",
                                style = MaterialTheme.typography.labelSmall,
                                color = onBase.copy(alpha = 0.85f),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "ENABLE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = vibrantAnim
                            )
                        }
                    }
                }

                // Stream error banner if any stream failed
                AnimatedVisibility(visible = streamError != null) {
                    streamError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .clickable { LocalMediaController.clearStreamError() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // ── 2. Collapsible Hero Player Stage vs Mini-Player Bar ─────
                Crossfade(
                    targetState = isDrawerExpanded,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "ytmPlayerCollapse"
                ) { expanded ->
                    if (expanded) {
                        // YouTube Music Mini-Player docked at top when browsing full lists
                        YtmMiniPlayerBar(
                            nowPlaying = nowPlaying,
                            isBuffering = nowPlaying.isBuffering || isLocalBuffering,
                            playerViewModel = playerViewModel,
                            accentColor = vibrantAnim,
                            onBase = onBase,
                            sheetBg = sheetBg,
                            onClick = { isDrawerExpanded = false },
                            onSwipeDown = { isDrawerExpanded = false },
                            onSwipeNext = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipNext()
                            },
                            onSwipePrev = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                playerViewModel.skipPrevious()
                            }
                        )
                    } else {
                        // Full YouTube Music Now Playing Stage (Swipeable to Full Screen Player with Faded Transition)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .graphicsLayer {
                                    alpha = animFullScreenFadeState.value
                                    val sc = animFullScreenScaleState.value
                                    scaleX = sc
                                    scaleY = sc
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(2.dp))

                            // Square Rounded Artwork or Visualizer Stage
                            YtmArtworkStage(
                                nowPlaying = nowPlaying,
                                stageMode = stageMode,
                                size = 166.dp,
                                dominantColor = dominantAnim,
                                vibrantColor = vibrantAnim,
                                activeEqPreset = activeEqPreset,
                                onSwipeNext = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    playerViewModel.skipNext()
                                },
                                onSwipePrev = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    playerViewModel.skipPrevious()
                                },
                                onSwipeUp = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showExpandedSheet = true
                                },
                                onSwipeDown = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showExpandedSheet = true
                                },
                                onVerticalDragProgress = { fullScreenSwipeProgress = it },
                                onClick = {
                                    if (!nowPlaying.isPlaying && nowPlaying.title.isEmpty()) {
                                        playerViewModel.togglePlayPause()
                                    } else {
                                        stageMode = if (stageMode == 0) 1 else 0
                                    }
                                }
                            )

                            Spacer(Modifier.height(8.dp))

                            // Left-Aligned Track Title + Subtitle + Like & Save Buttons (Swipeable for Next/Prev)
                            YtmTrackTitleRow(
                                nowPlaying = nowPlaying,
                                isLiked = isLiked,
                                onToggleLike = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isLiked = !isLiked
                                },
                                onSaveToPlaylist = { showSaveCurrentToPlaylist = true },
                                onSwipeNext = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    playerViewModel.skipNext()
                                },
                                onSwipePrev = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    playerViewModel.skipPrevious()
                                },
                                onBase = onBase,
                                accentColor = vibrantAnim
                            )

                            Spacer(Modifier.height(6.dp))

                            // YouTube Music Frosted Action Pills Row
                            YtmActionPillsRow(
                                isLiked = isLiked,
                                activeEqPreset = activeEqPreset,
                                isGlobalEqEnabled = isGlobalEqEnabled,
                                pillBg = pillBg,
                                onBase = onBase,
                                accentColor = vibrantAnim,
                                onLikeClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isLiked = !isLiked
                                },
                                onSaveClick = { showSaveCurrentToPlaylist = true },
                                onEqClick = { showEqQuickSheet = true },
                                onLiveStreamsClick = {
                                    selectedBottomTab = 2
                                    coroutineScope.launch { bottomPagerState.animateScrollToPage(2) }
                                    isDrawerExpanded = true
                                },
                                onStreamUrlClick = { showCustomStreamDialog = true },
                                onOpenFileClick = { audioPickerLauncher.launch(arrayOf("audio/*")) }
                            )

                            Spacer(Modifier.height(6.dp))

                            // YouTube Music Scrubber Bar
                            YtmScrubberSection(
                                playerViewModel = playerViewModel,
                                nowPlaying = nowPlaying,
                                isBuffering = nowPlaying.isBuffering || isLocalBuffering,
                                accentColor = vibrantAnim,
                                onBase = onBase
                            )

                            Spacer(Modifier.height(4.dp))

                            // YouTube Music 5-Button Transport Controls
                            YtmTransportControls(
                                nowPlaying = nowPlaying,
                                isBuffering = nowPlaying.isBuffering || isLocalBuffering,
                                accentColor = vibrantAnim,
                                onBase = onBase,
                                haptic = haptic,
                                playerViewModel = playerViewModel,
                                compact = false
                            )

                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                // ── 3. YouTube Music Bottom Sheet Drawer (UP NEXT | LIBRARY | STREAMING) ──
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = sheetBg,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        YtmBottomTabsHeader(
                            selectedTab = selectedBottomTab,
                            onSelectTab = { tab ->
                                if (selectedBottomTab == tab) {
                                    isDrawerExpanded = !isDrawerExpanded
                                } else {
                                    selectedBottomTab = tab
                                    coroutineScope.launch { bottomPagerState.animateScrollToPage(tab) }
                                }
                            },
                            isExpanded = isDrawerExpanded,
                            onToggleExpand = { isDrawerExpanded = !isDrawerExpanded },
                            onSwipeUp = { isDrawerExpanded = true },
                            onSwipeDown = { isDrawerExpanded = false },
                            showExpandButton = true,
                            accentColor = vibrantAnim,
                            onBase = onBase
                        )

                        HorizontalPager(
                            state = bottomPagerState,
                            beyondBoundsPageCount = 1,
                            modifier = Modifier.weight(1f)
                        ) { page ->
                            when (page) {
                                0 -> YtmUpNextTab(
                                    nowPlaying = nowPlaying,
                                    accentColor = vibrantAnim,
                                    onBase = onBase,
                                    onOpenStreams = {
                                        selectedBottomTab = 2
                                        coroutineScope.launch { bottomPagerState.animateScrollToPage(2) }
                                    }
                                )
                                1 -> EmbeddedLocalLibrary(accentColor = vibrantAnim)
                                2 -> EmbeddedStreamingLibrary(
                                    nowPlaying = nowPlaying,
                                    accentColor = vibrantAnim,
                                    onOpenCustomUrl = { showCustomStreamDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Full-Screen Player Overlay with Faded + Scale + Slide Transition ──
        AnimatedVisibility(
            visible = showExpandedSheet,
            enter = fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                scaleIn(
                    initialScale = 0.95f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) +
                slideInVertically(
                    initialOffsetY = { fullHeight -> fullHeight / 8 },
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ),
            exit = fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                scaleOut(
                    targetScale = 0.95f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                ) +
                slideOutVertically(
                    targetOffsetY = { fullHeight -> fullHeight / 8 },
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
        ) {
            ExpandedPlayerSheet(
                playerViewModel = playerViewModel,
                onDismiss = {
                    showExpandedSheet = false
                    fullScreenSwipeProgress = 0f
                }
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC TOP BAR WITH "SONG | VISUALIZER" PILL SWITCHER
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmTopBar(
    stageMode: Int,
    onStageModeChange: (Int) -> Unit,
    sourceApp: String,
    accentColor: Color,
    onBase: Color,
    pillBg: Color,
    onOpenStreamUrl: () -> Unit,
    onOpenFullSheet: () -> Unit,
    onVerticalDragProgress: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var topDragY by remember { mutableFloatStateOf(0f) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(topDragY) > 50f) {
                            onOpenFullSheet()
                        }
                        topDragY = 0f
                        onVerticalDragProgress(0f)
                    },
                    onDragCancel = {
                        topDragY = 0f
                        onVerticalDragProgress(0f)
                    }
                ) { _, delta ->
                    topDragY += delta
                    onVerticalDragProgress((kotlin.math.abs(topDragY) / 120f).coerceIn(0f, 1f))
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: YT Music Emblem + Source
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(YtmRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = "Music",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = onBase
                )
                if (sourceApp.isNotEmpty()) {
                    Text(
                        text = sourceApp,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        maxLines = 1
                    )
                }
            }
        }

        // Center: YouTube Music "Song | Visualizer" Capsule Toggle
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50.dp))
                .background(pillBg)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Song", "Visualizer").forEachIndexed { idx, label ->
                val selected = stageMode == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(
                            if (selected) onBase.copy(alpha = 0.18f)
                            else Color.Transparent
                        )
                        .clickable { onStageModeChange(idx) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) onBase else onBase.copy(alpha = 0.6f)
                    )
                }
            }
        }

        // Right: Cast / Stream URL + Expand
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenStreamUrl,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Podcasts,
                    contentDescription = "Play Stream URL",
                    tint = onBase.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenFullSheet,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.OpenInFull,
                    contentDescription = "Full Screen Player",
                    tint = onBase.copy(alpha = 0.8f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC 1:1 ROUNDED-SQUARE ARTWORK / VISUALIZER STAGE
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmArtworkStage(
    nowPlaying: NowPlayingInfo,
    stageMode: Int,
    size: Dp,
    dominantColor: Color,
    vibrantColor: Color,
    activeEqPreset: String,
    onSwipeNext: () -> Unit,
    onSwipePrev: () -> Unit,
    onSwipeUp: () -> Unit = {},
    onSwipeDown: () -> Unit = {},
    onVerticalDragProgress: (Float) -> Unit = {},
    onClick: () -> Unit
) {
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDraggingStageX by remember { mutableStateOf(false) }
    var isDraggingStageY by remember { mutableStateOf(false) }
    val animatedDragXState = animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (isDraggingStageX) snap() else spring(dampingRatio = 0.78f, stiffness = 800f),
        label = "artSwipeX"
    )
    val animatedDragYState = animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = if (isDraggingStageY) snap() else spring(dampingRatio = 0.78f, stiffness = 800f),
        label = "artSwipeY"
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                val dx = animatedDragXState.value
                val dy = animatedDragYState.value
                translationX = dx
                translationY = dy
                rotationZ = (dx / 24f).coerceIn(-6f, 6f)
                alpha = 1f - (kotlin.math.abs(dy) / 220f).coerceIn(0f, 0.55f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDraggingStageX = true },
                    onDragEnd = {
                        isDraggingStageX = false
                        when {
                            dragOffsetX < -65f -> onSwipeNext()
                            dragOffsetX > 65f -> onSwipePrev()
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = {
                        isDraggingStageX = false
                        dragOffsetX = 0f
                    }
                ) { _, delta ->
                    dragOffsetX = (dragOffsetX + delta).coerceIn(-160f, 160f)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDraggingStageY = true },
                    onDragEnd = {
                        isDraggingStageY = false
                        when {
                            dragOffsetY < -55f -> onSwipeUp()
                            dragOffsetY > 55f -> onSwipeDown()
                        }
                        dragOffsetY = 0f
                        onVerticalDragProgress(0f)
                    },
                    onDragCancel = {
                        isDraggingStageY = false
                        dragOffsetY = 0f
                        onVerticalDragProgress(0f)
                    }
                ) { _, delta ->
                    dragOffsetY = (dragOffsetY + delta).coerceIn(-130f, 130f)
                    onVerticalDragProgress((kotlin.math.abs(dragOffsetY) / 110f).coerceIn(0f, 1f))
                }
            }
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(14.dp),
                spotColor = vibrantColor.copy(alpha = 0.5f)
            )
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        dominantColor.copy(alpha = 0.45f),
                        Color(0xFF16161C)
                    )
                )
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (stageMode == 0) {
            // Song (Artwork) Mode
            val stageImageBitmap = remember(nowPlaying.albumArt) { nowPlaying.albumArt?.asImageBitmap() }
            if (stageImageBitmap != null) {
                Image(
                    bitmap = stageImageBitmap,
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (nowPlaying.isPlaying) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        MiniVisualizer(
                            isPlaying = true,
                            color = vibrantColor,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .size(20.dp, 16.dp)
                        )
                    }
                }
            } else {
                // Dynamic Vinyl Stage when no static bitmap is attached
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    VinylDisc(
                        bitmap = null,
                        isPlaying = nowPlaying.isPlaying,
                        size = size * 0.72f,
                        vinylRingColor = Color(0xFF1E1E24),
                        showGrooves = true
                    )
                }
            }
        } else {
            // Visualizer Mode
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0B0B10))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = vibrantColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "DSP · $activeEqPreset",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = vibrantColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (nowPlaying.isPlaying) {
                        GradientVisualizerBars(
                            colorFrom = dominantColor,
                            colorTo = vibrantColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(size * 0.48f),
                            barCount = 24
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(vibrantColor.copy(alpha = 0.35f))
                        )
                    }
                    Text(
                        text = if (nowPlaying.isPlaying) "HIGH-RES ENGINE ACTIVE" else "TAP PLAY TO START ENGINE",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.sp,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }
        }

        // Live Stream Badge Overlay on Artwork
        if (nowPlaying.isLiveStream) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = YtmRed,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.dynamicSp()
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC LEFT-ALIGNED TRACK TITLE + LIKE / SAVE ICONS
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmTrackTitleRow(
    nowPlaying: NowPlayingInfo,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onSaveToPlaylist: () -> Unit,
    onSwipeNext: () -> Unit = {},
    onSwipePrev: () -> Unit = {},
    onBase: Color,
    accentColor: Color
) {
    var titleDragX by remember { mutableFloatStateOf(0f) }
    var isDraggingTitle by remember { mutableStateOf(false) }
    val animTitleDragXState = animateFloatAsState(
        targetValue = titleDragX,
        animationSpec = if (isDraggingTitle) snap() else spring(dampingRatio = 0.78f, stiffness = 800f),
        label = "titleSwipeX"
    )

    val defaultStation = remember { RadioRepository.CURATED_STREAMS.first() }
    val displayTitle = nowPlaying.title.ifEmpty { defaultStation.name }
    val displaySubtitle = if (nowPlaying.title.isEmpty()) {
        "${defaultStation.countryFlag} ${defaultStation.country} • Swipe or tap Play"
    } else {
        buildString {
            append(nowPlaying.artist.ifEmpty { "Live Audio Stream" })
            if (nowPlaying.sourceApp.isNotEmpty()) {
                append(" • ")
                append(nowPlaying.sourceApp)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = animTitleDragXState.value }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDraggingTitle = true },
                    onDragEnd = {
                        isDraggingTitle = false
                        when {
                            titleDragX < -60f -> onSwipeNext()
                            titleDragX > 60f -> onSwipePrev()
                        }
                        titleDragX = 0f
                    },
                    onDragCancel = {
                        isDraggingTitle = false
                        titleDragX = 0f
                    }
                ) { _, delta ->
                    titleDragX = (titleDragX + delta).coerceIn(-120f, 120f)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.dynamicSp(),
                    letterSpacing = (-0.4).sp
                ),
                color = onBase,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = displaySubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = onBase.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleLike, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.ThumbUp,
                    contentDescription = "Like",
                    tint = if (isLiked) accentColor else onBase.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onSaveToPlaylist, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Save to playlist",
                    tint = onBase.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC FROSTED ACTION PILLS ROW
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmActionPillsRow(
    isLiked: Boolean,
    activeEqPreset: String,
    isGlobalEqEnabled: Boolean,
    pillBg: Color,
    onBase: Color,
    accentColor: Color,
    onLikeClick: () -> Unit,
    onSaveClick: () -> Unit,
    onEqClick: () -> Unit,
    onLiveStreamsClick: () -> Unit,
    onStreamUrlClick: () -> Unit,
    onOpenFileClick: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // EQ Preset Pill
        item {
            YtmActionPill(
                icon = Icons.Rounded.GraphicEq,
                label = if (isGlobalEqEnabled) "EQ: $activeEqPreset" else "EQ: Off",
                containerColor = if (isGlobalEqEnabled) accentColor.copy(alpha = 0.18f) else pillBg,
                contentColor = if (isGlobalEqEnabled) accentColor else onBase,
                onClick = onEqClick
            )
        }
        // Live Streams Pill
        item {
            YtmActionPill(
                icon = Icons.Rounded.Radio,
                label = "Live Streams",
                containerColor = pillBg,
                contentColor = onBase,
                onClick = onLiveStreamsClick
            )
        }
        // Save Pill
        item {
            YtmActionPill(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Save",
                containerColor = pillBg,
                contentColor = onBase,
                onClick = onSaveClick
            )
        }
        // Like Pill
        item {
            YtmActionPill(
                icon = Icons.Rounded.ThumbUp,
                label = if (isLiked) "Liked" else "Like",
                containerColor = if (isLiked) accentColor.copy(alpha = 0.2f) else pillBg,
                contentColor = if (isLiked) accentColor else onBase,
                onClick = onLikeClick
            )
        }
        // Custom Stream URL Pill
        item {
            YtmActionPill(
                icon = Icons.Rounded.Link,
                label = "Stream URL",
                containerColor = pillBg,
                contentColor = onBase,
                onClick = onStreamUrlClick
            )
        }
        // Open Local Audio File Pill
        item {
            YtmActionPill(
                icon = Icons.Rounded.FolderOpen,
                label = "Open Audio",
                containerColor = pillBg,
                contentColor = onBase,
                onClick = onOpenFileClick
            )
        }
    }
}

@Composable
private fun YtmActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = containerColor,
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC SCRUBBER SECTION (WITH LIVE STREAM SUPPORT)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmScrubberSection(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: NowPlayingInfo,
    isBuffering: Boolean,
    accentColor: Color,
    onBase: Color
) {
    val pos by playerViewModel.currentPositionMs.collectAsState()

    if (nowPlaying.isLiveStream) {
        // Live Stream Scrubber Bar with animated wave
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isBuffering) {
                    LinearProgressIndicator(
                        color = accentColor,
                        trackColor = onBase.copy(alpha = 0.15f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                } else if (nowPlaying.isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                Brush.horizontalGradient(listOf(accentColor, YtmRed))
                            )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(onBase.copy(alpha = 0.25f))
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isBuffering) accentColor else YtmRed)
                    )
                    Text(
                        text = if (isBuffering) "CONNECTING TO STREAM…" else "LIVE BROADCAST",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onBase.copy(alpha = 0.75f)
                    )
                }
                Text(
                    text = "STOP STREAM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { LocalMediaController.stopRadioStream() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    } else if (nowPlaying.durationMs > 0L) {
        val duration = nowPlaying.durationMs.coerceAtLeast(1L)
        val fraction = (pos.toFloat() / duration).coerceIn(0f, 1f)

        Column(modifier = Modifier.fillMaxWidth()) {
            YtmThinScrubber(
                progress = fraction,
                accentColor = accentColor,
                trackColor = onBase.copy(alpha = 0.2f),
                enabled = true,
                onSeek = { f -> playerViewModel.seekTo((f * duration).toLong()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(pos),
                    style = MaterialTheme.typography.labelSmall,
                    color = onBase.copy(alpha = 0.55f)
                )
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = onBase.copy(alpha = 0.55f)
                )
            }
        }
    } else {
        // Ready state for live streams / cold start
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(onBase.copy(alpha = 0.20f))
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = "READY TO STREAM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onBase.copy(alpha = 0.7f)
                    )
                }
                Text(
                    text = "LIVE RADIO • 8-BAND EQ",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onBase.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
fun YtmThinScrubber(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    // PERF: progress already ticks smoothly at ~30fps; no per-tick animation coroutine.
    val animProgressState = rememberUpdatedState(progress.coerceIn(0f, 1f))
    val barHeightDpState = animateDpAsState(if (isDragging) 6.dp else 3.dp, label = "ytmBarH")
    val thumbRadiusDpState = animateDpAsState(if (isDragging) 8.dp else 5.5.dp, label = "ytmThumbR")

    Canvas(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        isDragging = true
                        tryAwaitRelease()
                        isDragging = false
                    },
                    onTap = { offset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeek((offset.x / size.width).coerceIn(0f, 1f))
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                ) { change, _ ->
                    onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val animProgress = animProgressState.value
        val barH = barHeightDpState.value.toPx()
        val thumbR = thumbRadiusDpState.value.toPx()
        val cy = size.height / 2f
        val top = cy - barH / 2f

        // Unplayed track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, top),
            size = Size(size.width, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )

        // Played track
        val activeW = (animProgress * size.width).coerceIn(0f, size.width)
        if (activeW > 0f) {
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(0f, top),
                size = Size(activeW, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
        }

        // Thumb
        if (enabled) {
            val thumbX = activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            drawCircle(
                color = accentColor,
                radius = thumbR,
                center = Offset(thumbX, cy)
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC 5-BUTTON TRANSPORT CONTROLS ROW
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmTransportControls(
    nowPlaying: NowPlayingInfo,
    isBuffering: Boolean,
    accentColor: Color,
    onBase: Color,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    playerViewModel: MusicPlayerViewModel,
    compact: Boolean
) {
    val playBtnSize = if (compact) 56.dp else 64.dp
    val skipIconSize = if (compact) 28.dp else 34.dp
    val canPrev = nowPlaying.canSkipPrevious || nowPlaying.isLiveStream || nowPlaying.title.isEmpty()
    val canNext = nowPlaying.canSkipNext || nowPlaying.isLiveStream || nowPlaying.title.isEmpty()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shuffle
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                playerViewModel.toggleShuffle()
            }
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (nowPlaying.isShuffleEnabled) accentColor else onBase.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp)
            )
        }

        // Skip Previous
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                playerViewModel.skipPrevious()
            },
            enabled = canPrev
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = if (canPrev) onBase else onBase.copy(alpha = 0.28f),
                modifier = Modifier.size(skipIconSize)
            )
        }

        // YouTube Music Signature Solid Circular Play/Pause Button with Buffering Ring
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(playBtnSize + 8.dp)
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(playBtnSize + 6.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = onBase,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(playBtnSize)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        playerViewModel.togglePlayPause()
                    }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (nowPlaying.isPlaying) "Pause" else "Play",
                        tint = if (onBase.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier.size(if (compact) 28.dp else 34.dp)
                    )
                }
            }
        }

        // Skip Next
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                playerViewModel.skipNext()
            },
            enabled = canNext
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = if (canNext) onBase else onBase.copy(alpha = 0.28f),
                modifier = Modifier.size(skipIconSize)
            )
        }

        // Repeat
        val repeatActive = nowPlaying.repeatMode != 0
        val repeatOne = nowPlaying.repeatMode == 1
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                playerViewModel.toggleRepeat()
            }
        ) {
            Icon(
                imageVector = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat",
                tint = if (repeatActive) accentColor else onBase.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC MINI-PLAYER BAR (DOCKED WHEN DRAWER IS EXPANDED)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmMiniPlayerBar(
    nowPlaying: NowPlayingInfo,
    isBuffering: Boolean,
    playerViewModel: MusicPlayerViewModel,
    accentColor: Color,
    onBase: Color,
    sheetBg: Color,
    onClick: () -> Unit,
    onSwipeDown: () -> Unit = onClick,
    onSwipeNext: () -> Unit = { playerViewModel.skipNext() },
    onSwipePrev: () -> Unit = { playerViewModel.skipPrevious() }
) {
    var miniDragX by remember { mutableFloatStateOf(0f) }
    var miniDragY by remember { mutableFloatStateOf(0f) }
    var isDraggingMiniX by remember { mutableStateOf(false) }
    val animMiniDragXState = animateFloatAsState(
        targetValue = miniDragX,
        animationSpec = if (isDraggingMiniX) snap() else spring(dampingRatio = 0.78f, stiffness = 800f),
        label = "miniSwipeX"
    )

    Surface(
        color = sheetBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .graphicsLayer { translationX = animMiniDragXState.value }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDraggingMiniX = true },
                    onDragEnd = {
                        isDraggingMiniX = false
                        when {
                            miniDragX < -60f -> onSwipeNext()
                            miniDragX > 60f -> onSwipePrev()
                        }
                        miniDragX = 0f
                    },
                    onDragCancel = {
                        isDraggingMiniX = false
                        miniDragX = 0f
                    }
                ) { _, delta ->
                    miniDragX = (miniDragX + delta).coerceIn(-120f, 120f)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (miniDragY > 45f) {
                            onSwipeDown()
                        }
                        miniDragY = 0f
                    },
                    onDragCancel = { miniDragY = 0f }
                ) { _, delta ->
                    miniDragY = (miniDragY + delta).coerceIn(-40f, 100f)
                }
            }
            .clickable(onClick = onClick)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 44dp Square Thumbnail
                val miniImageBitmap = remember(nowPlaying.albumArt) { nowPlaying.albumArt?.asImageBitmap() }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (miniImageBitmap != null) {
                        Image(
                            bitmap = miniImageBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (nowPlaying.isLiveStream) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = accentColor
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                val defaultStation = remember { RadioRepository.CURATED_STREAMS.first() }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = nowPlaying.title.ifEmpty { defaultStation.name },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = onBase,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nowPlaying.artist.ifEmpty { "${defaultStation.countryFlag} ${defaultStation.country} • Tap to expand" },
                        style = MaterialTheme.typography.labelSmall,
                        color = onBase.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isBuffering) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(22.dp)
                    )
                } else {
                    IconButton(onClick = { playerViewModel.togglePlayPause() }) {
                        Icon(
                            imageVector = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = onBase
                        )
                    }
                }

                if (nowPlaying.isLiveStream) {
                    IconButton(onClick = { LocalMediaController.stopRadioStream() }) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop Stream",
                            tint = accentColor
                        )
                    }
                } else {
                    val canSkip = nowPlaying.canSkipNext || nowPlaying.title.isEmpty()
                    IconButton(
                        onClick = { playerViewModel.skipNext() },
                        enabled = canSkip
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = if (canSkip) onBase else onBase.copy(alpha = 0.3f)
                        )
                    }
                }
            }

            // 2dp Progress Line along bottom edge of Mini-Player
            YtmMiniPlayerProgressLine(
                playerViewModel = playerViewModel,
                nowPlaying = nowPlaying,
                accentColor = accentColor,
                trackColor = onBase.copy(alpha = 0.1f)
            )
        }
    }
}

@Composable
private fun YtmMiniPlayerProgressLine(
    playerViewModel: MusicPlayerViewModel,
    nowPlaying: NowPlayingInfo,
    accentColor: Color,
    trackColor: Color
) {
    val pos by playerViewModel.currentPositionMs.collectAsState()
    val progress = if (nowPlaying.durationMs > 0) {
        (pos.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f)
    } else if (nowPlaying.isLiveStream && nowPlaying.isPlaying) {
        1f
    } else 0f

    LinearProgressIndicator(
        progress = { progress },
        color = accentColor,
        trackColor = trackColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC BOTTOM SHEET TABS: UP NEXT | LIBRARY | STREAMING
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmBottomTabsHeader(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSwipeUp: () -> Unit = {},
    onSwipeDown: () -> Unit = {},
    showExpandButton: Boolean,
    accentColor: Color,
    onBase: Color
) {
    var headerDragY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(showExpandButton) {
                if (!showExpandButton) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        when {
                            headerDragY < -35f -> onSwipeUp()
                            headerDragY > 35f -> onSwipeDown()
                        }
                        headerDragY = 0f
                    },
                    onDragCancel = { headerDragY = 0f }
                ) { _, delta ->
                    headerDragY += delta
                }
            }
    ) {
        // Drag Handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (showExpandButton) onToggleExpand() }
                .padding(top = 8.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(onBase.copy(alpha = 0.24f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val titles = listOf("UP NEXT", "LIBRARY", "STREAMING")
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = onBase,
                divider = {},
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = accentColor,
                            height = 2.5.dp
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                titles.forEachIndexed { idx, title ->
                    val selected = selectedTab == idx
                    Tab(
                        selected = selected,
                        onClick = { onSelectTab(idx) },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    letterSpacing = 0.8.sp,
                                    fontSize = 12.dynamicSp()
                                ),
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) onBase else onBase.copy(alpha = 0.55f),
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (showExpandButton) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = if (isExpanded) "Collapse list" else "Expand list",
                        tint = onBase.copy(alpha = 0.7f)
                    )
                }
            }
        }
        HorizontalDivider(color = onBase.copy(alpha = 0.08f))
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// TAB 0: YOUTUBE MUSIC "UP NEXT" QUEUE TAB
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmUpNextTab(
    nowPlaying: NowPlayingInfo,
    accentColor: Color,
    onBase: Color,
    onOpenStreams: () -> Unit
) {
    val context = LocalContext.current

    if (nowPlaying.playlist.isEmpty()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "quick_picks_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (nowPlaying.isLiveStream) "Live Radio Stream Active" else "Quick Picks · Live Audio Streams",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = onBase
                        )
                        Text(
                            text = "Tap any stream below to play immediately with 8-band EQ",
                            style = MaterialTheme.typography.labelSmall,
                            color = onBase.copy(alpha = 0.6f)
                        )
                    }
                    TextButton(onClick = onOpenStreams) {
                        Text("See all", color = accentColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(
                items = RadioRepository.CURATED_STREAMS.take(6),
                key = { it.uuid },
                contentType = { "stream_row" }
            ) { station ->
                val isCurrent = nowPlaying.isLiveStream && nowPlaying.title.contains(station.name, ignoreCase = true)
                YtmStreamRow(
                    station = station,
                    isPlaying = isCurrent && nowPlaying.isPlaying,
                    isSelected = isCurrent,
                    accentColor = accentColor,
                    onBase = onBase,
                    onClick = {
                        LocalMediaController.playRadioStream(
                            context = context,
                            url = station.streamUrl,
                            stationName = station.name,
                            country = station.country,
                            faviconUrl = station.faviconUrl
                        )
                    }
                )
            }
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(
                items = nowPlaying.playlist,
                key = { idx, item -> "${idx}_${item.title}" },
                contentType = { _, _ -> "up_next_item" }
            ) { idx, item ->
                val isCurrent = idx == nowPlaying.currentPlaylistIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCurrent) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable {
                            if (nowPlaying.isLiveStream) {
                                LocalMediaController.playQueueIndex(idx)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(onBase.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCurrent) {
                            MiniVisualizer(
                                isPlaying = nowPlaying.isPlaying,
                                color = accentColor,
                                modifier = Modifier.size(18.dp, 18.dp)
                            )
                        } else {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = onBase.copy(alpha = 0.5f)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrent) accentColor else onBase,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.artist.isNotEmpty()) {
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = onBase.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = onBase.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// TAB 1: YOUTUBE MUSIC LOCAL LIBRARY (SONGS, ALBUMS, ARTISTS, PLAYLISTS)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun EmbeddedLocalLibrary(accentColor: Color = YtmRed) {
    val context = LocalContext.current
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { hasPermission = it }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) LocalMediaController.playUris(context, uris)
    }

    if (!hasPermission) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = accentColor
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Access Device Music Library",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Grant audio permission to browse songs, albums, and playlists on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { permissionLauncher.launch(requiredPermission) },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text("Grant Permission", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) }) {
                        Text("Pick Audio Files")
                    }
                }
            }
        }
        return
    }

    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(context))
    val playlists by libraryViewModel.playlists.collectAsState()

    val repository = remember { LocalMusicRepository(context) }
    var tracks by remember { mutableStateOf<List<LibraryTrack>>(emptyList()) }
    var albums by remember { mutableStateOf<List<LibraryAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<LibraryArtist>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var selectedSubTab by remember { mutableIntStateOf(0) } // 0=Songs, 1=Albums, 2=Artists, 3=Playlists
    var trackToAddToPlaylist by remember { mutableStateOf<LibraryTrack?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            tracks = repository.getTracks()
            albums = repository.getAlbums()
            artists = repository.getArtists()
        }
        isLoading = false
    }

    if (trackToAddToPlaylist != null) {
        val targetTrack = trackToAddToPlaylist!!
        AlertDialog(
            onDismissRequest = { trackToAddToPlaylist = null },
            title = { Text("Add to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playlists.isEmpty()) {
                        Text(
                            "No playlists yet. Create a new playlist below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        playlists.forEach { pl ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        libraryViewModel.addTrackToPlaylist(pl.id, targetTrack)
                                        trackToAddToPlaylist = null
                                        Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                                    }
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    trackToAddToPlaylist = null
                    showCreatePlaylistDialog = true
                }) {
                    Text("New Playlist")
                }
            },
            dismissButton = {
                TextButton(onClick = { trackToAddToPlaylist = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        libraryViewModel.createPlaylist(newPlaylistName.trim())
                        newPlaylistName = ""
                        showCreatePlaylistDialog = false
                    }
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // YouTube Music Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val subTabs = listOf("Songs", "Albums", "Artists", "Playlists")
            itemsIndexed(subTabs) { idx, title ->
                val selected = selectedSubTab == idx
                YtmFilterChip(
                    label = title,
                    selected = selected,
                    accentColor = accentColor,
                    onClick = { selectedSubTab = idx }
                )
            }
            item {
                YtmFilterChip(
                    label = "+ Open File",
                    selected = false,
                    accentColor = accentColor,
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) }
                )
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accentColor)
            }
            return@Column
        }

        when (selectedSubTab) {
            0 -> {
                if (tracks.isEmpty()) {
                    EmptyLocalState(onPickFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) })
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        itemsIndexed(tracks, key = { _, it -> it.id }) { index, track ->
                            var menuExpanded by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        LocalMediaController.playTracks(context, tracks, index)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        null,
                                        tint = accentColor
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        track.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${track.artist} • ${formatDuration(track.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = "Track options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Play Now") },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                            onClick = {
                                                menuExpanded = false
                                                LocalMediaController.playTracks(context, tracks, index)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to Playlist") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                            onClick = {
                                                menuExpanded = false
                                                trackToAddToPlaylist = track
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                if (albums.isEmpty()) {
                    EmptyLocalState(onPickFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) })
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(albums, key = { it.id }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val albumTracks = tracks.filter { it.albumId == album.id }
                                        LocalMediaController.playTracks(context, albumTracks, 0)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Album, null, tint = accentColor)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        album.album,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Album • ${album.artist} • ${album.trackCount} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                if (artists.isEmpty()) {
                    EmptyLocalState(onPickFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) })
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(artists, key = { it.id }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val artistTracks = tracks.filter { it.artist == artist.artist }
                                        LocalMediaController.playTracks(context, artistTracks, 0)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, null, tint = accentColor)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        artist.artist,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Artist • ${artist.albumCount} albums • ${artist.trackCount} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    item {
                        OutlinedButton(
                            onClick = { showCreatePlaylistDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("New Playlist")
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (playlists.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "No playlists created yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(playlists, key = { it.id }) { playlist: PlaylistEntity ->
                            val playlistTracks by libraryViewModel.getTracksForPlaylist(playlist.id)
                                .collectAsState(initial = emptyList())
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (playlistTracks.isNotEmpty()) {
                                            LocalMediaController.playUris(
                                                context,
                                                playlistTracks.map { Uri.parse(it.trackUri) }
                                            )
                                        } else {
                                            Toast.makeText(context, "Playlist is empty", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accentColor.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.QueueMusic,
                                        null,
                                        tint = accentColor
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        playlist.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        "Playlist • ${playlistTracks.size} tracks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { libraryViewModel.deletePlaylist(playlist) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete playlist",
                                        tint = MaterialTheme.colorScheme.error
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

@Composable
private fun EmptyLocalState(onPickFiles: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(
                Icons.Rounded.MusicNote,
                null,
                Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "No local audio tracks found",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onPickFiles, shape = RoundedCornerShape(50.dp)) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Browse Audio Files")
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// TAB 2: YOUTUBE MUSIC STREAMING HUB (LIVE STREAMS + SEARCH + APPS + SPOTIFY)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun EmbeddedStreamingLibrary(
    nowPlaying: NowPlayingInfo = NowPlayingInfo(),
    accentColor: Color = YtmRed,
    onOpenCustomUrl: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val onBase = MaterialTheme.colorScheme.onBackground

    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val spotifyTracks by SpotifyRepository.tracks.collectAsState()
    val spotifyPlaylists by SpotifyRepository.playlists.collectAsState()
    val isSpotifyLoading by SpotifyRepository.isLoading.collectAsState()

    val streamCategories = remember {
        listOf(
            "Featured Live",
            "Chill & Lo-Fi",
            "Pop",
            "Electronic",
            "Hip-Hop",
            "Rock",
            "Jazz",
            "Classical",
            "Spotify",
            "Streaming Apps"
        )
    }
    var selectedCategory by remember { mutableStateOf("Featured Live") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var liveStations by remember {
        mutableStateOf(RadioRepository.cachedTopStations() ?: RadioRepository.CURATED_STREAMS)
    }
    var isStationsLoading by remember { mutableStateOf(false) }

    // Load stations when category or search changes.
    // PERF: cached lists render instantly (no spinner, no list jump on tab revisit).
    LaunchedEffect(selectedCategory, searchQuery) {
        if (selectedCategory == "Spotify" || selectedCategory == "Streaming Apps") return@LaunchedEffect
        if (searchQuery.isNotBlank()) {
            delay(300)
            isStationsLoading = true
            val results = withContext(Dispatchers.IO) {
                RadioRepository.searchStations(searchQuery)
            }
            liveStations = results
            LocalMediaController.setStationQueue(results)
            isStationsLoading = false
        } else {
            val tag = when (selectedCategory) {
                "Featured Live" -> null
                "Chill & Lo-Fi" -> "chill"
                else -> selectedCategory.lowercase()
            }
            val cached = if (tag == null) RadioRepository.cachedTopStations()
            else RadioRepository.cachedStationsByTag(tag)
            if (cached != null && liveStations !== cached) {
                liveStations = cached
                LocalMediaController.setStationQueue(cached)
            }
            isStationsLoading = cached == null
            val results = withContext(Dispatchers.IO) {
                if (tag == null) RadioRepository.getTopStations()
                else RadioRepository.getStationsByTag(tag)
            }
            if (results !== liveStations) {
                liveStations = results
                LocalMediaController.setStationQueue(results)
            }
            isStationsLoading = false
        }
    }

    // Re-load Spotify library when connected
    LaunchedEffect(isSpotifyConnected) {
        if (isSpotifyConnected) {
            val token = StreamingAuthState.spotifyAccessToken.value
            if (token.isEmpty()) {
                StreamingAuthState.setSpotifyConnected(context, false)
            } else if (spotifyTracks.isEmpty() && !isSpotifyLoading) {
                SpotifyRepository.loadLibrary(context, token)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // ── 1. YouTube Music Mood / Genre Filter Pills ───────────────────────
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                YtmFilterChip(
                    label = if (isSearchExpanded) "✕ Search" else "🔍 Search",
                    selected = isSearchExpanded,
                    accentColor = accentColor,
                    onClick = {
                        isSearchExpanded = !isSearchExpanded
                        if (!isSearchExpanded) {
                            searchQuery = ""
                            focusManager.clearFocus()
                        }
                    }
                )
            }
            items(streamCategories) { category ->
                YtmFilterChip(
                    label = category,
                    selected = selectedCategory == category,
                    accentColor = accentColor,
                    onClick = {
                        selectedCategory = category
                        if (category == "Spotify" || category == "Streaming Apps") {
                            searchQuery = ""
                            isSearchExpanded = false
                        }
                    }
                )
            }
            item {
                YtmFilterChip(
                    label = "+ Stream URL",
                    selected = false,
                    accentColor = accentColor,
                    onClick = onOpenCustomUrl
                )
            }
        }

        // ── 2. Content by Category ───────────────────────────────────────────
        when (selectedCategory) {
            "Streaming Apps" -> {
                StreamingAppsBridgeList(
                    context = context,
                    onBase = onBase,
                    isSpotifyConnected = isSpotifyConnected,
                    onSwitchToSpotifyTab = { selectedCategory = "Spotify" }
                )
            }

            "Spotify" -> {
                SpotifyStreamingSubView(
                    context = context,
                    isSpotifyConnected = isSpotifyConnected,
                    isSpotifyLoading = isSpotifyLoading,
                    spotifyTracks = spotifyTracks,
                    spotifyPlaylists = spotifyPlaylists,
                    onBase = onBase,
                    onRetry = {
                        val token = StreamingAuthState.spotifyAccessToken.value
                        if (token.isNotEmpty()) {
                            coroutineScope.launch { SpotifyRepository.loadLibrary(context, token) }
                        }
                    }
                )
            }

            else -> {
                // Live Audio & Radio Streaming View
                Column(modifier = Modifier.fillMaxSize()) {
                    // Expandable YT Music Search Bar
                    AnimatedVisibility(visible = isSearchExpanded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    "Search 50,000+ live music streams & stations…",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            focusManager.clearFocus()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(50.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .heightIn(min = 46.dp)
                        )
                    }

                    if (isStationsLoading && liveStations.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accentColor)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = liveStations,
                                key = { it.uuid.ifEmpty { it.streamUrl } },
                                contentType = { "stream_row" }
                            ) { station ->
                                val isStationActive = nowPlaying.isLiveStream && (
                                    nowPlaying.title.equals(station.name, ignoreCase = true) ||
                                        nowPlaying.album.equals(station.name, ignoreCase = true) ||
                                        nowPlaying.artist.startsWith(station.name, ignoreCase = true)
                                    )
                                YtmStreamRow(
                                    station = station,
                                    isPlaying = isStationActive && (nowPlaying.isPlaying || nowPlaying.isBuffering),
                                    isSelected = isStationActive,
                                    accentColor = accentColor,
                                    onBase = onBase,
                                    onClick = {
                                        if (isStationActive && nowPlaying.isPlaying) {
                                            LocalMediaController.togglePlayPause()
                                        } else {
                                            LocalMediaController.playRadioStream(
                                                context = context,
                                                url = station.streamUrl,
                                                stationName = station.name,
                                                country = "${station.countryFlag} ${station.country}".trim(),
                                                faviconUrl = station.faviconUrl
                                            )
                                            coroutineScope.launch(Dispatchers.IO) {
                                                RadioRepository.registerClick(station.uuid)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YtmStreamRow(
    station: RadioStation,
    isPlaying: Boolean,
    isSelected: Boolean,
    accentColor: Color,
    onBase: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) accentColor.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(onBase.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (station.faviconUrl.isNotEmpty()) {
                val context = LocalContext.current
                val imageRequest = remember(station.faviconUrl, context) {
                    ImageRequest.Builder(context)
                        .data(station.faviconUrl)
                        .size(96, 96)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = station.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) accentColor else onBase,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = station.subtitleLabel,
                style = MaterialTheme.typography.bodySmall,
                color = onBase.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = accentColor.copy(alpha = 0.15f)
        ) {
            Text(
                text = station.bitrateLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        Spacer(Modifier.width(6.dp))

        if (isPlaying) {
            MiniVisualizer(
                isPlaying = true,
                color = accentColor,
                modifier = Modifier.size(18.dp, 18.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayCircleFilled,
                contentDescription = "Play Stream",
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun StreamingAppsBridgeList(
    context: Context,
    onBase: Color,
    isSpotifyConnected: Boolean,
    onSwitchToSpotifyTab: () -> Unit
) {
    val apps = listOf(
        Triple("YouTube Music", listOf("com.google.android.apps.youtube.music", "app.revanced.android.apps.youtube.music"), YtmRed),
        Triple("Spotify", listOf("com.spotify.music"), Color(0xFF1DB954)),
        Triple("Apple Music", listOf("com.apple.android.music"), Color(0xFFFA243C)),
        Triple("Tidal", listOf("com.aspiro.tidal", "com.tidal.android"), Color(0xFF00FFFF)),
        Triple("Deezer", listOf("deezer.android.app"), Color(0xFFFEAA2D)),
        Triple("SoundCloud", listOf("com.soundcloud.android"), Color(0xFFFF5500))
    )

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "Eqking automatically applies 8-band DSP & Spatial Audio to all streaming apps and syncs playback controls via Notification Access.",
                style = MaterialTheme.typography.bodySmall,
                color = onBase.copy(alpha = 0.65f),
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        items(apps) { (name, pkgs, brandColor) ->
            val isInstalled = remember(pkgs) {
                pkgs.any { context.packageManager.getLaunchIntentForPackage(it) != null }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = onBase.copy(alpha = 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (name == "Spotify" && isSpotifyConnected) {
                            onSwitchToSpotifyTab()
                        } else {
                            launchOrOpenStore(context, pkgs, name)
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(brandColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = brandColor)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = onBase
                        )
                        Text(
                            text = if (isInstalled) "Installed • Tap to launch & equalize" else "Tap to open or install",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isInstalled) brandColor else onBase.copy(alpha = 0.55f)
                        )
                    }
                    TextButton(
                        onClick = { launchOrOpenStore(context, pkgs, name) }
                    ) {
                        Text("OPEN", color = brandColor, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyStreamingSubView(
    context: Context,
    isSpotifyConnected: Boolean,
    isSpotifyLoading: Boolean,
    spotifyTracks: List<LibraryTrack>,
    spotifyPlaylists: List<com.geofelixprimesolution.eqking.streaming.SpotifyPlaylist>,
    onBase: Color,
    onRetry: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("S", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 12.dynamicSp())
                    }
                    Text(
                        text = if (isSpotifyConnected) "Spotify Connected" else "Connect Spotify Account",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = onBase
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            launchOrOpenStore(context, listOf("com.spotify.music"), "Spotify")
                        },
                        shape = RoundedCornerShape(50.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Open App", fontSize = 12.dynamicSp())
                    }
                    Button(
                        onClick = {
                            if (!isSpotifyConnected) {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(SpotifyManager.getAuthorizationUrl(context))
                                    )
                                )
                            } else {
                                StreamingAuthState.setSpotifyConnected(context, false)
                                StreamingAuthState.clearSpotifyToken(context)
                                SpotifyRepository.clear()
                            }
                        },
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSpotifyConnected) onBase.copy(alpha = 0.12f) else Color(0xFF1DB954)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isSpotifyConnected) "Disconnect" else "Sign In",
                            color = if (isSpotifyConnected) onBase else Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.dynamicSp()
                        )
                    }
                }
            }
        }

        if (isSpotifyLoading && spotifyTracks.isEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF1DB954),
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Syncing Spotify library…", color = Color(0xFF1DB954))
                }
            }
        } else if (isSpotifyConnected && spotifyTracks.isEmpty() && spotifyPlaylists.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "No tracks returned from Spotify API",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onBase
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954))
                    ) {
                        Text("Retry Sync", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            if (spotifyPlaylists.isNotEmpty()) {
                item {
                    Text(
                        "Your Spotify Playlists",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF1DB954),
                        fontWeight = FontWeight.Bold
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(spotifyPlaylists, key = { "sp_pl_${it.id}" }) { pl ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = onBase.copy(alpha = 0.06f),
                                modifier = Modifier
                                    .width(140.dp)
                                    .clickable {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:playlist:${pl.id}"))
                                            )
                                        } catch (_: Exception) {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/playlist/${pl.id}"))
                                            )
                                        }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        pl.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = onBase,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${pl.trackCount} songs",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1DB954)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (spotifyTracks.isNotEmpty()) {
                item {
                    Text(
                        "Liked Songs · Spotify",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF1DB954),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(spotifyTracks, key = { "sp_${it.id}" }) { track ->
                    val albumArtUrl = remember(track.albumId) {
                        SpotifyRepository.albumArtCache[track.albumId]
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val uri = track.uri
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                } catch (_: Exception) {
                                    val id = uri.toString().removePrefix("spotify:track:")
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/track/$id"))
                                    )
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF1A2A1A)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (albumArtUrl != null) {
                                AsyncImage(
                                    model = albumArtUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF1DB954))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = onBase,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                track.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1DB954),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF1DB954)
                        )
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// YOUTUBE MUSIC FILTER CHIP & DIALOGS
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun YtmFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val onBase = MaterialTheme.colorScheme.onBackground
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) onBase else onBase.copy(alpha = 0.08f),
        border = if (selected) null else BorderStroke(1.dp, onBase.copy(alpha = 0.12f)),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.background else onBase,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CustomStreamUrlDialog(
    onDismiss: () -> Unit,
    onPlayStream: (name: String, url: String) -> Unit
) {
    var streamName by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("https://ice2.somafm.com/groovesalad-256-mp3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Play Direct Stream URL") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter any HTTP/HTTPS audio stream URL (MP3, AAC, M3U, PLS, Icecast):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = streamName,
                    onValueChange = { streamName = it },
                    label = { Text("Station / Stream Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("Stream URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (streamUrl.isNotBlank()) {
                        onPlayStream(streamName.trim(), streamUrl.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = YtmRed)
            ) {
                Text("Play Stream", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickEqPresetModal(
    activePreset: String,
    isGlobalEqEnabled: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val quickPresets = remember {
        listOf(
            "Flat" to List(8) { 0f },
            "Bass Boost" to listOf(0.65f, 0.55f, 0.30f, 0.05f, 0f, 0f, 0.10f, 0.15f),
            "YouTube Music Punch" to listOf(0.50f, 0.40f, 0.15f, 0.0f, 0.10f, 0.25f, 0.40f, 0.45f),
            "Vocal Clarity" to listOf(-0.15f, -0.10f, 0.15f, 0.40f, 0.45f, 0.30f, 0.15f, 0.05f),
            "Treble Sparkle" to listOf(0f, 0f, 0.05f, 0.10f, 0.25f, 0.45f, 0.60f, 0.65f),
            "Harman Target" to listOf(0.45f, 0.38f, 0.12f, -0.05f, 0.08f, 0.24f, 0.35f, 0.20f)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Quick Sound Tuning",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Switch(
                    checked = isGlobalEqEnabled,
                    onCheckedChange = { EqRepository.setGlobalEqEnabled(it) }
                )
            }
            Spacer(Modifier.height(12.dp))
            quickPresets.forEach { (name, levels) ->
                val selected = activePreset.equals(name, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = if (selected) BorderStroke(1.dp, accentColor) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable {
                            EqRepository.setGlobalEqEnabled(true)
                            EqRepository.setBands(levels)
                            EqRepository.setActivePresetName(name)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor)
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

private fun launchOrOpenStore(context: Context, packageNames: List<String>, appLabel: String) {
    for (pkg in packageNames) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            return
        }
    }
    val primaryPkg = packageNames.firstOrNull() ?: return
    Toast.makeText(context, "Opening $appLabel…", Toast.LENGTH_SHORT).show()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$primaryPkg")))
    } catch (_: Exception) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$primaryPkg"))
        )
    }
}

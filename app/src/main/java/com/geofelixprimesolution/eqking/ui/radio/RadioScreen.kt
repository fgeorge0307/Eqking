package com.geofelixprimesolution.eqking.ui.radio

import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.geofelixprimesolution.eqking.network.RadioStation
import com.geofelixprimesolution.eqking.ui.theme.EqMotion
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import com.geofelixprimesolution.eqking.ui.theme.pressScale

private val YtmRadioRed = Color(0xFFFF0033)
private val YtmRadioDark = Color(0xFF030303)
private val YtmCardDark = Color(0xFF181818)
private val YtmCardActiveDark = Color(0xFF242424)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RadioScreen(
    paddingValues: PaddingValues,
    viewModel: RadioViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedGenre by viewModel.selectedGenre.collectAsState()
    val currentStation by viewModel.currentStation.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val favoriteUuidsState = viewModel.favoriteUuids.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.voteEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    var showExpandedPlayer by remember { mutableStateOf(false) }

    val radioBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = radioBackState,
        isBackEnabled = showExpandedPlayer,
        onBackCompleted = { showExpandedPlayer = false }
    )

    if (showExpandedPlayer) {
        val playerViewModel = viewModel<com.geofelixprimesolution.eqking.ui.player.MusicPlayerViewModel>()
        com.geofelixprimesolution.eqking.ui.player.ExpandedPlayerSheet(
            playerViewModel = playerViewModel,
            onDismiss = { showExpandedPlayer = false }
        )
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) YtmRadioDark else MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
            .padding(paddingValues)
    ) {
        val isCompactHeight = maxHeight < 520.dp
        val isWideWindow = maxWidth >= 600.dp
        val gridMinCellSize = when {
            maxWidth >= 840.dp -> 210.dp
            maxWidth >= 600.dp -> 188.dp
            else -> 156.dp
        }
        val showBannerWaveBars = maxWidth >= 400.dp

        // Authentic YouTube Music Top Ambient Gradient Wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            YtmRadioRed.copy(alpha = if (isDark) 0.24f else 0.12f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {

            // ── Hero Header (adapts to compact height, stays visible on tall tablets) ──
            if (!isCompactHeight) {
                RadioHeroHeader(isPlaying = isPlaying && currentStation != null)
            }

            // ── Search Bar (YouTube Music Explore Search Pill) ───────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = if (isWideWindow) Alignment.CenterStart else Alignment.Center
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    placeholder = {
                        Text(
                            "Search stations, genres, countries…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.8f, animationSpec = EqMotion.SpatialFast),
                            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120))
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.onSearchQuery("")
                                    focusManager.clearFocus()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        cursorColor = YtmRadioRed,
                        focusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                        focusedContainerColor = if (isDark) Color(0xFF1D1D1D) else MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = if (isDark) Color(0xFF1D1D1D) else MaterialTheme.colorScheme.surface
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                )
            }

            // ── Genre Chips (YouTube Music chip_cloud 8dp rounded chips) ────
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = RadioViewModel.GENRES,
                    key = { it },
                    contentType = { "genre_chip" }
                ) { genre ->
                    val isGenreSelected = genre == selectedGenre
                    val chipScaleState = animateFloatAsState(
                        targetValue = if (isGenreSelected) 1.03f else 1f,
                        animationSpec = EqMotion.SpatialFast,
                        label = "genreChipScale"
                    )
                    val chipBg by animateColorAsState(
                        targetValue = if (isGenreSelected) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f)
                        },
                        animationSpec = tween(180),
                        label = "genreChipBg"
                    )
                    val chipFg by animateColorAsState(
                        targetValue = if (isGenreSelected) {
                            if (isDark) YtmRadioDark else MaterialTheme.colorScheme.background
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                        animationSpec = tween(180),
                        label = "genreChipFg"
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = chipBg,
                        border = if (isGenreSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .graphicsLayer {
                                val s = chipScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                selected = isGenreSelected
                                role = Role.Tab
                            }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.onGenreSelected(genre)
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = genre,
                                fontWeight = if (isGenreSelected) FontWeight.Bold else FontWeight.Medium,
                                style = MaterialTheme.typography.labelLarge,
                                color = chipFg,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // ── Station Grid / Loading / Error ───────────────────────────────
            AnimatedContent(
                modifier = Modifier.weight(1f),
                targetState = uiState,
                contentKey = { state ->
                    when (state) {
                        is RadioUiState.Loading -> "loading"
                        is RadioUiState.Error -> "error"
                        is RadioUiState.Success -> if (state.stations.isEmpty()) "empty" else "stations"
                    }
                },
                transitionSpec = {
                    (fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                        scaleIn(initialScale = 0.97f, animationSpec = EqMotion.SpatialStandard)) togetherWith
                        fadeOut(tween(140, easing = FastOutLinearInEasing))
                },
                label = "radioUiStateTransition"
            ) { state ->
                when (state) {
                    is RadioUiState.Loading -> RadioLoadingGrid(minCellSize = gridMinCellSize)
                    is RadioUiState.Error -> RadioError(
                        message = state.message,
                        onRetry = { viewModel.loadTopStations() }
                    )
                    is RadioUiState.Success -> {
                        if (state.stations.isEmpty()) {
                            RadioEmptyState()
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = gridMinCellSize),
                                contentPadding = PaddingValues(
                                    start = 12.dp, end = 12.dp,
                                    top = 4.dp,
                                    bottom = if (currentStation != null) 108.dp else 16.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = state.stations,
                                    key = { it.uuid },
                                    contentType = { "station_card" }
                                ) { station ->
                                    val isCurrentlyPlaying = currentStation?.uuid == station.uuid
                                    StationCard(
                                        station = station,
                                        context = context,
                                        isDark = isDark,
                                        isPlaying = isCurrentlyPlaying && isPlaying,
                                        isSelected = isCurrentlyPlaying,
                                        isFavoriteProvider = { station.uuid in favoriteUuidsState.value },
                                        onFavoriteToggle = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.toggleFavorite(station)
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (isCurrentlyPlaying) {
                                                viewModel.togglePlayPause()
                                            } else {
                                                viewModel.playStation(station, context)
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

        // ── Now Playing Banner ───────────────────────────────────────────────
        AnimatedVisibility(
            visible = currentStation != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
            ) + fadeIn(tween(200)),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            currentStation?.let { station ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    NowPlayingRadioBanner(
                        station = station,
                        isPlaying = isPlaying,
                        showWaveBars = showBannerWaveBars,
                        onPlayPause = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.togglePlayPause()
                        },
                        onStop = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.stopStation()
                        },
                        onVote = { viewModel.voteForStation(station) },
                        onExpand = { showExpandedPlayer = true }
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (currentStation != null) 96.dp else 8.dp)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// HERO HEADER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun RadioHeroHeader(isPlaying: Boolean = false) {
    val badgeScaleState = animateFloatAsState(
        targetValue = if (isPlaying) 1.08f else 1f,
        animationSpec = EqMotion.SpatialBouncy,
        label = "radioBadgeScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(YtmRadioRed)
                    .graphicsLayer {
                        val s = badgeScaleState.value
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    "Radio",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "50,000+ live stations worldwide",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = if (isPlaying) YtmRadioRed.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isPlaying) {
                    LiveDot()
                }
                Text(
                    text = if (isPlaying) "ON AIR" else "LIVE TUNER",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.8.sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isPlaying) YtmRadioRed else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// STATION CARD
// ─────────────────────────────────────────────────────────────────────────────

private val StationCardShape = RoundedCornerShape(14.dp)
private val StationLogoShape = RoundedCornerShape(8.dp)

@Composable
private fun StationCard(
    station: RadioStation,
    context: android.content.Context,
    isDark: Boolean,
    isPlaying: Boolean,
    isSelected: Boolean,
    isFavoriteProvider: () -> Boolean,
    onFavoriteToggle: () -> Unit,
    onClick: () -> Unit
) {
    val isFavorite = isFavoriteProvider()
    val bgColor by animateColorAsState(
        targetValue = when {
            isSelected && isDark -> YtmCardActiveDark
            isDark -> YtmCardDark
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "stationCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> YtmRadioRed
            isDark -> Color.White.copy(alpha = 0.06f)
            else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        },
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "stationCardBorder"
    )
    val favScaleState = animateFloatAsState(
        targetValue = if (isFavorite) 1.2f else 1f,
        animationSpec = EqMotion.SpatialBouncy,
        label = "favHeartScale"
    )
    val favColor by animateColorAsState(
        targetValue = if (isFavorite) {
            YtmRadioRed
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(180),
        label = "favHeartColor"
    )

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(StationCardShape)
            .background(bgColor)
            .border(1.5.dp, borderColor, StationCardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {

            // ── Logo + Play Indicator ──
            Box(modifier = Modifier.fillMaxWidth()) {
                // Station logo
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(StationLogoShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (station.faviconUrl.isNotEmpty()) {
                        val imageRequest = remember(station.faviconUrl, context) {
                            ImageRequest.Builder(context)
                                .data(station.faviconUrl)
                                .size(120, 120)
                                .allowHardware(true)
                                .crossfade(120)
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Live / playing indicator
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.5f, animationSpec = EqMotion.SpatialBouncy) + fadeIn(tween(150)),
                    exit = scaleOut(targetScale = 0.5f, animationSpec = tween(120)) + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(22.dp)
                    ) {
                        if (isPlaying) {
                            MiniPulseDot()
                        } else {
                            Icon(
                                Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ── Station Name ──
            Text(
                text = station.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 18.dynamicSp()
            )

            Spacer(modifier = Modifier.height(6.dp))

            // ── Country flag + codec badge + favourite ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (station.countryFlag.isNotEmpty()) {
                    Text(station.countryFlag, fontSize = 14.dynamicSp())
                }
                Spacer(modifier = Modifier.weight(1f))
                // Bitrate chip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        station.bitrateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                // Favourite toggle with bouncy heart pop and 48dp accessible hit target
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            role = Role.Switch
                            selected = isFavorite
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onFavoriteToggle
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from favourites" else "Add to favourites",
                        tint = favColor,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                val s = favScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// NOW PLAYING BANNER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun NowPlayingRadioBanner(
    station: RadioStation,
    isPlaying: Boolean,
    showWaveBars: Boolean = true,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onVote: () -> Unit,
    onExpand: () -> Unit
) {
    val bannerInteraction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .pressScale(bannerInteraction, pressedScale = 0.98f)
            .shadow(24.dp, RoundedCornerShape(28.dp), spotColor = MaterialTheme.colorScheme.primary.copy(0.3f)),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = bannerInteraction,
                    indication = null,
                    onClick = onExpand
                )
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Logo
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(40.dp)
            ) {
                if (station.faviconUrl.isNotEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(station.faviconUrl).crossfade(true).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.Radio, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Live dot + name
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveDot()
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                AnimatedContent(
                    targetState = station.name,
                    transitionSpec = { EqMotion.metadataSlideTransition() },
                    label = "radioBannerTitle"
                ) { stationName ->
                    Text(
                        stationName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Animated wave bars (shown when banner has comfortable width)
            AnimatedVisibility(
                visible = isPlaying && showWaveBars,
                enter = fadeIn(tween(180)) + expandHorizontally(animationSpec = EqMotion.SpatialSize),
                exit = fadeOut(tween(120)) + shrinkHorizontally(animationSpec = EqMotion.SpatialSize)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioWaveBars(
                        modifier = Modifier.size(26.dp, 18.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }

            // Play/Pause with icon morph
            IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = { EqMotion.iconMorphTransition() },
                    label = "radioPlayPauseMorph"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Stop
            IconButton(onClick = onStop, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.Stop,
                    contentDescription = "Stop",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(0.75f)
                )
            }

            // Vote
            IconButton(onClick = onVote, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.ThumbUp,
                    contentDescription = "Vote for station",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MICRO-COMPONENTS
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun LiveDot() {
    val infiniteTransition = rememberInfiniteTransition(label = "live")
    val alphaState = infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha"
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer { alpha = alphaState.value }
            .background(MaterialTheme.colorScheme.error, CircleShape)
    )
}

@Composable
private fun MiniPulseDot() {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scaleState = infiniteTransition.animateFloat(
        initialValue = 0.7f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "s"
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .background(Color.White.copy(0.9f), CircleShape)
        )
    }
}

@Composable
private fun RadioWaveBars(modifier: Modifier = Modifier, color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val bars = 4
    val phases = List(bars) { i ->
        infiniteTransition.animateFloat(
            initialValue = 0.2f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(400 + i * 80, easing = FastOutSlowInEasing),
                RepeatMode.Reverse,
                initialStartOffset = StartOffset(i * 100)
            ),
            label = "bar$i"
        )
    }
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val barW = size.width / (bars * 2f - 1)
        phases.forEachIndexed { i, phase ->
            val h = size.height * phase.value
            drawRoundRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(i * barW * 2, (size.height - h) / 2),
                size = androidx.compose.ui.geometry.Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2)
            )
        }
    }
}

@Composable
private fun RadioLoadingGrid(minCellSize: Dp = 156.dp) {
    val shimmerState = rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = 0.3f, targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "s"
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = minCellSize),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = false
    ) {
        items(
            count = 8,
            key = { index -> "radio_skeleton_$index" },
            contentType = { "radio_skeleton" }
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .graphicsLayer { alpha = shimmerState.value }
            ) {}
        }
    }
}

@Composable
private fun RadioError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Rounded.WifiOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun RadioEmptyState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Rounded.SearchOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "No stations found",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

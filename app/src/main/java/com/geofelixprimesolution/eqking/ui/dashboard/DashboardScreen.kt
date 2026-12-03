package com.geofelixprimesolution.eqking.ui.dashboard

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.audio.LocalMediaController
import com.geofelixprimesolution.eqking.ui.player.ExpandedPlayerSheet
import com.geofelixprimesolution.eqking.ui.player.MusicPlayerViewModel
import com.geofelixprimesolution.eqking.ui.radio.RadioScreen
import com.geofelixprimesolution.eqking.ui.theme.EqMotion
import com.geofelixprimesolution.eqking.ui.theme.pressScale

private val YtmBrandRed = Color(0xFFFF0033)
private val YtmPureDark = Color(0xFF030303)
private val YtmPivotDark = Color(0xFF1D1D1D)
private val YtmMiniPlayerDark = Color(0xFF212121)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: EqViewModel = viewModel(),
    playerViewModel: MusicPlayerViewModel = viewModel()
) {
    val isSpatialAudioEnabled by viewModel.isSpatialAudioEnabled.collectAsState()
    val isSpatialAudioAvailable = viewModel.isSpatialAudioAvailable

    var showSaveDialog by remember { mutableStateOf(false) }
    var showLoadSheet by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExpandedPlayer by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    val savedProfiles by viewModel.savedProfiles.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var isFullScreenPlayerOpen by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Window Size Class navigation chrome: Medium/Expanded widths (>= 600dp) or landscape compact height
        // use NavigationRail; Compact widths (< 600dp, including narrow split-screen) keep Bottom Pivot Bar.
        val useNavRail = maxWidth >= 600.dp || (maxWidth >= 520.dp && maxHeight < 480.dp)

        Scaffold(
            containerColor = if (isDark) YtmPureDark else MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                AnimatedVisibility(
                    visible = !useNavRail && !isFullScreenPlayerOpen,
                    enter = fadeIn(tween(240)) + slideInVertically(EqMotion.SpatialOffset) { it },
                    exit = fadeOut(tween(180)) + slideOutVertically(EqMotion.SpatialOffset) { it }
                ) {
                    YtmBottomNavigationChrome(
                        selectedTab = selectedTab,
                        playerViewModel = playerViewModel,
                        onSelectTab = { tab ->
                            if (selectedTab != tab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = tab
                            }
                        },
                        onOpenPlayerTab = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = 0
                        }
                    )
                }
            }
        ) { paddingValues ->
            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = useNavRail && !isFullScreenPlayerOpen,
                    enter = fadeIn(tween(200)) + expandHorizontally(EqMotion.SpatialSize),
                    exit = fadeOut(tween(150)) + shrinkHorizontally(EqMotion.SpatialSize)
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        NavigationRail(
                            containerColor = if (isDark) YtmPivotDark else MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Vertical + WindowInsetsSides.Start
                            ),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.weight(1f))
                            NavigationRailItem(
                                icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                                label = { Text("Home", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                selected = selectedTab == 0,
                                onClick = {
                                    if (selectedTab != 0) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTab = 0
                                    }
                                },
                                colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                            )
                            NavigationRailItem(
                                icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = "EQ") },
                                label = { Text("EQ", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                selected = selectedTab == 1,
                                onClick = {
                                    if (selectedTab != 1) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTab = 1
                                    }
                                },
                                colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                            )
                            NavigationRailItem(
                                icon = { Icon(Icons.Rounded.Radio, contentDescription = "Radio") },
                                label = { Text("Radio", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                selected = selectedTab == 2,
                                onClick = {
                                    if (selectedTab != 2) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTab = 2
                                    }
                                },
                                colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                            )
                            NavigationRailItem(
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                label = { Text("Settings", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                selected = selectedTab == 3,
                                onClick = {
                                    if (selectedTab != 3) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTab = 3
                                    }
                                },
                                colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                            )
                            Spacer(Modifier.weight(1f))
                        }
                        VerticalDivider(
                            thickness = 1.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }

            // Directional spatial tab transition with SaveableStateHolder so per-tab scroll/filter
            // state is preserved while giving smooth directional motion cues.
            val tabStateHolder = rememberSaveableStateHolder()
            AnimatedContent(
                modifier = Modifier.weight(1f),
                targetState = selectedTab,
                transitionSpec = {
                    EqMotion.directionalTabTransition(isForward = targetState >= initialState)
                },
                label = "TabTransition"
            ) { targetTab ->
                tabStateHolder.SaveableStateProvider(targetTab) {
                    when (targetTab) {
                        1 -> {
                            val isGlobalEqEnabled by viewModel.isGlobalEqEnabled.collectAsState()
                            val isAutoEqEnabled by viewModel.isAutoEqEnabled.collectAsState()
                            val isGraphicEqEnabled by viewModel.isGraphicEqEnabled.collectAsState()
                            val isBassTunerEnabled by viewModel.isBassTunerEnabled.collectAsState()
                            val bassBoostStrength by viewModel.bassBoostStrength.collectAsState()
                            val isReverbEnabled by viewModel.isReverbEnabled.collectAsState()
                            val reverbPreset by viewModel.reverbPreset.collectAsState()
                            val isLimiterEnabled by viewModel.isLimiterEnabled.collectAsState()
                            val limiterThreshold by viewModel.limiterThreshold.collectAsState()
                            val channelBalance by viewModel.channelBalance.collectAsState()
                            val activePresetName by viewModel.activePresetName.collectAsState()
                            var selectedEqCategory by rememberSaveable { mutableStateOf("All") }
                            val eqCategories = remember {
                                listOf("All", "AutoEq", "Graphic EQ", "Spatial & Bass", "Reverb & Limiter", "Balance")
                            }

                            @Suppress("UnusedBoxWithConstraintsScope")
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (isDark) YtmPureDark else MaterialTheme.colorScheme.background)
                                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                            ) {
                                val isExpandedStudio = maxWidth >= 760.dp
                                val contentMaxWidth = if (isExpandedStudio) 1120.dp else 720.dp
                                val autoEqActive = isAutoEqEnabled && isGlobalEqEnabled
                                val graphicEqActive = isGraphicEqEnabled && isGlobalEqEnabled
                                var isGraphicEqMinimized by rememberSaveable { mutableStateOf(false) }
                                val minimizeChevronRotState = animateFloatAsState(
                                    targetValue = if (isGraphicEqMinimized) 180f else 0f,
                                    animationSpec = EqMotion.SpatialFast,
                                    label = "graphicEqMinimizeChevron"
                                )
                                val spatialActive = isSpatialAudioEnabled && isGlobalEqEnabled
                                val bassActive = isBassTunerEnabled && isGlobalEqEnabled
                                val reverbActive = isReverbEnabled && isGlobalEqEnabled
                                val limiterActive = isLimiterEnabled && isGlobalEqEnabled
                                val isBalanceShifted = kotlin.math.abs(channelBalance) > 0.05f

                                val autoEqSection: @Composable () -> Unit = {
                                    EqModuleCard(isActive = autoEqActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleAutoEq(!autoEqActive)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Headphones,
                                                    contentDescription = null,
                                                    tint = if (autoEqActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    "AutoEq",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Switch(
                                                checked = autoEqActive,
                                                onCheckedChange = { enabled ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleAutoEq(enabled)
                                                }
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = autoEqActive,
                                            enter = EqMotion.cardExpandEnter(),
                                            exit = EqMotion.cardCollapseExit()
                                        ) {
                                            Column {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                DeviceCard(viewModel)
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text(
                                                    text = "OEM Signature Sounds",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                                )
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    items(
                                                        items = viewModel.oemPresets,
                                                        key = { it.name },
                                                        contentType = { "oem_preset_chip" }
                                                    ) { preset ->
                                                        val isPresetSelected = activePresetName == preset.name
                                                        val chipInteraction = remember { MutableInteractionSource() }
                                                        val chipBg by animateColorAsState(
                                                            targetValue = if (isPresetSelected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                                            },
                                                            animationSpec = tween(180),
                                                            label = "oemChipBg"
                                                        )
                                                        val chipFg by animateColorAsState(
                                                            targetValue = if (isPresetSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            },
                                                            animationSpec = tween(180),
                                                            label = "oemChipFg"
                                                        )
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = chipBg,
                                                            modifier = Modifier
                                                                .heightIn(min = 40.dp)
                                                                .pressScale(chipInteraction)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .semantics { selected = isPresetSelected }
                                                                .clickable(
                                                                    interactionSource = chipInteraction,
                                                                    indication = LocalIndication.current
                                                                ) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    viewModel.loadFactoryPreset(preset)
                                                                }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                                            ) {
                                                                Text(
                                                                    text = preset.name,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                                                    color = chipFg,
                                                                    maxLines = 1,
                                                                    softWrap = false
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val graphicEqSection: @Composable () -> Unit = {
                                    EqModuleCard(isActive = graphicEqActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    if (!isGraphicEqEnabled) {
                                                        viewModel.toggleGraphicEq(true)
                                                        isGraphicEqMinimized = false
                                                    } else if (graphicEqActive) {
                                                        isGraphicEqMinimized = !isGraphicEqMinimized
                                                    } else {
                                                        viewModel.toggleGraphicEq(true)
                                                    }
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.GraphicEq,
                                                    contentDescription = null,
                                                    tint = if (graphicEqActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "Graphic Equalizer",
                                                        style = MaterialTheme.typography.titleLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    AnimatedVisibility(
                                                        visible = graphicEqActive && isGraphicEqMinimized,
                                                        enter = fadeIn(tween(180)) + expandVertically(EqMotion.SpatialSize),
                                                        exit = fadeOut(tween(140)) + shrinkVertically(EqMotion.SpatialSize)
                                                    ) {
                                                        Text(
                                                            text = "Minimized · Preset: $activePresetName",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                AnimatedVisibility(
                                                    visible = graphicEqActive,
                                                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.8f, animationSpec = EqMotion.SpatialFast),
                                                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.8f, animationSpec = tween(140))
                                                ) {
                                                    val minInteraction = remember { MutableInteractionSource() }
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .pressScale(minInteraction, pressedScale = 0.88f)
                                                            .clip(CircleShape)
                                                            .clickable(
                                                                interactionSource = minInteraction,
                                                                indication = LocalIndication.current
                                                            ) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                isGraphicEqMinimized = !isGraphicEqMinimized
                                                            }
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                            modifier = Modifier.size(36.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                                                    contentDescription = if (isGraphicEqMinimized) "Expand Graphic Equalizer" else "Minimize Graphic Equalizer",
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier
                                                                        .size(22.dp)
                                                                        .graphicsLayer { rotationZ = minimizeChevronRotState.value }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Switch(
                                                    checked = graphicEqActive,
                                                    onCheckedChange = { enabled ->
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                        if (enabled) isGraphicEqMinimized = false
                                                        viewModel.toggleGraphicEq(enabled)
                                                    }
                                                )
                                            }
                                        }

                                        AnimatedVisibility(
                                            visible = graphicEqActive && !isGraphicEqMinimized,
                                            enter = EqMotion.cardExpandEnter(),
                                            exit = EqMotion.cardCollapseExit()
                                        ) {
                                            Column {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                FluidEqBox(
                                                    viewModel = viewModel,
                                                    onDragStateChange = { isDragging ->
                                                        if (!isDragging) viewModel.commitBandEdits()
                                                    }
                                                )
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    TextButton(
                                                        onClick = { showLoadSheet = true },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text("My Presets")
                                                    }
                                                    TextButton(
                                                        onClick = { showSaveDialog = true },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text("Save Current")
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = "Classic Targets",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                                )
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    items(
                                                        items = viewModel.factoryPresets,
                                                        key = { it.name },
                                                        contentType = { "factory_preset_chip" }
                                                    ) { preset ->
                                                        val isPresetSelected = activePresetName == preset.name
                                                        val chipInteraction = remember { MutableInteractionSource() }
                                                        val chipBg by animateColorAsState(
                                                            targetValue = if (isPresetSelected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.surface
                                                            },
                                                            animationSpec = tween(180),
                                                            label = "factoryChipBg"
                                                        )
                                                        val chipFg by animateColorAsState(
                                                            targetValue = if (isPresetSelected) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            },
                                                            animationSpec = tween(180),
                                                            label = "factoryChipFg"
                                                        )
                                                        val chipBorder by animateColorAsState(
                                                            targetValue = if (isPresetSelected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceVariant
                                                            },
                                                            animationSpec = tween(180),
                                                            label = "factoryChipBorder"
                                                        )
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = chipBg,
                                                            border = BorderStroke(1.dp, chipBorder),
                                                            modifier = Modifier
                                                                .heightIn(min = 40.dp)
                                                                .pressScale(chipInteraction)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .semantics { selected = isPresetSelected }
                                                                .clickable(
                                                                    interactionSource = chipInteraction,
                                                                    indication = LocalIndication.current
                                                                ) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    viewModel.loadFactoryPreset(preset)
                                                                }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                                            ) {
                                                                Text(
                                                                    text = preset.name,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                                                    color = chipFg,
                                                                    maxLines = 1,
                                                                    softWrap = false
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val spatialAndBassSection: @Composable () -> Unit = {
                                    EqModuleCard(isActive = spatialActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    enabled = isSpatialAudioAvailable,
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleSpatialAudio(!spatialActive)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = null,
                                                    tint = if (spatialActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "Spatial Audio",
                                                        style = MaterialTheme.typography.titleLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        "3D Surround Simulation",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Switch(
                                                checked = spatialActive,
                                                onCheckedChange = { enabled ->
                                                    if (isSpatialAudioAvailable) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                        viewModel.toggleSpatialAudio(enabled)
                                                    }
                                                },
                                                enabled = isSpatialAudioAvailable
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    EqModuleCard(isActive = bassActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleBassTuner(!bassActive)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Speaker,
                                                    contentDescription = null,
                                                    tint = if (bassActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    "Bass Tuner",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Switch(
                                                checked = bassActive,
                                                onCheckedChange = { enabled ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleBassTuner(enabled)
                                                }
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = bassActive,
                                            enter = EqMotion.cardExpandEnter(),
                                            exit = EqMotion.cardCollapseExit()
                                        ) {
                                            Column {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(bottom = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Strength",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "${(bassBoostStrength * 100).toInt()}%",
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Slider(
                                                    value = bassBoostStrength,
                                                    onValueChange = { viewModel.updateBassStrength(it) },
                                                    valueRange = 0f..1f,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }

                                val reverbAndLimiterSection: @Composable () -> Unit = {
                                    EqModuleCard(isActive = reverbActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleReverb(!reverbActive)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Waves,
                                                    contentDescription = null,
                                                    tint = if (reverbActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    "Reverberation",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Switch(
                                                checked = reverbActive,
                                                onCheckedChange = { enabled ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleReverb(enabled)
                                                }
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = reverbActive,
                                            enter = EqMotion.cardExpandEnter(),
                                            exit = EqMotion.cardCollapseExit()
                                        ) {
                                            Column {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                val reverbOptions = remember {
                                                    listOf(
                                                        Pair("None", android.media.audiofx.PresetReverb.PRESET_NONE),
                                                        Pair("Small Room", android.media.audiofx.PresetReverb.PRESET_SMALLROOM),
                                                        Pair("Medium Room", android.media.audiofx.PresetReverb.PRESET_MEDIUMROOM),
                                                        Pair("Large Room", android.media.audiofx.PresetReverb.PRESET_LARGEROOM),
                                                        Pair("Medium Hall", android.media.audiofx.PresetReverb.PRESET_MEDIUMHALL),
                                                        Pair("Large Hall", android.media.audiofx.PresetReverb.PRESET_LARGEHALL),
                                                        Pair("Plate", android.media.audiofx.PresetReverb.PRESET_PLATE)
                                                    )
                                                }

                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    items(
                                                        items = reverbOptions,
                                                        key = { it.first },
                                                        contentType = { "reverb_chip" }
                                                    ) { (label, value) ->
                                                        val isSelected = reverbPreset == value
                                                        val chipInteraction = remember { MutableInteractionSource() }
                                                        val chipBg by animateColorAsState(
                                                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                            animationSpec = tween(180),
                                                            label = "reverbChipBg"
                                                        )
                                                        val chipFg by animateColorAsState(
                                                            targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                            animationSpec = tween(180),
                                                            label = "reverbChipFg"
                                                        )
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = chipBg,
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                                                            modifier = Modifier
                                                                .heightIn(min = 40.dp)
                                                                .pressScale(chipInteraction)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .semantics { selected = isSelected }
                                                                .clickable(
                                                                    interactionSource = chipInteraction,
                                                                    indication = LocalIndication.current
                                                                ) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    viewModel.updateReverbPreset(value)
                                                                }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                                            ) {
                                                                Text(
                                                                    text = label,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                                    color = chipFg,
                                                                    maxLines = 1,
                                                                    softWrap = false
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    EqModuleCard(isActive = limiterActive) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleLimiter(!limiterActive)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Speed,
                                                    contentDescription = null,
                                                    tint = if (limiterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    "Limiter",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Switch(
                                                checked = limiterActive,
                                                onCheckedChange = { enabled ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (enabled && !isGlobalEqEnabled) viewModel.toggleGlobalEq(true)
                                                    viewModel.toggleLimiter(enabled)
                                                }
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = limiterActive,
                                            enter = EqMotion.cardExpandEnter(),
                                            exit = EqMotion.cardCollapseExit()
                                        ) {
                                            Column {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(bottom = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Threshold",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "${limiterThreshold.toInt()} dB",
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Slider(
                                                    value = limiterThreshold,
                                                    onValueChange = { viewModel.updateLimiterThreshold(it) },
                                                    valueRange = -30f..0f,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }

                                val channelBalanceSection: @Composable () -> Unit = {
                                    EqModuleCard(isActive = isBalanceShifted) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.CompareArrows,
                                                    contentDescription = null,
                                                    tint = if (isBalanceShifted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    "Channel Balance",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            AnimatedVisibility(
                                                visible = isBalanceShifted,
                                                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f, animationSpec = EqMotion.SpatialFast),
                                                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120))
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        viewModel.updateChannelBalance(0f)
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Center", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))
                                        val balanceLabel = when {
                                            channelBalance < -0.05f -> "L ${(channelBalance * -100).toInt()}%"
                                            channelBalance > 0.05f -> "R ${(channelBalance * 100).toInt()}%"
                                            else -> "Center"
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Pan",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = balanceLabel,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = if (isBalanceShifted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Slider(
                                            value = channelBalance,
                                            onValueChange = { viewModel.updateChannelBalance(it) },
                                            valueRange = -1f..1f,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                val supportDeveloperSection: @Composable () -> Unit = {
                                    val donateInteraction = remember { MutableInteractionSource() }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isDark) Color(0xFF181818) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .pressScale(donateInteraction)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable(
                                                interactionSource = donateInteraction,
                                                indication = LocalIndication.current
                                            ) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, "https://www.paypal.com/donate?business=amassomago@gmail.com&item_name=Support+Eqking+Development".toUri())
                                                    context.startActivity(intent)
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_paypal),
                                                contentDescription = "PayPal Logo",
                                                tint = Color.Unspecified,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                "Support the Developer",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Authentic YouTube Music Top Ambient Gradient Wash
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(280.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    if (isGlobalEqEnabled) YtmBrandRed.copy(alpha = if (isDark) 0.28f else 0.14f)
                                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(paddingValues)
                                        .padding(top = if (useNavRail) 8.dp else 12.dp, start = 20.dp, end = 20.dp)
                                        .verticalScroll(state = scrollState),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = contentMaxWidth)
                                    ) {
                                        // ── YouTube Music Top App Bar (Emblem + "Eqking" + Quick Actions + Master Switch) ──
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(YtmBrandRed),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.GraphicEq,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "Eqking",
                                                        style = MaterialTheme.typography.headlineSmall.copy(
                                                            fontWeight = FontWeight.ExtraBold,
                                                            letterSpacing = (-0.5).sp
                                                        ),
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    AnimatedContent(
                                                        targetState = isGlobalEqEnabled to activePresetName,
                                                        transitionSpec = { EqMotion.metadataSlideTransition(targetState.first) },
                                                        label = "masterStatusSubtitle"
                                                    ) { (active, preset) ->
                                                        Text(
                                                            text = if (active) "DSP Active · $preset" else "DSP Bypassed · Tap to activate",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = if (active) YtmBrandRed else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { showLoadSheet = true },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.LibraryMusic,
                                                        contentDescription = "My Presets",
                                                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { showSaveDialog = true },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.BookmarkAdd,
                                                        contentDescription = "Save Current Preset",
                                                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Switch(
                                                    checked = isGlobalEqEnabled,
                                                    onCheckedChange = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.toggleGlobalEq(it)
                                                    },
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = Color.White,
                                                        checkedTrackColor = YtmBrandRed
                                                    )
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        // ── YouTube Music Filter Chip Cloud (chip_cloud) ──
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(
                                                items = eqCategories,
                                                key = { it },
                                                contentType = { "eq_category_chip" }
                                            ) { category ->
                                                val isSelected = selectedEqCategory == category
                                                val chipBg by animateColorAsState(
                                                    targetValue = if (isSelected) {
                                                        MaterialTheme.colorScheme.onBackground
                                                    } else {
                                                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f)
                                                    },
                                                    animationSpec = tween(180),
                                                    label = "eqChipBg_$category"
                                                )
                                                val chipFg by animateColorAsState(
                                                    targetValue = if (isSelected) {
                                                        if (isDark) YtmPureDark else MaterialTheme.colorScheme.background
                                                    } else {
                                                        MaterialTheme.colorScheme.onBackground
                                                    },
                                                    animationSpec = tween(180),
                                                    label = "eqChipFg_$category"
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = chipBg,
                                                    border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)),
                                                    modifier = Modifier
                                                        .heightIn(min = 38.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .semantics {
                                                            selected = isSelected
                                                            role = Role.Tab
                                                        }
                                                        .clickable {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            selectedEqCategory = category
                                                        }
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                    ) {
                                                        Text(
                                                            text = category,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            color = chipFg,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        if (isExpandedStudio && selectedEqCategory == "All") {
                                            // ── Expanded Tablet / Wide Studio 2-Column Console ──
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1.15f),
                                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                                ) {
                                                    graphicEqSection()
                                                    channelBalanceSection()
                                                }
                                                Column(
                                                    modifier = Modifier.weight(0.85f),
                                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                                ) {
                                                    autoEqSection()
                                                    spatialAndBassSection()
                                                    reverbAndLimiterSection()
                                                    supportDeveloperSection()
                                                }
                                            }
                                        } else {
                                            // ── Compact / Medium Single-Column or Filtered View ──
                                            if (selectedEqCategory == "All" || selectedEqCategory == "AutoEq") {
                                                autoEqSection()
                                                Spacer(modifier = Modifier.height(14.dp))
                                            }
                                            if (selectedEqCategory == "All" || selectedEqCategory == "Graphic EQ") {
                                                graphicEqSection()
                                                Spacer(modifier = Modifier.height(14.dp))
                                            }
                                            if (selectedEqCategory == "All" || selectedEqCategory == "Spatial & Bass") {
                                                spatialAndBassSection()
                                                Spacer(modifier = Modifier.height(14.dp))
                                            }
                                            if (selectedEqCategory == "All" || selectedEqCategory == "Reverb & Limiter") {
                                                reverbAndLimiterSection()
                                                Spacer(modifier = Modifier.height(14.dp))
                                            }
                                            if (selectedEqCategory == "All" || selectedEqCategory == "Balance") {
                                                channelBalanceSection()
                                                Spacer(modifier = Modifier.height(24.dp))
                                            }
                                            supportDeveloperSection()
                                        }

                                        Spacer(modifier = Modifier.height(48.dp))
                                    }
                                }
                            }
                        }
                        0 -> com.geofelixprimesolution.eqking.ui.player.HomePlayerScreen(
                            playerViewModel = playerViewModel,
                            paddingValues = paddingValues,
                            onFullScreenVisibilityChanged = { isFullScreenPlayerOpen = it }
                        )
                        2 -> RadioScreen(paddingValues)
                        3 -> com.geofelixprimesolution.eqking.ui.settings.SettingsFullScreen(paddingValues)
                    }
                }
            }
        } // end Row

        // Expanded Player Sheet
        if (showExpandedPlayer) {
            ExpandedPlayerSheet(
                playerViewModel = playerViewModel,
                onDismiss = { showExpandedPlayer = false }
            )
        }

        // Save Dialog
        if (showSaveDialog) {
            var setAsStartup by remember { mutableStateOf(false) }
            val currentStartup by viewModel.startupPresetName.collectAsState()
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                title = { Text("Name Your Wave", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            label = { Text("Preset Name", style = MaterialTheme.typography.bodyMedium) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { setAsStartup = !setAsStartup }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = setAsStartup,
                                onCheckedChange = { setAsStartup = it }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Set as Startup Preset",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Auto-load this preset every time Eqking starts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (currentStartup != null && currentStartup != newProfileName) {
                            Text(
                                "Current startup: \"$currentStartup\" — saving with this box checked will replace it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newProfileName.isNotBlank()) {
                                viewModel.saveCurrentProfile(newProfileName)
                                if (setAsStartup) viewModel.setStartupPreset(newProfileName)
                                newProfileName = ""
                                setAsStartup = false
                                showSaveDialog = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveDialog = false }) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }

        // Load Sheet
        if (showLoadSheet) {
            ModalBottomSheet(
                onDismissRequest = { showLoadSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Your Waves",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showImportDialog = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.FileUpload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Import",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val currentName = viewModel.activePresetName.value
                                        val exported = viewModel.exportCurrentPresetText()
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Eqking Preset: $currentName")
                                            putExtra(Intent.EXTRA_TEXT, exported)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Export EQ Preset"))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Export",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))

                    if (savedProfiles.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "No presets saved yet. Save a wave or import an AutoEQ file.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.heightIn(max = 380.dp)
                        ) {
                            items(
                                items = savedProfiles,
                                key = { it.name },
                                contentType = { "saved_profile_card" }
                            ) { profile ->
                                val profileInteraction = remember { MutableInteractionSource() }
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(profileInteraction)
                                        .clickable(interactionSource = profileInteraction, indication = LocalIndication.current) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.loadProfile(profile)
                                            showLoadSheet = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                profile.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (profile.isSpatialAudioEnabled) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    "3D Spatial Audio",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            IconButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val exported = viewModel.exportProfileText(profile)
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, "Eqking Preset: ${profile.name}")
                                                        putExtra(Intent.EXTRA_TEXT, exported)
                                                    }
                                                    context.startActivity(Intent.createChooser(shareIntent, "Share ${profile.name}"))
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .background(
                                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                                        CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Share,
                                                    contentDescription = "Share ${profile.name}",
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.deleteProfile(profile) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .background(MaterialTheme.colorScheme.errorContainer, CircleShape)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete ${profile.name}", tint = MaterialTheme.colorScheme.onErrorContainer)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // Import Preset Dialog (AutoEQ GraphicEQ .txt, Equalizer APO, or Eqking JSON)
        if (showImportDialog) {
            var importText by remember { mutableStateOf("") }
            var importName by remember { mutableStateOf("") }
            var importError by remember { mutableStateOf<String?>(null) }
            val livePreview = remember(importText, importName) {
                if (importText.isBlank()) null
                else com.geofelixprimesolution.eqking.audio.EqPresetTransfer.parseImport(
                    importText,
                    importName.ifBlank { "Imported Wave" }
                ).getOrNull()
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        val content = try {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                val maxBytes = 256 * 1024
                                val buffer = ByteArray(8192)
                                val out = java.io.ByteArrayOutputStream()
                                var total = 0
                                while (total < maxBytes) {
                                    val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                                    if (read <= 0) break
                                    out.write(buffer, 0, read)
                                    total += read
                                }
                                out.toString(Charsets.UTF_8.name())
                            }
                        } catch (_: Exception) {
                            null
                        }
                        val fileName = uri.lastPathSegment
                            ?.substringAfterLast('/')
                            ?.substringBeforeLast('.')
                            ?.replace('_', ' ')
                            ?.trim()
                            .orEmpty()
                        withContext(Dispatchers.Main) {
                            if (content != null) {
                                importText = content
                                if (importName.isBlank() && fileName.isNotBlank()) {
                                    importName = fileName
                                }
                                importError = null
                            } else {
                                importError = "Could not read selected file."
                            }
                        }
                    }
                }
            }

            AlertDialog(
                onDismissRequest = { showImportDialog = false },
                title = { Text("Import EQ Preset", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "Load an AutoEQ GraphicEQ (.txt), Equalizer APO, or Eqking JSON preset.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose .txt or .json file")
                        }
                        OutlinedTextField(
                            value = importName,
                            onValueChange = { importName = it },
                            label = { Text("Preset Name (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = importText,
                            onValueChange = {
                                importText = it
                                importError = null
                            },
                            label = { Text("Paste AutoEQ / JSON text") },
                            placeholder = { Text("GraphicEQ: 62 4.0; 125 2.5; ...") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (livePreview != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Ready · ${livePreview.sourceFormat} (${livePreview.name})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else if (importError != null) {
                            Text(
                                text = importError!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val result = viewModel.importPresetText(
                                rawText = importText,
                                fallbackName = importName.ifBlank { "Imported Wave" },
                                saveToLibrary = true
                            )
                            result.onSuccess {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showImportDialog = false
                                showLoadSheet = false
                            }.onFailure { err ->
                                importError = err.message ?: "Invalid preset format."
                            }
                        },
                        enabled = importText.isNotBlank(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Import & Apply")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showImportDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
        } // end Scaffold
    } // end BoxWithConstraints
}

/**
 * Animated DSP module container card that subtly tints its surface and border
 * when its audio effect stage is active.
 */
@Composable
private fun EqModuleCard(
    isActive: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor by animateColorAsState(
        targetValue = when {
            isDark && isActive -> Color(0xFF212121)
            isDark -> Color(0xFF181818)
            isActive -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "moduleCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            isDark -> Color.White.copy(alpha = 0.06f)
            else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "moduleCardBorder"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

private data class YtmPivotTab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

/**
 * Authentic YouTube Music Bottom Chrome:
 * 1. Persistent docked full-width Mini-Player (`#212121`) on non-Player tabs (`EQ`, `Settings`, and `Radio` when no live radio banner is active).
 * 2. Flat full-width 4-tab Pivot Bar (`#1D1D1D`) with vertical icon + label (`#FFFFFF` selected, `#909090` unselected).
 */
@Composable
private fun YtmBottomNavigationChrome(
    selectedTab: Int,
    playerViewModel: MusicPlayerViewModel,
    onSelectTab: (Int) -> Unit,
    onOpenPlayerTab: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val nowPlaying by playerViewModel.nowPlaying.collectAsState()
    val isLiveStream = nowPlaying.isLiveStream || nowPlaying.sourceApp == "Live Stream"

    val tabs = remember {
        listOf(
            YtmPivotTab("Home", Icons.Rounded.PlayCircle),
            YtmPivotTab("EQ", Icons.Rounded.GraphicEq),
            YtmPivotTab("Radio", Icons.Rounded.Radio),
            YtmPivotTab("Settings", Icons.Rounded.Settings)
        )
    }

    val showDockedMiniPlayer = selectedTab != 0 && !(selectedTab == 2 && isLiveStream)
    val progressFraction = if (nowPlaying.durationMs > 0L) {
        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isDark) YtmPivotDark else MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
    ) {
        // ── Persistent Docked YouTube Music Mini-Player Bar ──
        AnimatedVisibility(
            visible = showDockedMiniPlayer,
            enter = fadeIn(tween(180)) + expandVertically(animationSpec = EqMotion.SpatialSize),
            exit = fadeOut(tween(140)) + shrinkVertically(animationSpec = EqMotion.SpatialSize)
        ) {
            Surface(
                color = if (isDark) YtmMiniPlayerDark else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenPlayerTab)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Thin top progress line
                    LinearProgressIndicator(
                        progress = { if (isLiveStream && nowPlaying.isPlaying) 1f else progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = if (isLiveStream) YtmBrandRed else MaterialTheme.colorScheme.onSurface,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 42dp rounded-square thumbnail (4dp corner radius)
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            val art = nowPlaying.albumArt
                            if (art != null) {
                                val imageBitmap = remember(art) { art.asImageBitmap() }
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Mini artwork",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = if (isLiveStream) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = if (isLiveStream) YtmBrandRed else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Title + Artist
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nowPlaying.title.ifEmpty { "Ready to Play" },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isLiveStream) {
                                    "LIVE RADIO · ${nowPlaying.artist.ifEmpty { "Worldwide" }}"
                                } else {
                                    nowPlaying.artist.ifEmpty { "Tap to open Player & Library" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Play / Pause button (48dp minimum touch target)
                        IconButton(
                            onClick = { playerViewModel.togglePlayPause() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            val playing = nowPlaying.isPlaying
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        // Next / Stop button (48dp minimum touch target)
                        IconButton(
                            onClick = {
                                if (isLiveStream) {
                                    LocalMediaController.stopRadioStream()
                                } else {
                                    playerViewModel.skipNext()
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiveStream) Icons.Rounded.Stop else Icons.Rounded.SkipNext,
                                contentDescription = if (isLiveStream) "Stop" else "Next",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Top hairline divider for the Pivot Bar
        HorizontalDivider(
            thickness = 0.5.dp,
            color = if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )

        // ── Authentic YouTube Music Flat Full-Width Pivot Bar ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, item ->
                val isSelected = selectedTab == index
                val tabInteraction = remember { MutableInteractionSource() }
                val iconScaleState = animateFloatAsState(
                    targetValue = if (isSelected) 1.06f else 1.0f,
                    animationSpec = EqMotion.SpatialFast,
                    label = "ytmPivotScale_$index"
                )
                val itemColor by animateColorAsState(
                    targetValue = when {
                        isSelected && isDark -> Color.White
                        isSelected -> MaterialTheme.colorScheme.primary
                        isDark -> Color(0xFFB3B3B3)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "ytmPivotColor_$index"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 58.dp)
                        .semantics {
                            selected = isSelected
                            role = Role.Tab
                        }
                        .pressScale(tabInteraction, pressedScale = 0.92f)
                        .clickable(
                            interactionSource = tabInteraction,
                            indication = null
                        ) { onSelectTab(index) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = itemColor,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                val s = iconScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

package com.geofelixprimesolution.eqking.ui.dashboard

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geofelixprimesolution.eqking.R
import com.geofelixprimesolution.eqking.data.EqProfile
import com.geofelixprimesolution.eqking.ui.player.ExpandedPlayerSheet
import com.geofelixprimesolution.eqking.ui.player.MusicPlayerViewModel
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.PlayCircle
import com.geofelixprimesolution.eqking.ui.radio.RadioScreen
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import com.geofelixprimesolution.eqking.ui.settings.SettingsSheet
import com.geofelixprimesolution.eqking.ui.theme.pressScale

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
    var showExpandedPlayer by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    val savedProfiles by viewModel.savedProfiles.collectAsState()
    
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var isFullScreenPlayerOpen by remember { mutableStateOf(false) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            AnimatedVisibility(
                visible = !isLandscape && !isFullScreenPlayerOpen,
                enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { it },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it }
            ) {
                IndustryPillBottomBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        if (selectedTab != tab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = tab
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        Row(modifier = Modifier.fillMaxSize()) {
        if (isLandscape) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxHeight()
            ) {
                Spacer(Modifier.weight(1f))
                NavigationRailItem(
                    icon = { Icon(Icons.Rounded.PlayCircle, contentDescription = "Player") },
                    label = { Text("Player") },
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                )
                NavigationRailItem(
                    icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = "EQ") },
                    label = { Text("EQ") },
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                )
                NavigationRailItem(
                    icon = { Icon(Icons.Rounded.Radio, contentDescription = "Radio") },
                    label = { Text("Radio") },
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                )
                NavigationRailItem(
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                )
                Spacer(Modifier.weight(1f))
            }
        }
        // PERF: Material "fade-through" instead of slide+fade. The incoming tab is composed
        // while the outgoing one fades out quickly, so there is no full-width double layer
        // moving across the screen, and SizeTransform is disabled (both tabs fill max size).
        // SaveableStateHolder keeps per-tab rememberSaveable state (scroll, pager, filters)
        // so revisiting a tab restores instantly instead of resetting.
        val tabStateHolder = rememberSaveableStateHolder()
        AnimatedContent(
            modifier = Modifier.weight(1f),
            targetState = selectedTab,
            transitionSpec = {
                (fadeIn(tween(durationMillis = 150, delayMillis = 30, easing = LinearOutSlowInEasing)) togetherWith
                    fadeOut(tween(durationMillis = 80, easing = FastOutLinearInEasing)))
                    .using(null)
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

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .padding(top = if (isLandscape) 12.dp else 24.dp, start = 24.dp, end = 24.dp)
                            .verticalScroll(state = scrollState),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Header with Master Power Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    "Eqking",
                                    style = if (isLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                                    letterSpacing = (-0.5).sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (!isLandscape) {
                                    Text(
                                        "Master your sound.",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                    )
                                }
                            }
                            
                            Switch(
                                checked = isGlobalEqEnabled,
                                onCheckedChange = { 
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleGlobalEq(it) 
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(if (isLandscape) 12.dp else 24.dp))

                        // AutoEq Section (Device Tuning)
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("AutoEq", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Switch(
                                        checked = isAutoEqEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleAutoEq(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled
                                    )
                                }
                                
                                AnimatedVisibility(visible = isAutoEqEnabled && isGlobalEqEnabled) {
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
                                            items(viewModel.oemPresets) { preset ->
                                                val chipInteraction = remember { MutableInteractionSource() }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                                    modifier = Modifier
                                                        .pressScale(chipInteraction)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable(
                                                            interactionSource = chipInteraction,
                                                            indication = LocalIndication.current
                                                        ) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            viewModel.loadFactoryPreset(preset)
                                                        }
                                                ) {
                                                    Text(
                                                        text = preset.name,
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Graphic Equalizer Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Graphic Equalizer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Switch(
                                        checked = isGraphicEqEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleGraphicEq(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled
                                    )
                                }
                                
                                AnimatedVisibility(visible = isGraphicEqEnabled && isGlobalEqEnabled) {
                                    Column {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        FluidEqBox(
                                            viewModel = viewModel,
                                            onDragStateChange = { isDragging ->
                                                if (!isDragging) viewModel.commitBandEdits()
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            TextButton(onClick = { showLoadSheet = true }) {
                                                Text("My Presets")
                                            }
                                            TextButton(onClick = { showSaveDialog = true }) {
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
                                            items(viewModel.factoryPresets) { preset ->
                                                val chipInteraction = remember { MutableInteractionSource() }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                                                    modifier = Modifier
                                                        .pressScale(chipInteraction)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable(
                                                            interactionSource = chipInteraction,
                                                            indication = LocalIndication.current
                                                        ) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            viewModel.loadFactoryPreset(preset)
                                                        }
                                                ) {
                                                    Text(
                                                        text = preset.name,
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Spatial Audio Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Spatial Audio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            Text("3D Surround Simulation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Switch(
                                        checked = isSpatialAudioEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled && isSpatialAudioAvailable) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleSpatialAudio(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled && isSpatialAudioAvailable
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Bass Tuner Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Speaker, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Bass Tuner", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Switch(
                                        checked = isBassTunerEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleBassTuner(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled
                                    )
                                }
                                
                                AnimatedVisibility(visible = isBassTunerEnabled && isGlobalEqEnabled) {
                                    Column {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Strength: ${(bassBoostStrength * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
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

                        Spacer(modifier = Modifier.height(16.dp))

                        // Reverberation Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Waves, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Reverberation", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Switch(
                                        checked = isReverbEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleReverb(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled
                                    )
                                }
                                
                                AnimatedVisibility(visible = isReverbEnabled && isGlobalEqEnabled) {
                                    Column {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        val reverbOptions = listOf(
                                            Pair("None", android.media.audiofx.PresetReverb.PRESET_NONE),
                                            Pair("Small Room", android.media.audiofx.PresetReverb.PRESET_SMALLROOM),
                                            Pair("Medium Room", android.media.audiofx.PresetReverb.PRESET_MEDIUMROOM),
                                            Pair("Large Room", android.media.audiofx.PresetReverb.PRESET_LARGEROOM),
                                            Pair("Medium Hall", android.media.audiofx.PresetReverb.PRESET_MEDIUMHALL),
                                            Pair("Large Hall", android.media.audiofx.PresetReverb.PRESET_LARGEHALL),
                                            Pair("Plate", android.media.audiofx.PresetReverb.PRESET_PLATE)
                                        )
                                        
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            items(reverbOptions) { (label, value) ->
                                                val isSelected = reverbPreset == value
                                                val chipInteraction = remember { MutableInteractionSource() }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                                                    modifier = Modifier
                                                        .pressScale(chipInteraction)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable(
                                                            interactionSource = chipInteraction,
                                                            indication = LocalIndication.current
                                                        ) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            viewModel.updateReverbPreset(value)
                                                        }
                                                ) {
                                                    Text(
                                                        text = label,
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Limiter Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Limiter", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Switch(
                                        checked = isLimiterEnabled && isGlobalEqEnabled,
                                        onCheckedChange = { 
                                            if(isGlobalEqEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleLimiter(it) 
                                            }
                                        },
                                        enabled = isGlobalEqEnabled
                                    )
                                }
                                
                                AnimatedVisibility(visible = isLimiterEnabled && isGlobalEqEnabled) {
                                    Column {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Threshold: ${limiterThreshold.toInt()} dB",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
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

                        Spacer(modifier = Modifier.height(16.dp))

                        // Channel Balance Section
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text("Channel Balance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    if (kotlin.math.abs(channelBalance) > 0.05f) {
                                        TextButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.updateChannelBalance(0f)
                                            }
                                        ) {
                                            Text("Center", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                
                                Spacer(modifier = Modifier.height(16.dp))
                                val balanceLabel = when {
                                    channelBalance < -0.05f -> "Left: ${(channelBalance * -100).toInt()}%"
                                    channelBalance > 0.05f -> "Right: ${(channelBalance * 100).toInt()}%"
                                    else -> "Center"
                                }
                                Text(
                                    text = balanceLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Slider(
                                    value = channelBalance,
                                    onValueChange = { viewModel.updateChannelBalance(it) },
                                    valueRange = -1f..1f,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))

                        // PayPal Donation Button
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val intent = Intent(Intent.ACTION_VIEW, "https://www.paypal.com/donate?business=amassomago@gmail.com&item_name=Support+Eqking+Development".toUri())
                                    context.startActivity(intent)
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(48.dp))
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
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Text(
                        "Your Waves", 
                        style = MaterialTheme.typography.headlineMedium, 
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    if (savedProfiles.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                            Text("No presets saved yet.", style = MaterialTheme.typography.bodyLarge, color = Color.Gray)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(savedProfiles) { profile ->
                                val profileInteraction = remember { MutableInteractionSource() }
                                Card(
                                    shape = RoundedCornerShape(20.dp),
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
                                        modifier = Modifier.padding(20.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(profile.name, style = MaterialTheme.typography.titleLarge)
                                            if (profile.isSpatialAudioEnabled) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text("3D Spatial Audio", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteProfile(profile) },
                                            modifier = Modifier.background(MaterialTheme.colorScheme.errorContainer, CircleShape)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }
        }
    }
}

private data class PillNavTab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun IndustryPillBottomBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabs = remember {
        listOf(
            PillNavTab("Player", Icons.Rounded.PlayCircle),
            PillNavTab("EQ", Icons.Rounded.GraphicEq),
            PillNavTab("Radio", Icons.Rounded.Radio),
            PillNavTab("Settings", Icons.Rounded.Settings)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 12.dp,
            shadowElevation = 20.dp,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, item ->
                    val isSelected = selectedTab == index
                    val pillScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.0f else 0.94f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "pillTabScale"
                    )
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        label = "pillTabBg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        label = "pillTabFg"
                    )

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = containerColor,
                        modifier = Modifier
                            .weight(if (isSelected) 1.35f else 1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { onSelectTab(index) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            if (isSelected) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = contentColor,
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
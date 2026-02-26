package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: EqViewModel = viewModel()
) {
    val isSpatialAudioEnabled by viewModel.isSpatialAudioEnabled.collectAsState()
    val isSpatialAudioAvailable = viewModel.isSpatialAudioAvailable
    
    var showSaveDialog by remember { mutableStateOf(false) }
    var showLoadSheet by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    val savedProfiles by viewModel.savedProfiles.collectAsState()
    
    val haptic = LocalHapticFeedback.current
    
    // We maintain a state for whether the user is actively dragging the EQ.
    // When true, we disable the vertical scroll of the main container to prevent conflicting gestures.
    var isDraggingEq by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(top = 24.dp, start = 24.dp, end = 24.dp)
                .verticalScroll(state = scrollState, enabled = !isDraggingEq),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Eqking", 
                        style = MaterialTheme.typography.displayMedium,
                        letterSpacing = (-1.5).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        "Master your sound.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Logo",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            DeviceCard(viewModel)

            Spacer(modifier = Modifier.height(32.dp))
            
            FluidEqBox(
                viewModel = viewModel, 
                onDragStateChange = { dragging -> isDraggingEq = dragging }
            )

            Spacer(modifier = Modifier.height(24.dp))
            
            // Floating Presets
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(viewModel.factoryPresets) { preset ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { 
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.loadFactoryPreset(preset) 
                            }
                    ) {
                        Text(
                            text = preset.name,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Spatial Audio Playful Toggle
            val spatialBgColor by animateColorAsState(
                targetValue = if (isSpatialAudioEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                label = "spatialBg"
            )
            val spatialTextColor by animateColorAsState(
                targetValue = if (isSpatialAudioEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                label = "spatialTxt"
            )
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (isSpatialAudioEnabled) 16.dp else 2.dp, RoundedCornerShape(28.dp), spotColor = MaterialTheme.colorScheme.primary)
                    .background(spatialBgColor, RoundedCornerShape(28.dp))
                    .clickable { 
                        if(isSpatialAudioAvailable) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleSpatialAudio(!isSpatialAudioEnabled) 
                        }
                    }
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = spatialTextColor,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            "Spatial Audio", 
                            style = MaterialTheme.typography.titleLarge, 
                            color = spatialTextColor
                        )
                        Text(
                            "3D Surround Simulation", 
                            style = MaterialTheme.typography.bodyMedium, 
                            color = spatialTextColor.copy(alpha = 0.8f)
                        )
                    }
                }
                // Custom toggle indicator
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            if (isSpatialAudioEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surfaceVariant, 
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSpatialAudioEnabled) {
                        Box(modifier = Modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    }
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Custom Floating Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
                    .shadow(16.dp, RoundedCornerShape(100.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(100.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { 
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showLoadSheet = true 
                    },
                    modifier = Modifier.weight(1f).height(56.dp)
                ) {
                    Text("My Presets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                
                Button(
                    onClick = { 
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showSaveDialog = true 
                    },
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Text("Save Wave", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // Save Dialog
        if (showSaveDialog) {
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                title = { Text("Name Your Wave", style = MaterialTheme.typography.titleLarge) },
                text = {
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        label = { Text("Preset Name", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newProfileName.isNotBlank()) {
                                viewModel.saveCurrentProfile(newProfileName)
                                newProfileName = ""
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
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    modifier = Modifier.fillMaxWidth().clickable {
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

@Composable
fun DeviceCard(viewModel: EqViewModel) {
    val connectedDevice by viewModel.connectedDevice.collectAsState()

    val cardBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    )

    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().clickable { viewModel.scanBluetoothDevices() }
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (connectedDevice.name == "Phone Speaker") Icons.Rounded.Smartphone else Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.width(20.dp))
            Column {
                Text(
                    connectedDevice.name, 
                    style = MaterialTheme.typography.titleLarge, 
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (connectedDevice.isHiRes) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = connectedDevice.codec, 
                                color = MaterialTheme.colorScheme.onTertiary, 
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), 
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = connectedDevice.codec, 
                                color = MaterialTheme.colorScheme.onSecondaryContainer, 
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FluidEqBox(viewModel: EqViewModel, onDragStateChange: (Boolean) -> Unit) {
    val bands by viewModel.bands.collectAsState()
    val haptic = LocalHapticFeedback.current
    
    val animatedBands = bands.map { target ->
        val anim = animateFloatAsState(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = 0.6f, 
                stiffness = Spring.StiffnessLow
            ),
            label = "eqBand"
        )
        anim.value
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val lineBrush = Brush.horizontalGradient(
        colors = listOf(primaryColor, secondaryColor, primaryColor)
    )
    
    val fillBrush = Brush.verticalGradient(
        colors = listOf(primaryColor.copy(alpha = 0.4f), Color.Transparent)
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp, start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dynamic Waveform", 
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
                onClick = { 
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.resetToFlat() 
                }
            ) {
                Text("Reset", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .shadow(16.dp, RoundedCornerShape(48.dp), spotColor = primaryColor.copy(alpha = 0.2f))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(48.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { onDragStateChange(true) },
                        onDragEnd = { onDragStateChange(false) },
                        onDragCancel = { onDragStateChange(false) }
                    ) { change, dragAmount ->
                        change.consume()
                        val horizontalPadding = 32.dp.toPx()
                        val activeWidth = size.width - (horizontalPadding * 2)
                        val bandWidth = activeWidth / (bands.size - 1)
                        
                        val touchX = change.position.x - horizontalPadding
                        val index = (touchX / bandWidth).toInt().coerceIn(0, bands.size - 1)
                        
                        val verticalPadding = 32.dp.toPx()
                        val activeHeight = size.height - (verticalPadding * 2)
                        
                        val oldHeight = bands[index]
                        val newHeight = (oldHeight - (dragAmount.y / (activeHeight / 2f))).coerceIn(-1f, 1f)

                        // Using absolute difference to avoid double-triggering haptic feedback rapidly
                        if ((oldHeight < 0f && newHeight >= 0f) || (oldHeight > 0f && newHeight <= 0f)) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        viewModel.updateBand(index, newHeight)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(32.dp)) {
                val path = Path()
                val fillPath = Path()
                val stepX = size.width / (animatedBands.size - 1)
                val centerY = size.height / 2f

                animatedBands.forEachIndexed { index, value ->
                    val x = index * stepX
                    val y = centerY - (value * (size.height / 2f))

                    if (index == 0) {
                        path.moveTo(x, y)
                        fillPath.moveTo(x, y)
                    } else {
                        val prevX = (index - 1) * stepX
                        val prevY = centerY - (animatedBands[index - 1] * (size.height / 2f))
                        
                        val controlX1 = prevX + (x - prevX) / 2
                        val controlX2 = prevX + (x - prevX) / 2
                        path.cubicTo(controlX1, prevY, controlX2, y, x, y)
                        fillPath.cubicTo(controlX1, prevY, controlX2, y, x, y)
                    }
                }

                fillPath.lineTo(size.width, size.height)
                fillPath.lineTo(0f, size.height)
                fillPath.close()

                drawLine(
                    color = primaryColor.copy(alpha = 0.1f),
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 3.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(20f, 20f), 0f)
                )

                drawPath(
                    path = fillPath,
                    brush = fillBrush
                )

                drawPath(
                    path = path,
                    brush = lineBrush,
                    style = Stroke(
                        width = 10.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                animatedBands.forEachIndexed { index, value ->
                    val x = index * stepX
                    val y = centerY - (value * (size.height / 2f))
                    
                    drawCircle(
                        color = Color.White,
                        radius = 14.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        brush = lineBrush,
                        radius = 8.dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}
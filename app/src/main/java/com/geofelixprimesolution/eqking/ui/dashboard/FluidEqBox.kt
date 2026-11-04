package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

private val BAND_LABELS = listOf("62", "125", "250", "500", "1k", "2k", "4k", "8k")

/**
 * dB readout for a single band. Uses derivedStateOf so it only recomposes when the
 * *rounded integer* dB value changes — not on every sub-pixel drag sample.
 */
@Composable
private fun BandDbLabel(bandsState: State<List<Float>>, index: Int) {
    val dbInt by remember(bandsState, index) {
        derivedStateOf { kotlin.math.round(bandsState.value.getOrElse(index) { 0f } * 15f).toInt() }
    }
    Text(
        text = if (dbInt > 0) "+$dbInt" else "$dbInt",
        style = MaterialTheme.typography.labelSmall,
        color = if (dbInt != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
fun FluidEqBox(viewModel: EqViewModel, onDragStateChange: (Boolean) -> Unit) {
    // PERF: keep the bands State un-delegated. FluidEqBox itself never reads it during
    // composition, so dragging a band does NOT recompose this whole tree (header, slider,
    // 16 labels). Only the Canvas draw phase and the single changed dB label update.
    val bandsState = viewModel.bands.collectAsState()
    val masterGain by viewModel.masterGain.collectAsState()
    val activePresetName by viewModel.activePresetName.collectAsState()
    val haptic = LocalHapticFeedback.current
    val isDraggingCurve = remember { mutableStateOf(false) }

    // One Animatable per band, driven by a single collector:
    //  • while dragging  → snapTo (1:1 finger tracking, zero lag)
    //  • preset / reset  → spring animation
    val animatedBands = remember {
        Array(BAND_LABELS.size) { i -> Animatable(bandsState.value.getOrElse(i) { 0f }) }
    }
    LaunchedEffect(animatedBands) {
        snapshotFlow { bandsState.value }.collectLatest { target ->
            if (isDraggingCurve.value) {
                target.forEachIndexed { i, v -> if (i < animatedBands.size) animatedBands[i].snapTo(v) }
            } else {
                coroutineScope {
                    target.forEachIndexed { i, v ->
                        if (i < animatedBands.size) launch {
                            animatedBands[i].animateTo(v, spring(dampingRatio = 0.78f, stiffness = 650f))
                        }
                    }
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val lineBrush = remember(primaryColor, secondaryColor) {
        Brush.horizontalGradient(
            colors = listOf(primaryColor, secondaryColor, primaryColor)
        )
    }

    val fillBrush = remember(primaryColor) {
        Brush.verticalGradient(
            colors = listOf(primaryColor.copy(alpha = 0.4f), Color.Transparent)
        )
    }

    val wavePath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember {
        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(20f, 20f), 0f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp, start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dynamic Waveform", 
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = activePresetName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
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
                .height(190.dp)
                .shadow(16.dp, RoundedCornerShape(48.dp), spotColor = primaryColor.copy(alpha = 0.2f))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(48.dp))
                .semantics {
                    contentDescription = "Interactive Equalizer Canvas. Double tap and hold to drag frequencies."
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val downEvent = awaitFirstDown()
                        downEvent.consume()
                        isDraggingCurve.value = true
                        onDragStateChange(true)

                        do {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull()
                            
                            if (pointer != null && pointer.pressed) {
                                pointer.consume()
                                
                                val horizontalPadding = 32.dp.toPx()
                                val activeWidth = size.width - (horizontalPadding * 2)
                                val currentBands = viewModel.bands.value
                                val bandCount = currentBands.size
                                val bandWidth = activeWidth / (bandCount - 1)
                                
                                val touchX = pointer.position.x - horizontalPadding
                                val index = (touchX / bandWidth + 0.5f).toInt().coerceIn(0, bandCount - 1)
                                
                                val verticalPadding = 32.dp.toPx()
                                val activeHeight = size.height - (verticalPadding * 2)
                                
                                val normalizedY = 1f - ((pointer.position.y - verticalPadding) / (activeHeight / 2f))
                                val newHeight = normalizedY.coerceIn(-1f, 1f)

                                val oldHeight = currentBands[index]

                                if ((oldHeight < 0f && newHeight >= 0f) || (oldHeight > 0f && newHeight <= 0f)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                if (kotlin.math.abs(newHeight - oldHeight) >= 0.005f) {
                                    viewModel.updateBand(index, newHeight)
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        isDraggingCurve.value = false
                        onDragStateChange(false)
                    }
                }
        ) {
            val onSurfaceColor = MaterialTheme.colorScheme.onSurface
            val surfaceColor = MaterialTheme.colorScheme.surface
            // dB scale hints on the left edge
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 10.dp, top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("+15", style = MaterialTheme.typography.labelSmall, color = onSurfaceColor.copy(alpha = 0.35f))
                Text("0dB", style = MaterialTheme.typography.labelSmall, color = onSurfaceColor.copy(alpha = 0.35f))
                Text("-15", style = MaterialTheme.typography.labelSmall, color = onSurfaceColor.copy(alpha = 0.35f))
            }

            // Read animated band values strictly inside the DrawScope so dragging/animating
            // only invalidates the GPU Canvas draw phase, with zero parent recompositions!
            Canvas(modifier = Modifier.fillMaxSize().padding(32.dp)) {
                wavePath.rewind()
                fillPath.rewind()
                val count = animatedBands.size
                val stepX = size.width / (count - 1)
                val centerY = size.height / 2f

                for (index in 0 until count) {
                    val value = animatedBands[index].value
                    val x = index * stepX
                    val y = centerY - (value * (size.height / 2f))

                    if (index == 0) {
                        wavePath.moveTo(x, y)
                        fillPath.moveTo(x, y)
                    } else {
                        val prevValue = animatedBands[index - 1].value
                        val prevX = (index - 1) * stepX
                        val prevY = centerY - (prevValue * (size.height / 2f))
                        
                        val controlX1 = prevX + (x - prevX) / 2
                        val controlX2 = prevX + (x - prevX) / 2
                        wavePath.cubicTo(controlX1, prevY, controlX2, y, x, y)
                        fillPath.cubicTo(controlX1, prevY, controlX2, y, x, y)
                    }
                }

                fillPath.lineTo(size.width, size.height)
                fillPath.lineTo(0f, size.height)
                fillPath.close()

                drawLine(
                    color = onSurfaceColor.copy(alpha = 0.1f),
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 3.dp.toPx(),
                    pathEffect = dashEffect
                )

                drawPath(
                    path = fillPath,
                    brush = fillBrush
                )

                drawPath(
                    path = wavePath,
                    brush = lineBrush,
                    style = Stroke(
                        width = 10.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                for (index in 0 until count) {
                    val value = animatedBands[index].value
                    val x = index * stepX
                    val y = centerY - (value * (size.height / 2f))
                    
                    drawCircle(
                        color = surfaceColor,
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

        // 8-Band Frequency Labels + Current dB Values
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BAND_LABELS.forEachIndexed { index, freq ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${freq}Hz",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                    BandDbLabel(bandsState = bandsState, index = index)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // --- MASTER GAIN SLIDER ---
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Master Gain (Pre-Amp)", 
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val displayDb = String.format(Locale.getDefault(), "%.1f dB", masterGain * 15f)
                    Text(
                        text = if (masterGain > 0) "+$displayDb" else displayDb, 
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (masterGain == 0f) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.updateMasterGain(0f)
                        }
                    )
                }
                
                Slider(
                    value = masterGain,
                    onValueChange = { 
                        viewModel.updateMasterGain(it) 
                        if (it == 0f) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    valueRange = -1f..1f,
                    steps = 29, // Snap to 1dB increments across -15dB..+15dB
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
            }
        }
    }
}

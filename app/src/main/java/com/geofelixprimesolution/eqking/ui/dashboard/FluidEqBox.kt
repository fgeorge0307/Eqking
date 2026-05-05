package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun FluidEqBox(viewModel: EqViewModel, onDragStateChange: (Boolean) -> Unit) {
    val bands by viewModel.bands.collectAsState()
    val masterGain by viewModel.masterGain.collectAsState()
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
                .height(180.dp)
                .shadow(16.dp, RoundedCornerShape(48.dp), spotColor = primaryColor.copy(alpha = 0.2f))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(48.dp))
                .semantics {
                    contentDescription = "Interactive Equalizer Canvas. Double tap and hold to drag frequencies."
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val downEvent = awaitFirstDown()
                        downEvent.consume() 
                        onDragStateChange(true) 

                        do {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull()
                            
                            if (pointer != null && pointer.pressed) {
                                pointer.consume()
                                
                                val horizontalPadding = 32.dp.toPx()
                                val activeWidth = size.width - (horizontalPadding * 2)
                                val bandWidth = activeWidth / (bands.size - 1)
                                
                                val touchX = pointer.position.x - horizontalPadding
                                val index = (touchX / bandWidth).toInt().coerceIn(0, bands.size - 1)
                                
                                val verticalPadding = 32.dp.toPx()
                                val activeHeight = size.height - (verticalPadding * 2)
                                
                                val normalizedY = 1f - ((pointer.position.y - verticalPadding) / (activeHeight / 2f))
                                val newHeight = normalizedY.coerceIn(-1f, 1f)

                                val oldHeight = bands[index]

                                if ((oldHeight < 0f && newHeight >= 0f) || (oldHeight > 0f && newHeight <= 0f)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                viewModel.updateBand(index, newHeight)
                            }
                        } while (event.changes.any { it.pressed })
                        
                        onDragStateChange(false) 
                    }
                }
        ) {
            val onSurfaceColor = MaterialTheme.colorScheme.onSurface
            val surfaceColor = MaterialTheme.colorScheme.surface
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
                    color = onSurfaceColor.copy(alpha = 0.1f),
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
        
        Spacer(modifier = Modifier.height(24.dp))
        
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
                        "Master Gain", 
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val displayDb = String.format(Locale.getDefault(), "%.1f dB", masterGain * 15f)
                    Text(
                        text = if (masterGain > 0) "+$displayDb" else displayDb, 
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (masterGain == 0f) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                }
                
                Slider(
                    value = masterGain,
                    onValueChange = { 
                        viewModel.updateMasterGain(it) 
                        if (it == 0f) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    valueRange = -1f..1f,
                    steps = 30, // Snap to 1dB increments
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

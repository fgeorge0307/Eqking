package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.geofelixprimesolution.eqking.ui.theme.EqMotion
import com.geofelixprimesolution.eqking.ui.theme.pressScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val BAND_LABELS = listOf("62", "125", "250", "500", "1k", "2k", "4k", "8k")
private val GRID_FRACTIONS = floatArrayOf(0f, 0.25f, 0.75f, 1f)

/**
 * dB readout for a single band. Uses derivedStateOf so it only recomposes when the
 * *rounded integer* dB value or active-band status changes — not on every sub-pixel drag sample.
 */
@Composable
private fun RowScope.BandDbLabel(
    bandsState: State<List<Float>>,
    activeBandState: State<Int>,
    index: Int,
    freqLabel: String
) {
    val dbInt by remember(bandsState, index) {
        derivedStateOf { kotlin.math.round(bandsState.value.getOrElse(index) { 0f } * 15f).toInt() }
    }
    val isActive by remember(activeBandState, index) {
        derivedStateOf { activeBandState.value == index }
    }
    val scaleState = animateFloatAsState(
        targetValue = if (isActive) 1.16f else 1f,
        animationSpec = EqMotion.SpatialFast,
        label = "bandLabelScale"
    )
    val freqColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(150),
        label = "freqColor"
    )
    val dbColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.primary
            dbInt != 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        },
        animationSpec = tween(150),
        label = "dbColor"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .semantics(mergeDescendants = true) {
                contentDescription = "${freqLabel}Hz ${if (dbInt > 0) "+$dbInt" else dbInt} dB"
            }
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
    ) {
        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = freqColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = if (dbInt > 0) "+$dbInt" else dbInt.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (isActive || (dbInt != 0)) FontWeight.Bold else FontWeight.Normal,
            color = dbColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun FluidEqBox(viewModel: EqViewModel, onDragStateChange: (Boolean) -> Unit) {
    // PERF: keep the bands State un-delegated. FluidEqBox itself never reads it during
    // composition, so dragging a band does NOT recompose this whole tree (header, slider,
    // 16 labels). Only the Canvas draw phase and the single changed dB label update.
    val bandsState = viewModel.bands.collectAsState()
    val masterGain by viewModel.masterGain.collectAsState()
    val activePresetName by viewModel.activePresetName.collectAsState()
    val isBypassComparing by viewModel.isBypassComparing.collectAsState()
    val haptic = LocalHapticFeedback.current
    val isDraggingCurve = remember { mutableStateOf(false) }
    val activeBandIndex = remember { mutableIntStateOf(-1) }

    // Guarantee bypass compare disengages if the Graphic EQ composable leaves composition
    DisposableEffect(Unit) {
        onDispose { viewModel.setBypassComparing(false) }
    }

    val canvasAlphaState = animateFloatAsState(
        targetValue = if (isBypassComparing) 0.34f else 1f,
        animationSpec = tween(180),
        label = "bypassCanvasAlpha"
    )

    // One Animatable per band, driven by a single collector:
    //  • while dragging  → snapTo (1:1 finger tracking, zero lag)
    //  • preset / reset  → spring animation
    val animatedBands = remember {
        Array(BAND_LABELS.size) { i -> Animatable(bandsState.value.getOrElse(i) { 0f }) }
    }
    // Per-band thumb engagement bloom (0f = idle, 1f = actively dragged), read strictly in DrawScope
    val animatedBandBloom = remember {
        Array(BAND_LABELS.size) { Animatable(0f) }
    }

    LaunchedEffect(animatedBands) {
        snapshotFlow { bandsState.value }.collectLatest { target ->
            if (isDraggingCurve.value) {
                target.forEachIndexed { i, v -> if (i < animatedBands.size) animatedBands[i].snapTo(v) }
            } else {
                coroutineScope {
                    target.forEachIndexed { i, v ->
                        if (i < animatedBands.size) launch {
                            animatedBands[i].animateTo(v, spring(dampingRatio = 0.74f, stiffness = 620f))
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(animatedBandBloom) {
        snapshotFlow { activeBandIndex.intValue }.collectLatest { activeIdx ->
            coroutineScope {
                animatedBandBloom.forEachIndexed { i, anim ->
                    val target = if (i == activeIdx) 1f else 0f
                    if (anim.targetValue != target) {
                        launch {
                            anim.animateTo(
                                targetValue = target,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessHigh
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val waveAccentEnd = com.geofelixprimesolution.eqking.ui.theme.EqWaveEnd

    val lineBrush = remember(primaryColor, waveAccentEnd) {
        Brush.horizontalGradient(
            colors = listOf(primaryColor, waveAccentEnd, primaryColor)
        )
    }

    val fillBrush = remember(primaryColor) {
        Brush.verticalGradient(
            colors = listOf(primaryColor.copy(alpha = 0.28f), primaryColor.copy(alpha = 0.04f), Color.Transparent)
        )
    }

    val wavePath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember {
        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(20f, 20f), 0f)
    }
    val density = LocalDensity.current
    val glowStroke = remember(density) {
        with(density) {
            Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
    }
    val curveStroke = remember(density) {
        with(density) {
            Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp, start = 4.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Dynamic Waveform",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedContent(
                    targetState = activePresetName,
                    transitionSpec = { EqMotion.metadataSlideTransition() },
                    label = "presetBadgeMorph"
                ) { presetName ->
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                    ) {
                        Text(
                            text = presetName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val bypassInteraction = remember { MutableInteractionSource() }
                val bypassBg by animateColorAsState(
                    targetValue = if (isBypassComparing) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    animationSpec = tween(180),
                    label = "abBypassBg"
                )
                val bypassFg by animateColorAsState(
                    targetValue = if (isBypassComparing) {
                        MaterialTheme.colorScheme.onTertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "abBypassFg"
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = bypassBg,
                    border = if (isBypassComparing) null else BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .pressScale(bypassInteraction)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics {
                            role = Role.Switch
                            selected = isBypassComparing
                            contentDescription = if (isBypassComparing) {
                                "A/B Bypass active. Tap to restore Equalizer."
                            } else {
                                "A/B Compare. Tap to bypass Equalizer and audition raw audio."
                            }
                        }
                        .clickable(
                            interactionSource = bypassInteraction,
                            indication = LocalIndication.current
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleBypassComparing()
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isBypassComparing) "Bypass" else "A/B",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = bypassFg,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                val resetInteraction = remember { MutableInteractionSource() }
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.resetToFlat()
                    },
                    interactionSource = resetInteraction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .pressScale(resetInteraction)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(198.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                .border(
                    width = 1.dp,
                    color = if (isBypassComparing) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
                    },
                    shape = RoundedCornerShape(20.dp)
                )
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
                                if (activeBandIndex.intValue != index) {
                                    if (activeBandIndex.intValue != -1) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    activeBandIndex.intValue = index
                                }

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

                        activeBandIndex.intValue = -1
                        isDraggingCurve.value = false
                        onDragStateChange(false)
                    }
                }
        ) {
            val onSurfaceColor = MaterialTheme.colorScheme.onSurface
            val surfaceColor = MaterialTheme.colorScheme.surface
            // Precision dB scale markers on the left edge
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 10.dp, top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("+15", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = onSurfaceColor.copy(alpha = 0.62f))
                Text("0dB", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = onSurfaceColor.copy(alpha = 0.62f))
                Text("-15", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = onSurfaceColor.copy(alpha = 0.62f))
            }

            // Read animated band values strictly inside the DrawScope so dragging/animating
            // only invalidates the GPU Canvas draw phase, with zero parent recompositions!
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = canvasAlphaState.value }
                    .padding(32.dp)
            ) {
                wavePath.rewind()
                fillPath.rewind()
                val count = animatedBands.size
                val stepX = size.width / (count - 1)
                val centerY = size.height / 2f

                // Precision studio reference gridlines (+15, +7.5, -7.5, -15) & band rails
                val minorGridColor = onSurfaceColor.copy(alpha = 0.055f)
                val gridStrokePx = 1.dp.toPx()
                for (i in GRID_FRACTIONS.indices) {
                    val gy = size.height * GRID_FRACTIONS[i]
                    drawLine(
                        color = minorGridColor,
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = gridStrokePx
                    )
                }
                for (index in 0 until count) {
                    val rx = index * stepX
                    drawLine(
                        color = minorGridColor,
                        start = Offset(rx, 0f),
                        end = Offset(rx, size.height),
                        strokeWidth = gridStrokePx
                    )
                }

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

                // Crisp 0dB centerline
                drawLine(
                    color = onSurfaceColor.copy(alpha = 0.16f),
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )

                drawPath(
                    path = fillPath,
                    brush = fillBrush
                )

                // Soft acoustic glow under-stroke
                drawPath(
                    path = wavePath,
                    color = primaryColor.copy(alpha = 0.18f),
                    style = glowStroke
                )

                // Precision EQ curve stroke
                drawPath(
                    path = wavePath,
                    brush = lineBrush,
                    style = curveStroke
                )

                for (index in 0 until count) {
                    val value = animatedBands[index].value
                    val bloom = animatedBandBloom[index].value
                    val x = index * stepX
                    val y = centerY - (value * (size.height / 2f))

                    if (bloom > 0.01f) {
                        // Active frequency vertical indicator rail
                        drawLine(
                            color = primaryColor.copy(alpha = 0.30f * bloom),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        // Tactile outer halo ring blooming around the dragged band node
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.24f * bloom),
                            radius = (14.dp.toPx() + 8.dp.toPx() * bloom),
                            center = Offset(x, y)
                        )
                    }

                    drawCircle(
                        color = surfaceColor,
                        radius = 10.5.dp.toPx() + (2.5.dp.toPx() * bloom),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        brush = lineBrush,
                        radius = 6.dp.toPx() + (2.5.dp.toPx() * bloom),
                        center = Offset(x, y)
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isBypassComparing,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = "BYPASSED · RAW AUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 8-Band Frequency Labels (Hz) + Current dB Values
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BAND_LABELS.forEachIndexed { index, freq ->
                BandDbLabel(
                    bandsState = bandsState,
                    activeBandState = activeBandIndex,
                    index = index,
                    freqLabel = freq
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- MASTER GAIN SLIDER ---
        val gainColor by animateColorAsState(
            targetValue = if (masterGain == 0f) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            animationSpec = tween(180),
            label = "masterGainColor"
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
            ),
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
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.get(0) ?: java.util.Locale.US
                    val displayDb = String.format(locale, "%.1f dB", masterGain * 15f)
                    val formattedDb = if (masterGain > 0) "+$displayDb" else displayDb
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                contentDescription = "Master gain $formattedDb. Tap to reset to 0 dB."
                            }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.updateMasterGain(0f)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formattedDb,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = gainColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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

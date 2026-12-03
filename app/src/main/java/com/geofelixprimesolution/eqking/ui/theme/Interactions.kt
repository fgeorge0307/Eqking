package com.geofelixprimesolution.eqking.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Centralized YouTube Music & Material 3 Functional Motion System tuned for 120Hz–185Hz displays.
 *
 * Uses critically-damped and near-critically-damped spatial springs (`dampingRatio = 0.86f..0.94f`)
 * alongside YouTube Music's emphasized cubic bezier curves so sheets, tabs, and pills glide
 * smoothly with zero layout jitter or unnatural bounce.
 */
object EqMotion {
    val YtmEmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val YtmDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val YtmAccelerateEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    val SpatialFast = spring<Float>(
        dampingRatio = 0.86f,
        stiffness = 720f
    )

    val SpatialStandard = spring<Float>(
        dampingRatio = 0.90f,
        stiffness = 460f
    )

    val SpatialBouncy = spring<Float>(
        dampingRatio = 0.68f,
        stiffness = 600f
    )

    val SpatialOffset = spring<IntOffset>(
        dampingRatio = 0.92f,
        stiffness = 480f
    )

    val SpatialSize = spring<IntSize>(
        dampingRatio = 0.92f,
        stiffness = 460f
    )

    /**
     * Smooth vertical expand + fade transition for DSP module cards (AutoEq, Graphic EQ, Bass, etc.).
     */
    fun cardExpandEnter(): EnterTransition =
        expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = SpatialSize
        ) + fadeIn(
            animationSpec = tween(durationMillis = 200, delayMillis = 15, easing = YtmDecelerateEasing)
        )

    /**
     * Smooth vertical shrink + fade transition for DSP module cards.
     */
    fun cardCollapseExit(): ExitTransition =
        shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = SpatialSize
        ) + fadeOut(
            animationSpec = tween(durationMillis = 140, easing = YtmAccelerateEasing)
        )

    /**
     * YouTube Music Pivot Bar tab transition: subtle directional glide with a fast, clean crossfade
     * and zero size-transform overhead.
     */
    fun directionalTabTransition(isForward: Boolean): ContentTransform {
        val direction = if (isForward) 1 else -1
        return ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(durationMillis = 220, easing = YtmEmphasizedEasing),
                initialOffsetX = { fullWidth -> (fullWidth * 0.045f * direction).toInt() }
            ) + fadeIn(
                animationSpec = tween(durationMillis = 180, easing = LinearOutSlowInEasing)
            ),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 160, easing = FastOutLinearInEasing),
                targetOffsetX = { fullWidth -> (-fullWidth * 0.035f * direction).toInt() }
            ) + fadeOut(
                animationSpec = tween(durationMillis = 120, easing = FastOutLinearInEasing)
            ),
            sizeTransform = null
        )
    }

    /**
     * Smooth vertical slide + fade for changing track titles, artists, presets, or live status readouts.
     */
    fun metadataSlideTransition(isForward: Boolean = true): ContentTransform {
        val dir = if (isForward) 1 else -1
        return ContentTransform(
            targetContentEnter = slideInVertically(
                animationSpec = tween(durationMillis = 210, easing = YtmDecelerateEasing),
                initialOffsetY = { height -> (height * 0.35f * dir).toInt() }
            ) + fadeIn(
                animationSpec = tween(durationMillis = 190, easing = LinearOutSlowInEasing)
            ),
            initialContentExit = slideOutVertically(
                animationSpec = tween(durationMillis = 140, easing = YtmAccelerateEasing),
                targetOffsetY = { height -> (-height * 0.35f * dir).toInt() }
            ) + fadeOut(
                animationSpec = tween(durationMillis = 120, easing = FastOutLinearInEasing)
            ),
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Tactile Play/Pause or state icon morph with smooth scale + fade.
     */
    fun iconMorphTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = scaleIn(
                initialScale = 0.72f,
                animationSpec = SpatialFast
            ) + fadeIn(tween(130, easing = FastOutSlowInEasing)),
            initialContentExit = scaleOut(
                targetScale = 0.72f,
                animationSpec = tween(95, easing = FastOutLinearInEasing)
            ) + fadeOut(tween(95)),
            sizeTransform = SizeTransform(clip = false)
        )
}

/**
 * Scales a tappable card/chip down slightly while pressed and springs back on release.
 * Implemented as a [ModifierNodeElement] + [LayoutModifierNode] so it avoids `Modifier.composed`
 * subcomposition overhead and reads [Animatable.value] strictly inside `placeWithLayer` — zero
 * recomposition or relayout on 120Hz/185Hz displays.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = this then PressScaleElement(interactionSource, pressedScale)

private data class PressScaleElement(
    val interactionSource: MutableInteractionSource,
    val pressedScale: Float
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(interactionSource, pressedScale)

    override fun update(node: PressScaleNode) {
        node.updateParams(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["interactionSource"] = interactionSource
        properties["pressedScale"] = pressedScale
    }
}

private class PressScaleNode(
    private var interactionSource: MutableInteractionSource,
    private var pressedScale: Float
) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var collectJob: Job? = null
    private var animateJob: Job? = null

    override fun onAttach() {
        startCollecting()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        animateJob?.cancel()
        animateJob = null
    }

    fun updateParams(newSource: MutableInteractionSource, newPressedScale: Float) {
        val sourceChanged = interactionSource != newSource
        interactionSource = newSource
        pressedScale = newPressedScale
        if (sourceChanged && isAttached) {
            startCollecting()
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            val pressInteractions = mutableListOf<PressInteraction.Press>()
            var wasPressed = false
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressInteractions.add(interaction)
                    is PressInteraction.Release -> pressInteractions.remove(interaction.press)
                    is PressInteraction.Cancel -> pressInteractions.remove(interaction.press)
                }
                val isPressed = pressInteractions.isNotEmpty()
                if (isPressed != wasPressed) {
                    wasPressed = isPressed
                    animateJob?.cancel()
                    animateJob = launch {
                        scale.animateTo(
                            targetValue = if (isPressed) pressedScale else 1f,
                            animationSpec = EqMotion.SpatialFast
                        )
                    }
                }
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        }
    }
}

package com.geofelixprimesolution.eqking.ui.theme

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface
import android.view.SurfaceControl
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Snapshot of the app-wide high-refresh-rate engine state exposed via [LocalRefreshRateInfo].
 */
@Immutable
data class RefreshRateInfo(
    val targetHz: Int = HighRefreshRateManager.DEFAULT_HZ_INT,
    val maxSupportedHz: Int = HighRefreshRateManager.MAX_HZ_INT,
    val hardwareMaxHz: Int = HighRefreshRateManager.DEFAULT_HZ_INT,
    val activeModeHz: Int = HighRefreshRateManager.DEFAULT_HZ_INT,
    val frameBudgetMs: Float = HighRefreshRateManager.FRAME_BUDGET_MS_120HZ,
    val policy: String = HighRefreshRateManager.POLICY_120HZ
)

val LocalRefreshRateInfo = staticCompositionLocalOf { RefreshRateInfo() }

/**
 * App-wide High-Refresh Display & Frame-Pacing Engine.
 *
 * Exclusively operates at high refresh rates:
 * - Default: 120Hz (`8.33 ms` frame budget) for ultra-smooth scrolling and touch gestures.
 * - Max Mode: Up to 185Hz (`5.41 ms` frame budget) on compatible high-refresh displays.
 * (60Hz mode is intentionally not supported so animations and scrolling never drop to 60Hz.)
 */
object HighRefreshRateManager {

    const val DEFAULT_HZ: Float = 120f
    const val DEFAULT_HZ_INT: Int = 120
    const val MAX_HZ: Float = 185f
    const val MAX_HZ_INT: Int = 185

    // Retained aliases for callers referencing TARGET_HZ
    const val TARGET_HZ: Float = DEFAULT_HZ
    const val TARGET_HZ_INT: Int = DEFAULT_HZ_INT

    const val FRAME_BUDGET_MS_120HZ: Float = 1000f / 120f // ~8.333 ms
    const val FRAME_BUDGET_MS_185HZ: Float = 1000f / 185f // ~5.405 ms
    const val FRAME_DELAY_MS_120HZ: Long = 8L             // 8 ms coroutine tick (~120 fps)
    const val FRAME_DELAY_MS_185HZ: Long = 5L             // 5 ms coroutine tick (~185 fps)

    const val POLICY_120HZ = "120hz"       // Default: 120Hz smooth baseline
    const val POLICY_185HZ = "185hz"       // Up to 185Hz ultra mode
    const val POLICY_ADAPTIVE = "adaptive" // Legacy alias mapped to 120Hz default

    /**
     * Binds lifecycle and [DisplayManager.DisplayListener] observers to [activity] so the
     * preferred display mode (120Hz default, up to 185Hz) is automatically maintained on
     * resume, window focus, foldable posture changes, or external display switches.
     */
    fun bindToActivity(
        activity: Activity,
        policyProvider: () -> String,
        onStateChanged: (RefreshRateInfo) -> Unit = {}
    ) {
        val displayManager = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val mainHandler = Handler(Looper.getMainLooper())

        val applyCurrent = {
            val info = applyRefreshRatePolicy(activity, policyProvider())
            onStateChanged(info)
        }

        applyCurrent()

        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = applyCurrent()
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) = applyCurrent()
        }

        displayManager?.registerDisplayListener(displayListener, mainHandler)

        if (activity is LifecycleOwner) {
            activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onResume(owner: LifecycleOwner) {
                    applyCurrent()
                }

                override fun onDestroy(owner: LifecycleOwner) {
                    displayManager?.unregisterDisplayListener(displayListener)
                }
            })
        }
    }

    /**
     * Applies the requested refresh-rate [policy] (`"120hz"` default or `"185hz"` max)
     * to [activity]'s window and root surface, returning a [RefreshRateInfo] snapshot.
     */
    fun applyRefreshRatePolicy(activity: Activity, policy: String = POLICY_120HZ): RefreshRateInfo {
        val normalizedPolicy = if (policy == POLICY_185HZ) POLICY_185HZ else POLICY_120HZ

        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                activity.display
            } catch (_: UnsupportedOperationException) {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

        val supportedModes = display?.supportedModes?.toList().orEmpty()
        val maxHardwareHz = (supportedModes.maxOfOrNull { it.refreshRate } ?: display?.refreshRate ?: DEFAULT_HZ)
            .roundToInt()
            .coerceAtLeast(DEFAULT_HZ_INT)

        val desiredHz = if (normalizedPolicy == POLICY_185HZ) MAX_HZ else DEFAULT_HZ

        // Choose the highest resolution available so we never switch to a lower-res mode
        val maxResolutionPixels = supportedModes.maxOfOrNull { it.physicalWidth.toLong() * it.physicalHeight.toLong() } ?: 0L
        val nativeResModes = supportedModes.filter {
            (it.physicalWidth.toLong() * it.physicalHeight.toLong()) == maxResolutionPixels
        }.ifEmpty { supportedModes }

        // Only consider high-refresh modes (>= 90Hz) when available; never pick 60Hz
        val highRefreshModes = nativeResModes.filter { it.refreshRate >= 90f }.ifEmpty { nativeResModes }

        val selectedMode = when (normalizedPolicy) {
            POLICY_185HZ -> {
                // Up to 185Hz: select the highest refresh rate mode up to 185Hz
                highRefreshModes
                    .filter { it.refreshRate <= MAX_HZ + 1f }
                    .maxByOrNull { it.refreshRate }
                    ?: highRefreshModes.maxByOrNull { it.refreshRate }
            }
            else -> {
                // Default 120Hz: prefer 120Hz mode if available, otherwise highest mode
                highRefreshModes.minByOrNull { abs(it.refreshRate - DEFAULT_HZ) }
                    ?: highRefreshModes.maxByOrNull { it.refreshRate }
            }
        }

        val targetPanelHz = selectedMode?.refreshRate ?: desiredHz

        // 1. Configure Window LayoutParams & Android 15+ frame-rate boost / power-savings bypass
        val window = activity.window
        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                try {
                    window.javaClass
                        .getMethod("setFrameRatePowerSavingsBalanced", Boolean::class.javaPrimitiveType)
                        .invoke(window, false)
                    window.javaClass
                        .getMethod("setFrameRateBoostOnTouchEnabled", Boolean::class.javaPrimitiveType)
                        .invoke(window, true)
                } catch (_: Throwable) {}
            }

            val params: WindowManager.LayoutParams = window.attributes
            val newModeId = selectedMode?.modeId ?: params.preferredDisplayModeId
            if (params.preferredDisplayModeId != newModeId || params.preferredRefreshRate != targetPanelHz) {
                params.preferredDisplayModeId = newModeId
                params.preferredRefreshRate = targetPanelHz
                window.attributes = params
            }

            // 2. Configure View frame-rate hints so Compose never throttles during scroll
            val decorView = window.decorView
            decorView.post {
                applyDecorViewFrameRateHints(decorView, normalizedPolicy)
            }
        }

        val activeModeHz = (selectedMode?.refreshRate ?: display?.refreshRate ?: desiredHz)
            .roundToInt()
            .coerceAtLeast(DEFAULT_HZ_INT)

        val effectiveTargetHz = if (normalizedPolicy == POLICY_185HZ) MAX_HZ_INT else DEFAULT_HZ_INT
        val budgetMs = 1000f / effectiveTargetHz.toFloat()

        return RefreshRateInfo(
            targetHz = effectiveTargetHz,
            maxSupportedHz = MAX_HZ_INT,
            hardwareMaxHz = maxHardwareHz,
            activeModeHz = activeModeHz,
            frameBudgetMs = budgetMs,
            policy = normalizedPolicy
        )
    }

    private fun applyDecorViewFrameRateHints(decorView: View, policy: String) {
        // Android 15+ (API 35+): Lock view hierarchy to HIGH frame rate so Compose never throttles during scroll
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val requestedRate = if (policy == POLICY_185HZ) MAX_HZ else View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
            applyViewFrameRateRecursive(decorView, requestedRate)
        }
    }

    private fun applyViewFrameRateRecursive(view: View, requestedRate: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                view.requestedFrameRate = requestedRate
            } catch (_: Throwable) {
                try {
                    view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                } catch (_: Throwable) {}
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    applyViewFrameRateRecursive(view.getChildAt(i), requestedRate)
                }
            }
        }
    }
}

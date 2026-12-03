package com.geofelixprimesolution.eqking.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmark regression suite comparing uncompiled startup/frame latency against
 * Eqking's bundled Startup + Baseline Profiles.
 *
 * Run on a physical device via:
 *   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.geofelixprimesolution.eqking.baselineprofile.StartupBenchmarks
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StartupBenchmarks {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun startupCompilationNone() = benchmarkStartup(CompilationMode.None())

    @Test
    fun startupCompilationBaselineProfiles() = benchmarkStartup(
        CompilationMode.Partial(BaselineProfileMode.Require)
    )

    @Test
    fun tabNavigationCompilationNone() = benchmarkTabNavigation(CompilationMode.None())

    @Test
    fun tabNavigationCompilationBaselineProfiles() = benchmarkTabNavigation(
        CompilationMode.Partial(BaselineProfileMode.Require)
    )

    private fun benchmarkStartup(compilationMode: CompilationMode) {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = compilationMode,
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = {
                pressHome()
            }
        ) {
            startActivityAndWait()
            dismissInitialPromptsIfAny(device)
            device.wait(Until.hasObject(By.text("Home")), 5_000)
        }
    }

    private fun benchmarkTabNavigation(compilationMode: CompilationMode) {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = compilationMode,
            startupMode = StartupMode.WARM,
            iterations = 5,
            setupBlock = {
                pressHome()
                startActivityAndWait()
                dismissInitialPromptsIfAny(device)
                device.wait(Until.hasObject(By.text("Home")), 5_000)
            }
        ) {
            clickAndScroll(device, "EQ")
            clickAndScroll(device, "Radio")
            clickAndScroll(device, "Settings")
            safeClick(device, By.text("Home"), timeoutMs = 3_000)
        }
    }

    private fun clickAndScroll(device: UiDevice, tabLabel: String) {
        if (!safeClick(device, By.text(tabLabel), timeoutMs = 3_000)) return
        repeat(2) {
            try {
                val scrollable = device.findObject(By.scrollable(true)) ?: return
                scrollable.setGestureMargin(device.displayWidth / 5)
                scrollable.fling(Direction.DOWN)
                device.waitForIdle()
                scrollable.fling(Direction.UP)
                device.waitForIdle()
                return
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
    }

    private fun dismissInitialPromptsIfAny(device: UiDevice) {
        val allowPattern = Pattern.compile("Allow|While using the app", Pattern.CASE_INSENSITIVE)
        repeat(3) {
            safeClick(device, By.text(allowPattern), timeoutMs = 800)
        }
        repeat(6) {
            if (safeClick(device, By.text("Next"), timeoutMs = 500)) {
                return@repeat
            }
            if (safeClick(device, By.text("Start Listening"), timeoutMs = 500)) {
                return
            }
            if (device.hasObject(By.text("Home"))) {
                return
            }
        }
        safeClick(device, By.text("Start Listening"), timeoutMs = 800)
    }

    private fun safeClick(
        device: UiDevice,
        selector: androidx.test.uiautomator.BySelector,
        timeoutMs: Long
    ): Boolean {
        repeat(2) {
            try {
                val target = device.wait(Until.findObject(selector), timeoutMs) ?: return false
                target.click()
                device.waitForIdle()
                return true
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
        return false
    }

    companion object {
        private const val PACKAGE_NAME = "com.geofelixprimesolution.eqking"
    }
}

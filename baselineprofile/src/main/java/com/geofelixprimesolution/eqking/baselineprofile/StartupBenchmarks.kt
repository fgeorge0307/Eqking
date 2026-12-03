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
            device.wait(Until.findObject(By.text("Home")), 3_000)?.click()
            device.waitForIdle()
        }
    }

    private fun clickAndScroll(device: UiDevice, tabLabel: String) {
        val tab = device.wait(Until.findObject(By.text(tabLabel)), 3_000) ?: return
        tab.click()
        device.waitForIdle()
        val scrollable = device.findObject(By.scrollable(true))
        if (scrollable != null) {
            scrollable.setGestureMargin(device.displayWidth / 5)
            scrollable.fling(Direction.DOWN)
            device.waitForIdle()
            scrollable.fling(Direction.UP)
            device.waitForIdle()
        }
    }

    private fun dismissInitialPromptsIfAny(device: UiDevice) {
        val allowPattern = Pattern.compile("Allow|While using the app", Pattern.CASE_INSENSITIVE)
        repeat(2) {
            device.wait(Until.findObject(By.text(allowPattern)), 800)?.let {
                it.click()
                device.waitForIdle()
            }
        }
        if (device.hasObject(By.text("Next")) || device.hasObject(By.text("Start Listening"))) {
            repeat(5) {
                device.findObject(By.text("Next"))?.let {
                    it.click()
                    device.waitForIdle()
                }
            }
            device.findObject(By.text("Start Listening"))?.let {
                it.click()
                device.waitForIdle()
            }
        }
    }

    companion object {
        private const val PACKAGE_NAME = "com.geofelixprimesolution.eqking"
    }
}

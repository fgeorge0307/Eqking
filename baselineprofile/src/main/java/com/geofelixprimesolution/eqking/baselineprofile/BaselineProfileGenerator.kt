package com.geofelixprimesolution.eqking.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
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
 * Generates Eqking's Startup Profile and Baseline Profile for ART AOT compilation.
 *
 * Run via:
 *   ./gradlew :app:generateReleaseBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateStartupProfile() {
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = true,
            maxIterations = 3
        ) {
            pressHome()
            startActivityAndWait()
            dismissSystemDialogsAndOnboarding(device)
            device.wait(Until.hasObject(By.text("Home")), 5_000)
            device.waitForIdle()
        }
    }

    @Test
    fun generateCriticalUserJourneysProfile() {
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = false,
            maxIterations = 3
        ) {
            pressHome()
            startActivityAndWait()
            dismissSystemDialogsAndOnboarding(device)

            // 1. Home -> Streaming / Library / Up Next bottom sheet tabs
            device.wait(Until.hasObject(By.text("STREAMING")), 5_000)
            clickTextIfPresent(device, "STREAMING")
            clickTextIfPresent(device, "LIBRARY")
            clickTextIfPresent(device, "UP NEXT")

            // 2. EQ tab: exercises FluidEqBox, DeviceCard, preset chips, and vertical scroll
            clickTextIfPresent(device, "EQ")
            scrollVertically(device)

            // 3. Radio tab: exercises genre chips and station list composition
            clickTextIfPresent(device, "Radio")
            scrollVertically(device)

            // 4. Settings tab: exercises toggles, streaming cards, and diagnostics section
            clickTextIfPresent(device, "Settings")
            scrollVertically(device)

            // 5. Return to Home player
            clickTextIfPresent(device, "Home")
        }
    }

    private fun dismissSystemDialogsAndOnboarding(device: UiDevice) {
        val allowPattern = Pattern.compile("Allow|While using the app", Pattern.CASE_INSENSITIVE)
        // Dismiss up to 3 runtime permission dialogs (Bluetooth, Notifications, etc.)
        repeat(3) {
            val allowButton = device.wait(
                Until.findObject(By.text(allowPattern)),
                1_200
            )
            if (allowButton != null) {
                allowButton.click()
                device.waitForIdle()
            }
        }

        // Complete onboarding if this is a fresh app data state
        if (device.wait(Until.hasObject(By.text("Next")), 1_200) ||
            device.hasObject(By.text("Start Listening"))
        ) {
            repeat(5) {
                val next = device.findObject(By.text("Next"))
                if (next != null) {
                    next.click()
                    device.waitForIdle()
                }
            }
            device.findObject(By.text("Start Listening"))?.let {
                it.click()
                device.waitForIdle()
            }
        }
    }

    private fun clickTextIfPresent(device: UiDevice, text: String) {
        val target = device.wait(Until.findObject(By.text(text)), 3_000)
        if (target != null) {
            target.click()
            device.waitForIdle()
            Thread.sleep(350)
        }
    }

    private fun scrollVertically(device: UiDevice) {
        val scrollable = device.findObject(By.scrollable(true)) ?: return
        scrollable.setGestureMargin(device.displayWidth / 5)
        scrollable.fling(Direction.DOWN)
        device.waitForIdle()
        scrollable.fling(Direction.UP)
        device.waitForIdle()
    }

    companion object {
        private const val PACKAGE_NAME = "com.geofelixprimesolution.eqking"
    }
}

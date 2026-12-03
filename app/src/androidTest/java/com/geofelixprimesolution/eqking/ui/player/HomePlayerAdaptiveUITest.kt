package com.geofelixprimesolution.eqking.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomePlayerAdaptiveUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        EqRepository.init(context)
        StreamingAuthState.init(context)
    }

    @Test
    fun compactPhoneAt130PercentFontScale_keeps48dpTargetsAndUnclippedControls() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = false) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        HomePlayerScreen(paddingValues = PaddingValues(0.dp))
                    }
                }
            }
        }

        // Top bar touch targets meet Material 3's 48x48 dp minimum even on 360dp phones at 1.3x font scale
        composeTestRule.onNodeWithContentDescription("Expand Queue Sheet")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Play Stream URL")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Full Screen Player")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Song | Visualizer toggle and collapsed sheet tabs remain visible without clipping
        composeTestRule.onNodeWithText("Song").assertIsDisplayed()
        composeTestRule.onNodeWithText("Visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithText("UP NEXT").assertIsDisplayed()
        composeTestRule.onNodeWithText("LIBRARY").assertIsDisplayed()
        composeTestRule.onNodeWithText("STREAMING").assertIsDisplayed()

        // Expand sheet chevron meets 48dp minimum and expands cleanly
        composeTestRule.onNodeWithContentDescription("Expand list")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithContentDescription("Collapse list").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Collapse list").assertIsDisplayed()
    }

    @Test
    fun tabletPortraitWidth_switchesToTwoPaneWithActionPillsAndStreamingPane() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 800.dp, height = 960.dp)) {
                    HomePlayerScreen(paddingValues = PaddingValues(0.dp))
                }
            }
        }

        // Two-pane layout renders without single-pane drawer expand button
        composeTestRule.onNodeWithContentDescription("Expand list").assertDoesNotExist()
        // Left pane keeps full controls including action pills; right pane renders Streaming hub immediately
        composeTestRule.onNodeWithText("Song").assertExists()
        composeTestRule.onNodeWithText("Visualizer").assertExists()
        composeTestRule.onNodeWithText("Like").assertExists()
        composeTestRule.onNodeWithText("Save").assertExists()
        composeTestRule.onNodeWithText("STREAMING").assertExists()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("TIDAL").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("TIDAL").assertExists()
        composeTestRule.onNodeWithText("Spotify").assertExists()
    }

    @Test
    fun compactLandscapeHeight_rendersTwoPaneWithoutHidingActionPills() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 780.dp, height = 380.dp)) {
                    HomePlayerScreen(paddingValues = PaddingValues(0.dp))
                }
            }
        }

        // Compact landscape phone two-pane preserves core action pills alongside the right pane
        composeTestRule.onNodeWithContentDescription("Expand list").assertDoesNotExist()
        composeTestRule.onNodeWithText("Song").assertExists()
        composeTestRule.onNodeWithText("Like").assertExists()
        composeTestRule.onNodeWithText("STREAMING").assertExists()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("TIDAL").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("TIDAL").assertExists()
    }
}

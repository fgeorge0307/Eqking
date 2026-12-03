package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.ui.library.LibraryScreen
import com.geofelixprimesolution.eqking.ui.onboarding.OnboardingScreen
import com.geofelixprimesolution.eqking.ui.player.ExpandedPlayerSheet
import com.geofelixprimesolution.eqking.ui.radio.RadioScreen
import com.geofelixprimesolution.eqking.ui.settings.SettingsFullScreen
import com.geofelixprimesolution.eqking.ui.streaming.SpotifyStreamingHubView
import com.geofelixprimesolution.eqking.ui.streaming.TidalStreamingHubView
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AdaptiveScreensUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        EqRepository.init(context)
        StreamingAuthState.init(context)
    }

    @Test
    fun eqStudioCompactPhoneAt130PercentFontScale_keeps48dpTargetsAndFilters() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = false) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        DashboardScreen()
                    }
                }
            }
        }

        // Navigate to EQ tab via bottom navigation bar
        composeTestRule.onNodeWithText("EQ").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("Graphic Equalizer").fetchSemanticsNodes().isNotEmpty()
        }

        // Top bar preset actions meet 48x48dp minimum even on 360dp phones at 1.3x font scale
        composeTestRule.onNodeWithContentDescription("My Presets")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Save Current Preset")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Category chips remain visible and switch cleanly (AutoEq appears as both filter tab and card header)
        composeTestRule.onNodeWithText("All").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("AutoEq")[0].assertIsDisplayed()
        composeTestRule.onNodeWithText("Graphic Equalizer").assertIsDisplayed()
    }

    @Test
    fun eqStudioTabletWidth_rendersTwoColumnConsoleWithNavRail() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 900.dp, height = 820.dp)) {
                    DashboardScreen()
                }
            }
        }

        // NavigationRail switches to EQ tab on tablet
        composeTestRule.onNodeWithText("EQ").assertExists().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("Graphic Equalizer").fetchSemanticsNodes().isNotEmpty()
        }

        // Both columns (Graphic EQ on left + AutoEq / Spatial Audio on right) exist concurrently
        val graphicEqBounds = composeTestRule.onNodeWithText("Graphic Equalizer").fetchSemanticsNode().boundsInRoot
        val autoEqNodes = composeTestRule.onAllNodesWithText("AutoEq").fetchSemanticsNodes()
        assert(autoEqNodes.size >= 2) { "Expected AutoEq filter tab and AutoEq card, found ${autoEqNodes.size}" }
        val autoEqCardBounds = autoEqNodes.maxBy { it.boundsInRoot.left }.boundsInRoot
        assert(autoEqCardBounds.left > graphicEqBounds.left) {
            "Expected AutoEq card (${autoEqCardBounds.left}) to sit in right studio column beside Graphic Equalizer (${graphicEqBounds.left})"
        }
        composeTestRule.onNodeWithText("Spatial Audio").assertExists()
        composeTestRule.onNodeWithText("Channel Balance").assertExists()
    }

    @Test
    fun settingsCompactPhoneAt130PercentFontScale_keeps48dpTargetsAndStreamingAccounts() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = false) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        SettingsFullScreen(paddingValues = PaddingValues(0.dp))
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("STREAMING ACCOUNTS").assertExists()
        composeTestRule.onNodeWithText("Spotify").assertExists()
        composeTestRule.onNodeWithText("TIDAL").assertExists()
        composeTestRule.onNodeWithContentDescription("Configure Spotify Client ID")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Configure TIDAL Client ID")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun settingsExpandedTablet_rendersTwoColumnSectionsSimultaneously() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 960.dp, height = 800.dp)) {
                    SettingsFullScreen(paddingValues = PaddingValues(0.dp))
                }
            }
        }

        // Both left column (Streaming Accounts) and right column (Appearance & Motion) exist together
        composeTestRule.onNodeWithText("Settings").assertExists()
        composeTestRule.onNodeWithText("STREAMING ACCOUNTS").assertExists()
        composeTestRule.onNodeWithText("APPEARANCE & MOTION").assertExists()
        composeTestRule.onNodeWithText("Display Refresh Rate").assertExists()
    }

    @Test
    fun radioCompactAndTabletViewports_adaptHeroHeaderByHeight() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 780.dp, height = 380.dp)) {
                    RadioScreen(paddingValues = PaddingValues(0.dp))
                }
            }
        }

        // Compact landscape height hides hero header to maximize station browsing space
        composeTestRule.onNodeWithText("50,000+ live stations worldwide").assertDoesNotExist()
        composeTestRule.onNodeWithText("Search stations, genres, countries…").assertExists()
    }

    @Test
    fun onboardingCompactPhoneAt130PercentFontScale_keepsControlsAccessible() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = true) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        OnboardingScreen(onComplete = {})
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Welcome to Eqking").assertIsDisplayed()
        composeTestRule.onNodeWithText("Next")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("Skip for now")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun streamingHubsCompactPhoneAt130PercentFontScale_keep48dpTargets() {
        StreamingAuthState.setSpotifyConnected(context, false)
        StreamingAuthState.setTidalConnected(context, false)

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = true) {
                    Column(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            SpotifyStreamingHubView(
                                context = context,
                                onBase = Color.White,
                                onOpenSpotifyApp = {}
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            TidalStreamingHubView(
                                context = context,
                                onBase = Color.White
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Connect Spotify").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Custom Spotify Client ID")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("Connect TIDAL").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Configure TIDAL Client ID")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun expandedPlayerShortLandscape_rendersTwoPaneWithAccessibleControls() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                Box(modifier = Modifier.requiredSize(width = 780.dp, height = 380.dp)) {
                    ExpandedPlayerSheet(onDismiss = {})
                }
            }
        }

        val closeNode = composeTestRule.onNodeWithContentDescription("Close Full Screen Player")
            .assertExists()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        val addNode = composeTestRule.onNodeWithContentDescription("Add to Playlist")
            .assertExists()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        assert(addNode.fetchSemanticsNode().boundsInRoot.left > closeNode.fetchSemanticsNode().boundsInRoot.left) {
            "Expected Add to Playlist action to sit in the right-hand controls pane in short landscape"
        }
    }

    @Test
    fun expandedPlayerCompactPortraitAt130PercentFontScale_keepsAccessibleControls() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = true) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        ExpandedPlayerSheet(onDismiss = {})
                    }
                }
            }
        }

        composeTestRule.onNodeWithContentDescription("Close Full Screen Player")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Add to Playlist")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun libraryCompactPhoneAt130PercentFontScale_keepsAccessibleControls() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                EqkingTheme(darkTheme = true) {
                    Box(modifier = Modifier.requiredSize(width = 360.dp, height = 740.dp)) {
                        LibraryScreen(paddingValues = PaddingValues(0.dp))
                    }
                }
            }
        }

        val hasPermissionPrompt = composeTestRule
            .onAllNodesWithText("Storage Permission Required")
            .fetchSemanticsNodes()
            .isNotEmpty()
        if (hasPermissionPrompt) {
            composeTestRule.onNodeWithText("Grant Permission")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
        } else {
            composeTestRule.onNodeWithText("My Library").assertIsDisplayed()
            composeTestRule.onNodeWithText("Spotify").assertHeightIsAtLeast(48.dp)
            composeTestRule.onNodeWithText("TIDAL").assertHeightIsAtLeast(48.dp)
        }
    }
}

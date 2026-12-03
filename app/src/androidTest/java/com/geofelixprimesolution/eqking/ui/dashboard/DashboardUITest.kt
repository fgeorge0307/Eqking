package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.geofelixprimesolution.eqking.audio.EqRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DashboardUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        EqRepository.init(context)
        StreamingAuthState.init(context)
    }

    @Test
    fun dashboardScreen_rendersNavigationStreamingAccountsAndStreamingHubs() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                DashboardScreen()
            }
        }

        // Verify all 4 primary bottom-nav destinations render
        composeTestRule.onNodeWithText("Home").assertIsDisplayed()
        composeTestRule.onNodeWithText("EQ").assertIsDisplayed()
        composeTestRule.onNodeWithText("Radio").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

        // Navigate to Settings and verify Spotify & TIDAL account rows render
        composeTestRule.onNodeWithText("Settings").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("STREAMING ACCOUNTS").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Spotify").assertIsDisplayed()
        composeTestRule.onNodeWithText("TIDAL").assertIsDisplayed()

        // Navigate back to Home and expand Streaming sheet to verify TIDAL & Spotify pills are visible
        composeTestRule.onNodeWithText("Home").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("STREAMING").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Expand list").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithText("TIDAL").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("TIDAL").assertIsDisplayed()
        composeTestRule.onNodeWithText("Spotify").assertIsDisplayed()
    }
}

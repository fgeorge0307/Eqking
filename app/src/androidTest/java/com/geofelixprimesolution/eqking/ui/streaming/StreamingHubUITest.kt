package com.geofelixprimesolution.eqking.ui.streaming

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.ui.theme.EqkingTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class StreamingHubUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var previousTidalClientId: String = ""
    private var previousSpotifyClientId: String = ""
    private var previousTidalConnected: Boolean = false
    private var previousSpotifyConnected: Boolean = false

    @Before
    fun setUp() {
        StreamingAuthState.init(context)
        previousTidalClientId = StreamingAuthState.customTidalClientId.value
        previousSpotifyClientId = StreamingAuthState.customSpotifyClientId.value
        previousTidalConnected = StreamingAuthState.isTidalConnected.value
        previousSpotifyConnected = StreamingAuthState.isSpotifyConnected.value

        StreamingAuthState.setTidalConnected(context, false)
        StreamingAuthState.setSpotifyConnected(context, false)
        StreamingAuthState.setCustomTidalClientId(context, "")
    }

    @After
    fun tearDown() {
        StreamingAuthState.setCustomTidalClientId(context, previousTidalClientId)
        StreamingAuthState.setCustomSpotifyClientId(context, previousSpotifyClientId)
        StreamingAuthState.setTidalConnected(context, previousTidalConnected)
        StreamingAuthState.setSpotifyConnected(context, previousSpotifyConnected)
    }

    @Test
    fun tidalStreamingHub_displaysNativeOnboardingAndOpensClientIdDialog() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                TidalStreamingHubView(
                    context = context,
                    onBase = Color.White
                )
            }
        }

        composeTestRule.onNodeWithText("Connect TIDAL").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native Hi-Res TIDAL Streaming Inside Eqking").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enter TIDAL Developer Client ID").performClick()

        composeTestRule.onNodeWithText("TIDAL Developer Client ID").assertIsDisplayed()
        composeTestRule.onNodeWithText(TidalManager.REDIRECT_URI).assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun spotifyStreamingHub_displaysConnectOnboardingAndOpensClientIdDialog() {
        composeTestRule.setContent {
            EqkingTheme(darkTheme = true) {
                SpotifyStreamingHubView(
                    context = context,
                    onBase = Color.White,
                    onOpenSpotifyApp = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Connect Spotify").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign In").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Custom Spotify Client ID").performClick()

        composeTestRule.onNodeWithText("Custom Spotify Client ID").assertIsDisplayed()
        composeTestRule.onNodeWithText("Redirect URI: ${SpotifyManager.REDIRECT_URI}").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
    }
}

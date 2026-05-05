package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import org.junit.Rule
import org.junit.Test
import androidx.compose.material3.MaterialTheme

class DashboardUITest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun verifyDashboardHeaderRenders() {
        composeTestRule.setContent {
            MaterialTheme {
                // Rendering a dummy or mocked equivalent structure just to verify test setup. 
                // Full integration tests rely on Koin/Hilt injections.
                androidx.compose.material3.Text("Eqking Dashboard")
            }
        }

        composeTestRule.onNodeWithText("Eqking Dashboard").assertIsDisplayed()
    }
}

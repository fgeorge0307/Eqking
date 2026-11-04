package com.geofelixprimesolution.eqking.streaming

import android.content.Intent
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TidalManagerTest {

    @Test
    fun getAuthorizationUrl_shouldReturnCorrectFormat() {
        val url = TidalManager.getAuthorizationUrl()

        assertTrue(
            "URL is missing key parameters.",
            url.contains("client_id=${TidalManager.CLIENT_ID}") &&
                url.contains("redirect_uri=${TidalManager.REDIRECT_URI}")
        )
    }

    @Test
    fun isConfigured_returnsFalseForPlaceholderClientId() {
        assertFalse(TidalManager.isConfigured())
        assertFalse(DeezerManager.isConfigured())
    }

    @Test
    fun extractCodeFromIntent_shouldExtractCodeFromValidUri() {
        val mockUri = mockk<Uri>()
        every { mockUri.scheme } returns "eqking"
        every { mockUri.host } returns "tidal-callback"
        every { mockUri.getQueryParameter("code") } returns "TESTCODE123"

        val mockIntent = mockk<Intent>()
        every { mockIntent.data } returns mockUri

        val extractedCode = TidalManager.extractCodeFromIntent(mockIntent)
        assertEquals("TESTCODE123", extractedCode)
    }

    @Test
    fun extractCodeFromIntent_shouldReturnNullForInvalidUri() {
        val mockUri = mockk<Uri>()
        every { mockUri.scheme } returns "http"
        every { mockUri.host } returns "example.com"

        val mockIntent = mockk<Intent>()
        every { mockIntent.data } returns mockUri

        val extractedCode = TidalManager.extractCodeFromIntent(mockIntent)
        assertNull(extractedCode)
    }

    @Test
    fun exchangeCodeForTokens_shouldSucceedWithValidCode() = runBlocking {
        val validCode = "VALIDTESTCODE"

        val result = TidalManager.exchangeCodeForTokens(validCode)

        assertNotNull("Token exchange should return a result.", result)
        val (accessToken, refreshToken) = result!!
        assertTrue("Access token must not be blank.", accessToken.isNotBlank())
        assertTrue("Refresh token must not be blank.", refreshToken.isNotBlank())
    }

    @Test
    fun exchangeCodeForTokens_shouldFailWithInvalidCode() = runBlocking {
        val invalidCode = ""

        val result = TidalManager.exchangeCodeForTokens(invalidCode)

        assertNull("Token exchange should fail and return null for empty code.", result)
    }
}
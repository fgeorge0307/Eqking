package com.geofelixprimesolution.eqking.streaming

import android.content.Intent
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TidalManagerTest {

    @Test
    fun scopes_containOfficialThirdPartyScopesAndNoInternalScopes() {
        assertTrue(TidalManager.SCOPES.contains("user.read"))
        assertTrue(TidalManager.SCOPES.contains("collection.read"))
        assertTrue(TidalManager.SCOPES.contains("playlists.read"))
        assertTrue(TidalManager.SCOPES.contains("playback"))
        assertTrue(TidalManager.SCOPES.contains("search.read"))
        assertFalse("Internal scope r_usr must not be requested", TidalManager.SCOPES.contains("r_usr"))
        assertFalse("Internal scope w_usr must not be requested", TidalManager.SCOPES.contains("w_usr"))
    }

    @Test
    fun isConfigured_returnsFalseWhenNoClientIdConfigured() {
        assertFalse(TidalManager.isConfigured())
        assertFalse(DeezerManager.isConfigured())
    }

    @Test
    fun extractLoginQueryFromIntent_extractsFullEncodedQueryFromValidTidalRedirect() {
        val mockUri = mockk<Uri>()
        every { mockUri.scheme } returns "eqking"
        every { mockUri.host } returns "tidal-callback"
        every { mockUri.encodedQuery } returns "code=ABC_123&state=XYZ_STATE"

        val mockIntent = mockk<Intent>()
        every { mockIntent.data } returns mockUri

        val extracted = TidalManager.extractLoginQueryFromIntent(mockIntent)
        assertEquals("code=ABC_123&state=XYZ_STATE", extracted)
    }

    @Test
    fun extractLoginQueryFromIntent_returnsNullForOtherHostsOrBlankQuery() {
        val wrongHostUri = mockk<Uri>()
        every { wrongHostUri.scheme } returns "eqking"
        every { wrongHostUri.host } returns "callback"
        every { wrongHostUri.encodedQuery } returns "code=123"

        val wrongHostIntent = mockk<Intent>()
        every { wrongHostIntent.data } returns wrongHostUri
        assertNull(TidalManager.extractLoginQueryFromIntent(wrongHostIntent))

        val blankQueryUri = mockk<Uri>()
        every { blankQueryUri.scheme } returns "eqking"
        every { blankQueryUri.host } returns "tidal-callback"
        every { blankQueryUri.encodedQuery } returns ""

        val blankQueryIntent = mockk<Intent>()
        every { blankQueryIntent.data } returns blankQueryUri
        assertNull(TidalManager.extractLoginQueryFromIntent(blankQueryIntent))
    }
}

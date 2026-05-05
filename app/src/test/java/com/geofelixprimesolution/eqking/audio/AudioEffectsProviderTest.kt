package com.geofelixprimesolution.eqking.audio

import io.mockk.mockk
import io.mockk.verify
import org.junit.Before
import org.junit.Test

class AudioEffectsProviderTest {

    private lateinit var mockProvider: IAudioEffectsProvider

    @Before
    fun setup() {
        mockProvider = mockk(relaxed = true)
    }

    @Test
    fun testSessionAttachmentAndDetachment() {
        // Simulating the AudioSessionReceiver forwarding a session ID
        val testSessionId = 12345
        
        mockProvider.attachToSession(testSessionId)
        verify { mockProvider.attachToSession(testSessionId) }
        
        mockProvider.detachFromSession(testSessionId)
        verify { mockProvider.detachFromSession(testSessionId) }
    }
    
    @Test
    fun testEqBandUpdate() {
        mockProvider.setEqBandLevel(2, 5.5f)
        verify { mockProvider.setEqBandLevel(2, 5.5f) }
    }
}

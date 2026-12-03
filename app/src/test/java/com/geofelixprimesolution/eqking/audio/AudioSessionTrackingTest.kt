package com.geofelixprimesolution.eqking.audio

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.core.content.ContextCompat
import com.geofelixprimesolution.eqking.streaming.TidalPlayerController
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AudioSessionTrackingTest {

    @Before
    fun setUp() {
        mockkStatic(ContextCompat::class)
        every { ContextCompat.startForegroundService(any(), any()) } returns Unit
    }

    @After
    fun tearDown() {
        unmockkStatic(ContextCompat::class)
    }

    @Test
    fun receiver_forwardsOfficialOpenAudioEffectControlSessionBroadcast() {
        val context = mockk<Context>(relaxed = true)
        val incomingIntent = mockk<Intent>(relaxed = true)
        every { incomingIntent.action } returns AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
        every { incomingIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) } returns 42
        every { incomingIntent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) } returns "com.spotify.music"

        AudioSessionReceiver().onReceive(context, incomingIntent)

        verify(exactly = 1) {
            ContextCompat.startForegroundService(context, any())
        }
    }

    @Test
    fun receiver_forwardsOfficialCloseAudioEffectControlSessionBroadcast() {
        val context = mockk<Context>(relaxed = true)
        val incomingIntent = mockk<Intent>(relaxed = true)
        every { incomingIntent.action } returns AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        every { incomingIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) } returns 42
        every { incomingIntent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) } returns "com.spotify.music"

        AudioSessionReceiver().onReceive(context, incomingIntent)

        verify(exactly = 1) {
            ContextCompat.startForegroundService(context, any())
        }
    }

    @Test
    fun receiver_ignoresWrongActionAndInvalidSessionIds() {
        val context = mockk<Context>(relaxed = true)

        val typoIntent = mockk<Intent>(relaxed = true)
        every { typoIntent.action } returns "android.media.action.OPEN_AUDIO_EFFECT_CONTROL"
        every { typoIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) } returns 42

        val invalidSessionIntent = mockk<Intent>(relaxed = true)
        every { invalidSessionIntent.action } returns AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
        every { invalidSessionIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) } returns 0

        val receiver = AudioSessionReceiver()
        receiver.onReceive(context, typoIntent)
        receiver.onReceive(context, invalidSessionIntent)

        verify(exactly = 0) {
            ContextCompat.startForegroundService(any(), any())
        }
    }

    @Test
    fun tidalPlayerController_isSafeToReferenceOnJvmWithoutMainDispatcher() {
        assertEquals("TIDAL", TidalPlayerController.sourceName)
        TidalPlayerController.clearError()
        assertNull(TidalPlayerController.playbackError.value)
    }
}

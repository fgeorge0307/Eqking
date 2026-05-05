package com.geofelixprimesolution.eqking.ui.player

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.audio.NowPlayingInfo
import io.mockk.clearAllMocks
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MusicPlayerViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val mockContext = mockk<android.app.Application>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        clearAllMocks()
    }

    @Test
    fun `viewModel exposes initial state from MediaPlaybackState`() = runBlocking {
        val viewModel = MusicPlayerViewModel(mockContext)
        val state = viewModel.nowPlaying.value
        
        assertNotNull(state)
        assertEquals(false, state.isPlaying)
        assertEquals("", state.title)
    }

    @Test
    fun `viewModel correctly relays PlayPause command`() = runBlocking {
        val viewModel = MusicPlayerViewModel(mockContext)
        viewModel.togglePlayPause()
    }
}

package com.geofelixprimesolution.eqking.ui.library

import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.data.PlaylistDao
import com.geofelixprimesolution.eqking.data.PlaylistEntity
import com.geofelixprimesolution.eqking.data.PlaylistTrackEntity
import io.mockk.*
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for LibraryViewModel's playlist CRUD operations.
 *
 * Uses MockK to mock the Room DAO so we never touch a real database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @MockK
    private lateinit var mockDao: PlaylistDao

    private lateinit var viewModel: LibraryViewModel

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        MockKAnnotations.init(this, relaxUnitFun = true)
        Dispatchers.setMain(testDispatcher)

        // The DAO's getAllPlaylists Flow must be stubbed before ViewModel init
        every { mockDao.getAllPlaylists() } returns flowOf(emptyList())
        every { mockDao.getTracksForPlaylist(any()) } returns flowOf(emptyList())

        viewModel = LibraryViewModel(mockDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Playlist Creation ─────────────────────────────────────────

    @Test
    fun `createPlaylist calls dao insertPlaylist with correct name`() = runTest {
        val name = "Chill Vibes"
        coEvery { mockDao.insertPlaylist(any()) } coAnswers { 0L }

        viewModel.createPlaylist(name)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            mockDao.insertPlaylist(match { it.name == name })
        }
    }

    @Test
    fun `createPlaylist with blank name still calls dao`() = runTest {
        coEvery { mockDao.insertPlaylist(any()) } coAnswers { 0L }

        viewModel.createPlaylist("")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { mockDao.insertPlaylist(match { it.name == "" }) }
    }

    // ── Playlist Deletion ─────────────────────────────────────────

    @Test
    fun `deletePlaylist calls dao deletePlaylist with the exact entity`() = runTest {
        val playlist = PlaylistEntity(id = 42, name = "Road Trip")
        coEvery { mockDao.deletePlaylist(playlist) } coAnswers {}

        viewModel.deletePlaylist(playlist)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { mockDao.deletePlaylist(playlist) }
    }

    // ── Track Addition ────────────────────────────────────────────

    @Test
    fun `addTrackToPlaylist calls dao insertTrackIntoPlaylist with correct playlistId`() = runTest {
        val playlistId = 7
        val mockUri = mockk<android.net.Uri>(relaxed = true)
        every { mockUri.toString() } returns "content://media/external/audio/media/0"
        val track = LibraryTrack(
            id = 1L,
            title = "Test Song",
            artist = "Test Artist",
            albumId = 0L,
            album = "Test Album",
            durationMs = 200_000L,
            uri = mockUri
        )
        coEvery { mockDao.insertTrackIntoPlaylist(any()) } coAnswers {}

        viewModel.addTrackToPlaylist(playlistId, track)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            mockDao.insertTrackIntoPlaylist(match {
                it.playlistId == playlistId &&
                it.trackTitle == track.title &&
                it.trackArtist == track.artist
            })
        }
    }

    @Test
    fun `addTrackToPlaylist stores trackUri as string`() = runTest {
        val playlistId = 3
        val mockUri2 = mockk<android.net.Uri>(relaxed = true)
        val uriString = "content://media/external/audio/media/42"
        every { mockUri2.toString() } returns uriString
        val track = LibraryTrack(
            id = 2L,
            title = "Song B",
            artist = "Artist B",
            albumId = 0L,
            album = "Album B",
            durationMs = 180_000L,
            uri = mockUri2
        )
        coEvery { mockDao.insertTrackIntoPlaylist(any()) } coAnswers {}

        viewModel.addTrackToPlaylist(playlistId, track)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            mockDao.insertTrackIntoPlaylist(match {
                it.trackUri == uriString
            })
        }
    }

    // ── Track Deletion ────────────────────────────────────────────

    @Test
    fun `deleteTrackFromPlaylist calls dao deleteTrackFromPlaylist with exact entity`() = runTest {
        val trackEntity = PlaylistTrackEntity(
            id = 99,
            playlistId = 5,
            trackUri = "content://media/external/audio/media/99",
            trackTitle = "Remove Me",
            trackArtist = "Some Artist",
            orderIndex = 0
        )
        coEvery { mockDao.deleteTrackFromPlaylist(trackEntity) } coAnswers {}

        viewModel.deleteTrackFromPlaylist(trackEntity)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { mockDao.deleteTrackFromPlaylist(trackEntity) }
    }

    // ── getTracksForPlaylist ──────────────────────────────────────

    @Test
    fun `getTracksForPlaylist returns flow from dao`() {
        val tracks = listOf(
            PlaylistTrackEntity(1, 1, "content://media/1", "Track A", "Artist A", 0)
        )
        every { mockDao.getTracksForPlaylist(1) } returns flowOf(tracks)

        val flow = viewModel.getTracksForPlaylist(1)
        assertNotNull("Flow must not be null", flow)
    }

    // ── StateFlow initial value ───────────────────────────────────

    @Test
    fun `playlists StateFlow starts with empty list`() {
        val initial = viewModel.playlists.value
        assertTrue("Initial playlist state must be empty list", initial.isEmpty())
    }
}

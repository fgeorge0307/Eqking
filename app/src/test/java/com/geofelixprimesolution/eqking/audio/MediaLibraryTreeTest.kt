package com.geofelixprimesolution.eqking.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLibraryTreeTest {

    @Test
    fun paginate_returnsExpectedSlicesAndHandlesBounds() {
        val items = listOf("a", "b", "c", "d", "e")

        assertEquals(listOf("a", "b"), LocalMediaPlaybackService.paginate(items, page = 0, pageSize = 2))
        assertEquals(listOf("c", "d"), LocalMediaPlaybackService.paginate(items, page = 1, pageSize = 2))
        assertEquals(listOf("e"), LocalMediaPlaybackService.paginate(items, page = 2, pageSize = 2))
        assertTrue(LocalMediaPlaybackService.paginate(items, page = 3, pageSize = 2).isEmpty())
    }

    @Test
    fun paginate_handlesInvalidArgumentsAndEmptyList() {
        val items = listOf("a", "b")
        assertTrue(LocalMediaPlaybackService.paginate(emptyList<String>(), page = 0, pageSize = 10).isEmpty())
        assertTrue(LocalMediaPlaybackService.paginate(items, page = -1, pageSize = 2).isEmpty())
        assertTrue(LocalMediaPlaybackService.paginate(items, page = 0, pageSize = 0).isEmpty())
        assertTrue(LocalMediaPlaybackService.paginate(items, page = Int.MAX_VALUE, pageSize = 50).isEmpty())
    }

    @Test
    fun mediaIds_areDistinctAndNonEmpty() {
        val ids = setOf(
            LocalMediaPlaybackService.ROOT_ID,
            LocalMediaPlaybackService.FAVORITES_ID,
            LocalMediaPlaybackService.RADIO_ID,
            LocalMediaPlaybackService.LOCAL_MUSIC_ID,
            LocalMediaPlaybackService.PLAYLISTS_ID,
            LocalMediaPlaybackService.PLAYLIST_PREFIX,
            LocalMediaPlaybackService.STATION_PREFIX,
            LocalMediaPlaybackService.TRACK_PREFIX,
            LocalMediaPlaybackService.PLAYLIST_TRACK_PREFIX
        )
        assertEquals(9, ids.size)
        assertTrue(ids.all { it.isNotBlank() })
    }
}

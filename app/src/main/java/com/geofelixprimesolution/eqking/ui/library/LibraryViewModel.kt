package com.geofelixprimesolution.eqking.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.data.PlaylistDao
import com.geofelixprimesolution.eqking.data.PlaylistEntity
import com.geofelixprimesolution.eqking.data.PlaylistTrackEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(private val playlistDao: PlaylistDao) : ViewModel() {

    val playlists: StateFlow<List<PlaylistEntity>> = playlistDao.getAllPlaylists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            playlistDao.insertPlaylist(PlaylistEntity(name = name))
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch {
            playlistDao.deletePlaylist(playlist)
        }
    }

    fun addTrackToPlaylist(playlistId: Int, track: LibraryTrack) {
        viewModelScope.launch {
            val trackEntity = PlaylistTrackEntity(
                playlistId = playlistId,
                trackUri = track.uri.toString(),
                trackTitle = track.title,
                trackArtist = track.artist,
                orderIndex = System.currentTimeMillis().toInt() // Simplified tail pushing
            )
            playlistDao.insertTrackIntoPlaylist(trackEntity)
        }
    }

    fun getTracksForPlaylist(playlistId: Int) = playlistDao.getTracksForPlaylist(playlistId)

    fun deleteTrackFromPlaylist(track: PlaylistTrackEntity) {
        viewModelScope.launch {
            playlistDao.deleteTrackFromPlaylist(track)
        }
    }

    companion object {
        fun Factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LibraryViewModel(EqDatabase.getDatabase(context).playlistDao())
            }
        }
    }
}

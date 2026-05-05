package com.geofelixprimesolution.eqking.ui.radio

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.geofelixprimesolution.eqking.audio.LocalMediaController
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.data.EqDatabase
import com.geofelixprimesolution.eqking.data.toFavoriteStation
import com.geofelixprimesolution.eqking.data.toRadioStation
import com.geofelixprimesolution.eqking.network.RadioRepository
import com.geofelixprimesolution.eqking.network.RadioStation
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

sealed class RadioUiState {
    object Loading : RadioUiState()
    data class Success(val stations: List<RadioStation>) : RadioUiState()
    data class Error(val message: String) : RadioUiState()
}

class RadioViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        val GENRES = listOf(
            "All", "Favorites", "Pop", "Rock", "Jazz", "Classical",
            "Electronic", "Hip-Hop", "R&B", "Country", "News", "Sports", "Talk"
        )
    }

    private val favoriteStationDao = EqDatabase.getDatabase(application).favoriteStationDao()

    private val _uiState = MutableStateFlow<RadioUiState>(RadioUiState.Loading)
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedGenre = MutableStateFlow("All")
    val selectedGenre: StateFlow<String> = _selectedGenre.asStateFlow()

    private val _currentStation = MutableStateFlow<RadioStation?>(null)
    val currentStation: StateFlow<RadioStation?> = _currentStation.asStateFlow()

    /** Set of favorite station UUIDs — kept live from Room for O(1) UI lookup. */
    private val _favoriteUuids = MutableStateFlow<Set<String>>(emptySet())
    val favoriteUuids: StateFlow<Set<String>> = _favoriteUuids.asStateFlow()

    /** One-shot snackbar messages for vote feedback. */
    private val _voteEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val voteEvent: SharedFlow<String> = _voteEvent.asSharedFlow()

    val isPlaying: StateFlow<Boolean> = LocalMediaController.isPlayingLocal

    private var searchJob: Job? = null

    /** Prevents duplicate votes within a single app session. */
    private val votedThisSession = mutableSetOf<String>()

    init {
        loadTopStations()

        // Keep _favoriteUuids in sync and update Favorites tab live when DB changes
        viewModelScope.launch {
            favoriteStationDao.getAllFavorites().collect { favorites ->
                _favoriteUuids.value = favorites.map { it.uuid }.toSet()
                if (_selectedGenre.value == "Favorites") {
                    _uiState.value = RadioUiState.Success(favorites.map { it.toRadioStation() })
                }
            }
        }

        // Clear current station when playback stops externally
        viewModelScope.launch {
            LocalMediaController.isPlayingLocal.collect { playing ->
                if (!playing && MediaPlaybackState.nowPlaying.value.sourceApp != "Local Files") {
                    _currentStation.value = null
                }
            }
        }
    }

    fun loadTopStations() {
        searchJob?.cancel()
        viewModelScope.launch {
            _uiState.value = RadioUiState.Loading
            try {
                val stations = RadioRepository.getTopStations()
                _uiState.value = RadioUiState.Success(stations)
            } catch (e: Exception) {
                _uiState.value = RadioUiState.Error("Couldn't reach radio server. Check your connection.")
            }
        }
    }

    fun onSearchQuery(query: String) {
        _searchQuery.value = query
        _selectedGenre.value = "All"
        searchJob?.cancel()
        if (query.isBlank()) {
            loadTopStations()
            return
        }
        searchJob = viewModelScope.launch {
            delay(400) // debounce
            _uiState.value = RadioUiState.Loading
            try {
                val stations = RadioRepository.searchStations(query)
                _uiState.value = RadioUiState.Success(stations)
            } catch (e: Exception) {
                _uiState.value = RadioUiState.Error("Search failed. Try again.")
            }
        }
    }

    fun onGenreSelected(genre: String) {
        _selectedGenre.value = genre
        _searchQuery.value = ""
        searchJob?.cancel()

        if (genre == "Favorites") {
            // Load from Room; the init collector keeps the list live while on this tab
            searchJob = viewModelScope.launch {
                _uiState.value = RadioUiState.Loading
                val favorites = favoriteStationDao.getAllFavorites().first()
                _uiState.value = RadioUiState.Success(favorites.map { it.toRadioStation() })
            }
            return
        }

        searchJob = viewModelScope.launch {
            _uiState.value = RadioUiState.Loading
            try {
                val stations = if (genre == "All") {
                    RadioRepository.getTopStations()
                } else {
                    RadioRepository.getStationsByTag(genre.lowercase())
                }
                _uiState.value = RadioUiState.Success(stations)
            } catch (e: Exception) {
                _uiState.value = RadioUiState.Error("Couldn't load $genre stations.")
            }
        }
    }

    fun playStation(station: RadioStation, context: Context) {
        viewModelScope.launch {
            _currentStation.value = station
            // Register click with radio-browser.info (API etiquette; fire-and-forget)
            launch(Dispatchers.IO) { RadioRepository.registerClick(station.uuid) }
            val bitmap = withContext(Dispatchers.IO) {
                if (station.faviconUrl.isNotEmpty()) {
                    try {
                        val url = java.net.URL(station.faviconUrl)
                        val conn = url.openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }
                        BitmapFactory.decodeStream(conn.getInputStream())
                    } catch (e: Exception) { null }
                } else null
            }
            LocalMediaController.playRadioStream(
                context = context,
                url = station.streamUrl,
                stationName = station.name,
                country = station.country,
                albumArt = bitmap
            )
        }
    }

    fun stopStation() {
        _currentStation.value = null
        LocalMediaController.stopRadioStream()
    }

    fun togglePlayPause() {
        LocalMediaController.togglePlayPause()
    }

    fun toggleFavorite(station: RadioStation) {
        viewModelScope.launch(Dispatchers.IO) {
            if (station.uuid in _favoriteUuids.value) {
                favoriteStationDao.removeFavoriteByUuid(station.uuid)
            } else {
                favoriteStationDao.addFavorite(station.toFavoriteStation())
            }
        }
    }

    fun voteForStation(station: RadioStation) {
        if (station.uuid in votedThisSession) {
            _voteEvent.tryEmit("Already voted for ${station.name} this session.")
            return
        }
        votedThisSession.add(station.uuid)
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) { RadioRepository.voteForStation(station.uuid) }
            _voteEvent.tryEmit(
                if (success) "Voted for ${station.name}!" else "Vote already registered for this station."
            )
        }
    }
}

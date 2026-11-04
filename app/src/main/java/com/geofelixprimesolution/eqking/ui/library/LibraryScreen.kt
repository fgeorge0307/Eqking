package com.geofelixprimesolution.eqking.ui.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp

import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.geofelixprimesolution.eqking.audio.LibraryAlbum
import com.geofelixprimesolution.eqking.audio.LibraryArtist
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.audio.LocalMediaController
import com.geofelixprimesolution.eqking.audio.LocalMusicRepository
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import com.geofelixprimesolution.eqking.data.PlaylistEntity
import com.geofelixprimesolution.eqking.streaming.SpotifyPlaylist
import com.geofelixprimesolution.eqking.streaming.SpotifyRepository
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.ui.theme.pressScale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    paddingValues: PaddingValues
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        }
    }

    if (!hasPermission) {
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text("Storage Permission Required", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Eqking needs access to your local music library.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { permissionLauncher.launch(requiredPermission) }) {
                    Text("Grant Permission")
                }
            }
        }
        return
    }

    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(context))
    val repository = remember { LocalMusicRepository(context) }
    var tracks by remember { mutableStateOf<List<LibraryTrack>>(emptyList()) }
    var albums by remember { mutableStateOf<List<LibraryAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<LibraryArtist>>(emptyList()) }
    
    // Persistent streaming auth state — survives navigation and app restarts
    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val isTidalConnected by StreamingAuthState.isTidalConnected.collectAsState()
    val isDeezerConnected by StreamingAuthState.isDeezerConnected.collectAsState()
    
    var isLoading by remember { mutableStateOf(true) }

    // Spotify state from the repository singleton
    val spotifyTracks by SpotifyRepository.tracks.collectAsState()
    val spotifyPlaylists by SpotifyRepository.playlists.collectAsState()
    val isSpotifyDataLoading by SpotifyRepository.isLoading.collectAsState()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            tracks = repository.getTracks()
            albums = repository.getAlbums()
            artists = repository.getArtists()
        }
        isLoading = false
    }

    // Auto-load Spotify library when the user connects (or reconnects)
    LaunchedEffect(isSpotifyConnected) {
        if (isSpotifyConnected) {
            val token = StreamingAuthState.spotifyAccessToken.value
            if (token.isEmpty()) {
                // Connected flag without a real token — clear so the chip
                // shows disconnected and the user is prompted to re-auth.
                StreamingAuthState.setSpotifyConnected(context, false)
            } else if (SpotifyRepository.tracks.value.isEmpty() && !SpotifyRepository.isLoading.value) {
                SpotifyRepository.loadLibrary(context, token)
            }
        }
    }

    val tabs = listOf("Songs", "Albums", "Artists", "Playlists")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    var selectedAlbum by remember { mutableStateOf<LibraryAlbum?>(null) }
    var selectedArtist by remember { mutableStateOf<LibraryArtist?>(null) }
    
    // Global State Hoisted for Playlist Addition
    var trackToAdd by remember { mutableStateOf<LibraryTrack?>(null) }
    val playlists by libraryViewModel.playlists.collectAsState()

    if (trackToAdd != null) {
        val activeTrack = trackToAdd!!
        AlertDialog(
            onDismissRequest = { trackToAdd = null },
            title = { Text("Add to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text("No playlists available. Please create one first.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn {
                        items(playlists, key = { it.id }) { playlist ->
                            Text(
                                text = playlist.name,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    libraryViewModel.addTrackToPlaylist(playlist.id, activeTrack)
                                    trackToAdd = null
                                }.padding(vertical = 12.dp),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { trackToAdd = null }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0A)).padding(paddingValues)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "My Library",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            // Streaming Integration Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.clip(CircleShape).background(if (isSpotifyConnected) Color(0xFF1DB954) else Color(0xFF1DB954).copy(alpha = 0.2f))
                    .clickable { 
                        if (!isSpotifyConnected) {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(SpotifyManager.getAuthorizationUrl(context)))
                            context.startActivity(intent)
                        } else {
                            StreamingAuthState.setSpotifyConnected(context, false)
                            StreamingAuthState.clearSpotifyToken(context)
                            SpotifyRepository.clear()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text(if (isSpotifyConnected) "Spotify ✓" else "Spotify", color = if (isSpotifyConnected) Color.Black else Color(0xFF1DB954), fontWeight = FontWeight.Bold, fontSize = 12.dynamicSp()) }
                
                // NOTE: Tidal/Deezer OAuth is a stub (placeholder client IDs, no real token
                // exchange) — launching it would either fail or fake a "connected" state that
                // does nothing underneath. Disabled with a "coming soon" toast until a real
                // integration lands, instead of presenting a broken connect flow.
                Box(
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.1f))
                    .clickable {
                        android.widget.Toast.makeText(context, "Tidal integration coming soon", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("Tidal", color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold, fontSize = 12.dynamicSp()) }

                Box(
                    modifier = Modifier.clip(CircleShape).background(Color(0xFFFEAA2D).copy(alpha = 0.2f))
                    .clickable {
                        android.widget.Toast.makeText(context, "Deezer integration coming soon", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("Deezer", color = Color(0xFFFEAA2D).copy(alpha = 0.5f), fontWeight = FontWeight.Bold, fontSize = 12.dynamicSp()) }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = Color.Transparent,
            contentColor = Color(0xFFFF5449),
            edgePadding = 24.dp,
            divider = {},
            indicator = { tabPositions ->
                if (pagerState.currentPage < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[pagerState.currentPage]),
                        color = Color(0xFFFF5449),
                        height = 3.dp
                    )
                }
            }
        ) {
            tabs.forEachIndexed { index, title ->
                val isSelected = pagerState.currentPage == index
                Tab(
                    selected = isSelected,
                    onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },
                    text = { 
                        Text(
                            title, 
                            color = Color(0xFFFF5449),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 15.dynamicSp()
                        ) 
                    }
                )
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            when (page) {
                0 -> SongsList(tracks, spotifyTracks, isSpotifyDataLoading) { trackToAdd = it }
                1 -> {
                    if (selectedAlbum != null) {
                        AlbumDetailScreen(selectedAlbum!!, tracks, libraryViewModel, onBack = { selectedAlbum = null }, onTrackAddClick = { trackToAdd = it })
                    } else {
                        AlbumsGrid(albums) { selectedAlbum = it }
                    }
                }
                2 -> {
                    if (selectedArtist != null) {
                        ArtistDetailScreen(selectedArtist!!, albums, tracks, libraryViewModel, onBack = { selectedArtist = null }, onTrackAddClick = { trackToAdd = it })
                    } else {
                        ArtistsList(artists, albums) { selectedArtist = it }
                    }
                }
                3 -> PlaylistsScreen(libraryViewModel, isSpotifyConnected, isTidalConnected, isDeezerConnected, spotifyPlaylists, isSpotifyDataLoading)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongsList(
    localTracks: List<LibraryTrack>,
    spotifyTracks: List<LibraryTrack> = emptyList(),
    isSpotifyLoading: Boolean = false,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()

    LazyColumn(contentPadding = PaddingValues(bottom = 80.dp)) {
        // ── Spotify Liked Songs ──────────────────────────────────────────────
        if (isSpotifyLoading && spotifyTracks.isEmpty()) {
            item(key = "spotify_loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF1DB954),
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Loading Spotify library…", color = Color(0xFF1DB954), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (isSpotifyConnected && spotifyTracks.isEmpty() && !isSpotifyLoading) {
            // Connected, finished loading, but nothing came back — show retry
            item(key = "spotify_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎵", fontSize = 36.dynamicSp())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Couldn’t load your Spotify library",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Check your connection or tap Retry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.LightGray
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val token = StreamingAuthState.spotifyAccessToken.value
                            if (token.isNotEmpty()) {
                                coroutineScope.launch {
                                    SpotifyRepository.loadLibrary(context, token)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954))
                    ) {
                        Text("Retry", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (spotifyTracks.isNotEmpty()) {
            item(key = "header_spotify") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("S", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 11.dynamicSp())
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Liked Songs · Spotify",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF1DB954),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            items(spotifyTracks, key = { "sp_${it.id}" }) { track ->
                SpotifyTrackRow(track, context, onTrackAddClick)
            }
        }

        // ── Local Songs ──────────────────────────────────────────────────────
        if (spotifyTracks.isNotEmpty() && localTracks.isNotEmpty()) {
            item(key = "header_local") {
                Text(
                    "On This Device",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.Gray,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
                )
            }
        }
        items(localTracks, key = { it.id }) { track ->
            Row(
                modifier = Modifier
                    .animateItemPlacement()
                    .fillMaxWidth()
                    .clickable {
                        val queue = localTracks.dropWhile { it.id != track.id }
                        LocalMediaController.playUris(context, queue.map { it.uri })
                    }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2D2D2D)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.LightGray)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onTrackAddClick(track) }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SpotifyTrackRow(
    track: LibraryTrack,
    context: android.content.Context,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val albumArtUrl = remember(track.albumId) { SpotifyRepository.albumArtCache[track.albumId] }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val uri = track.uri
                try {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                } catch (e: Exception) {
                    val trackId = uri.toString().removePrefix("spotify:track:")
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://open.spotify.com/track/$trackId")
                        )
                    )
                }
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A2A1A)),
            contentAlignment = Alignment.Center
        ) {
            if (albumArtUrl != null) {
                AsyncImage(
                    model = albumArtUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF1DB954))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1DB954), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { onTrackAddClick(track) }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = Color.White)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumsGrid(albums: List<LibraryAlbum>, onAlbumClick: (LibraryAlbum) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        items(albums, key = { it.id }) { album ->
            val interactionSource = remember { MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .animateItemPlacement()
                    .pressScale(interactionSource)
                    .clickable(interactionSource = interactionSource, indication = LocalIndication.current) { onAlbumClick(album) }
            ) {
                AsyncImage(
                    model = album.albumArtUri,
                    contentDescription = album.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF2D2D2D))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = album.album, 
                    style = MaterialTheme.typography.bodyMedium, 
                    fontWeight = FontWeight.Bold, 
                    color = Color.White,
                    maxLines = 1, 
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.artist, 
                    style = MaterialTheme.typography.bodySmall, 
                    color = Color.LightGray, 
                    maxLines = 1, 
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistsList(artists: List<LibraryArtist>, allAlbums: List<LibraryAlbum>, onArtistClick: (LibraryArtist) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 80.dp)) {
        items(artists, key = { it.id }) { artist ->
            Row(
                modifier = Modifier.animateItemPlacement().fillMaxWidth().clickable { onArtistClick(artist) }.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val artistImageUri = remember(artist.artist) {
                    allAlbums.firstOrNull { it.artist == artist.artist }?.albumArtUri
                }
                if (artistImageUri != null) {
                    AsyncImage(
                        model = artistImageUri,
                        contentDescription = artist.artist,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF2D2D2D))
                    )
                } else {
                    Box(
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF2D2D2D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.LightGray)
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(artist.artist, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${artist.albumCount} Albums • ${artist.trackCount} Tracks", style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(
    libraryViewModel: LibraryViewModel,
    isSpotifyConnected: Boolean,
    isTidalConnected: Boolean,
    isDeezerConnected: Boolean,
    spotifyPlaylists: List<SpotifyPlaylist> = emptyList(),
    isSpotifyLoading: Boolean = false
) {
    val playlists by libraryViewModel.playlists.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var selectedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    val context = LocalContext.current

    if (selectedPlaylist != null) {
        PlaylistDetailScreen(
            playlist = selectedPlaylist!!,
            libraryViewModel = libraryViewModel,
            onBack = { selectedPlaylist = null }
        )
        return
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist Name") },
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        libraryViewModel.createPlaylist(newPlaylistName)
                        showCreateDialog = false
                        newPlaylistName = ""
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (playlists.isEmpty() && !isSpotifyConnected && !isTidalConnected) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(80.dp), tint = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Text("No Playlists Yet", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Tap the + button to create your first locally hosted Playlist.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { showCreateDialog = true }) {
                    Text("Create Playlist")
                }
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isSpotifyConnected) {
                    if (isSpotifyLoading && spotifyPlaylists.isEmpty()) {
                        item(key = "sp_loading") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = Color(0xFF1DB954), modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Loading Spotify playlists…", color = Color(0xFF1DB954), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        items(spotifyPlaylists, key = { "sppl_${it.id}" }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                                    .clickable {
                                        val uri = android.net.Uri.parse("spotify:playlist:${playlist.id}")
                                        try {
                                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                                        } catch (e: Exception) {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse("https://open.spotify.com/playlist/${playlist.id}")
                                                )
                                            )
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1DB954).copy(0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (playlist.coverUrl != null) {
                                        AsyncImage(
                                            model = playlist.coverUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color(0xFF1DB954))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Spotify · ${playlist.trackCount} songs", style = MaterialTheme.typography.bodySmall, color = Color(0xFF1DB954))
                                }
                            }
                        }
                    }
                }
                
                if (isTidalConnected) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("tidal://"))
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Tidal app not installed", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(48.dp).background(Color.White.copy(0.2f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("My Mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Tidal", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                            }
                        }
                    }
                }

                if (isDeezerConnected) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("deezer://"))
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Deezer app not installed", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(48.dp).background(Color(0xFFFEAA2D).copy(0.2f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color(0xFFFEAA2D))
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Flow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Deezer", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFEAA2D).copy(0.7f))
                            }
                        }
                    }
                }

                items(playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .animateItemPlacement()
                            .fillMaxWidth()
                            .clickable { selectedPlaylist = playlist }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).background(Color(0xFF2D2D2D), RoundedCornerShape(8.dp)), 
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color.LightGray)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        var showPlaylistMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showPlaylistMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = Color.White)
                            }
                            DropdownMenu(expanded = showPlaylistMenu, onDismissRequest = { showPlaylistMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Delete Playlist") },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                    onClick = {
                                        showPlaylistMenu = false
                                        libraryViewModel.deletePlaylist(playlist)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(32.dp),
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Playlist")
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity,
    libraryViewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tracksFlow = remember(playlist.id) { libraryViewModel.getTracksForPlaylist(playlist.id) }
    val tracks by tracksFlow.collectAsState(initial = emptyList())
    
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { 
                libraryViewModel.deletePlaylist(playlist)
                onBack() 
            }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete Playlist", tint = MaterialTheme.colorScheme.error)
            }
        }
        
        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Playlist is empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Button(
                onClick = {
                    val uris = tracks.map { Uri.parse(it.trackUri) }
                    LocalMediaController.playUris(context, uris)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play All", fontWeight = FontWeight.Bold)
            }
            
            LazyColumn(contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp)) {
                items(tracks, key = { it.id }) { track ->
                    Row(
                        modifier = Modifier
                            .animateItemPlacement()
                            .fillMaxWidth()
                            .clickable {
                                val queue = tracks.dropWhile { it.id != track.id }
                                LocalMediaController.playUris(context, queue.map { Uri.parse(it.trackUri) })
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.trackTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.trackArtist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { libraryViewModel.deleteTrackFromPlaylist(track) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove Track", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumDetailScreen(
    album: LibraryAlbum,
    allTracks: List<LibraryTrack>,
    libraryViewModel: LibraryViewModel,
    onBack: () -> Unit,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val albumTracks = remember(album.id) { allTracks.filter { it.albumId == album.id } }
    
    BackHandler(onBack = { onBack() })

    Box(modifier = Modifier.fillMaxSize()) {
        // Massive Apple Music Ambient Background Blur.
        // PERF: decode a tiny (64x64) bitmap for the blur source instead of the full-res art —
        // blur cost scales with pixel count, and blurring a small bitmap scaled up by the GPU
        // looks identical once blurred this heavily, at a fraction of the frame cost.
        val blurSourceRequest = remember(album.albumArtUri) {
            ImageRequest.Builder(context)
                .data(album.albumArtUri)
                .size(64, 64)
                .build()
        }
        AsyncImage(
            model = blurSourceRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
                .blur(radius = 64.dp)
                .background(Color.Black.copy(alpha = 0.5f)) // Darken overlay
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = album.albumArtUri,
                        contentDescription = album.album,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = album.album,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Text(
                        text = "${album.artist} • ${album.trackCount} Songs",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Button(
                            onClick = {
                                val uris = albumTracks.map { Uri.parse(it.uri.toString()) }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val uris = albumTracks.shuffled().map { Uri.parse(it.uri.toString()) }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shuffle", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            itemsIndexed(albumTracks, key = { _, track -> track.id }) { index, track ->
                Row(
                    modifier = Modifier
                        .animateItemPlacement()
                        .fillMaxWidth()
                        .clickable {
                            val queue = albumTracks.dropWhile { it.id != track.id }
                            LocalMediaController.playUris(context, queue.map { Uri.parse(it.uri.toString()) })
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val minutes = (track.durationMs / 1000) / 60
                    val seconds = (track.durationMs / 1000) % 60
                    Text(
                        text = String.format("%d:%02d", minutes, seconds),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { onTrackAddClick(track) }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArtistDetailScreen(
    artist: LibraryArtist,
    allAlbums: List<LibraryAlbum>,
    allTracks: List<LibraryTrack>,
    libraryViewModel: LibraryViewModel,
    onBack: () -> Unit,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val artistTracks = remember(artist.id) { allTracks.filter { it.artist == artist.artist } }
    val artistImageUri = remember(artist.id) {
        allAlbums.firstOrNull { it.artist == artist.artist }?.albumArtUri
    }

    BackHandler(onBack = { onBack() })

    Box(modifier = Modifier.fillMaxSize()) {
        // Massive Apple Music Ambient Background Blur.
        // PERF: see AlbumDetailScreen — decode a tiny bitmap for the blur source.
        if (artistImageUri != null) {
            val blurSourceRequest = remember(artistImageUri) {
                ImageRequest.Builder(context)
                    .data(artistImageUri)
                    .size(64, 64)
                    .build()
            }
            AsyncImage(
                model = blurSourceRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .blur(radius = 64.dp)
                    .background(Color.Black.copy(alpha = 0.5f)) // Darken overlay
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (artistImageUri != null) {
                        AsyncImage(
                            model = artistImageUri,
                            contentDescription = artist.artist,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(180.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(180.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(64.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = artist.artist,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Text(
                        text = "${artist.albumCount} Albums • ${artist.trackCount} Songs",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Button(
                            onClick = {
                                val uris = artistTracks.map { Uri.parse(it.uri.toString()) }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val uris = artistTracks.shuffled().map { Uri.parse(it.uri.toString()) }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shuffle", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            itemsIndexed(artistTracks, key = { _, track -> track.id }) { index, track ->
                Row(
                    modifier = Modifier
                        .animateItemPlacement()
                        .fillMaxWidth()
                        .clickable {
                            val queue = artistTracks.dropWhile { it.id != track.id }
                            LocalMediaController.playUris(context, queue.map { Uri.parse(it.uri.toString()) })
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val minutes = (track.durationMs / 1000) / 60
                    val seconds = (track.durationMs / 1000) % 60
                    Text(
                        text = String.format("%d:%02d", minutes, seconds),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { onTrackAddClick(track) }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                    }
                }
            }
        }
    }
}

package com.geofelixprimesolution.eqking.ui.library

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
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
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.streaming.TidalRepository
import com.geofelixprimesolution.eqking.ui.streaming.TidalClientIdDialog
import com.geofelixprimesolution.eqking.ui.theme.pressScale

private fun android.content.Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    paddingValues: PaddingValues
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasPermission = isGranted
        permissionRequestedOnce = true
    }

    if (!hasPermission) {
        val permanentlyDenied = permissionRequestedOnce && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, requiredPermission)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text("Storage Permission Required", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    if (permanentlyDenied) "Audio library access was denied. Enable Music & Audio permission in App Settings."
                    else "Eqking needs access to your local music library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        if (permanentlyDenied) {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        } else {
                            permissionLauncher.launch(requiredPermission)
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (permanentlyDenied) "Open App Settings" else "Grant Permission")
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

    // Spotify & TIDAL state from repository singletons
    val spotifyTracks by SpotifyRepository.tracks.collectAsState()
    val spotifyPlaylists by SpotifyRepository.playlists.collectAsState()
    val isSpotifyDataLoading by SpotifyRepository.isLoading.collectAsState()
    val tidalTracks by TidalRepository.tracks.collectAsState()
    val isTidalDataLoading by TidalRepository.isLoading.collectAsState()
    var showTidalSetupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val (loadedTracks, loadedAlbums, loadedArtists) = withContext(Dispatchers.IO) {
            val t = repository.getTracks()
            Triple(t, repository.getAlbums(t), repository.getArtists(t))
        }
        tracks = loadedTracks
        albums = loadedAlbums
        artists = loadedArtists
        isLoading = false
    }

    // Auto-load Spotify library when the user connects (or reconnects)
    LaunchedEffect(isSpotifyConnected) {
        if (isSpotifyConnected) {
            val token = StreamingAuthState.spotifyAccessToken.value
            if (token.isEmpty()) {
                StreamingAuthState.setSpotifyConnected(context, false)
            } else if (SpotifyRepository.tracks.value.isEmpty() && SpotifyRepository.playlists.value.isEmpty() && !SpotifyRepository.isLoading.value) {
                SpotifyRepository.loadLibrary(context, token)
            }
        }
    }

    // Auto-load TIDAL library when connected
    LaunchedEffect(isTidalConnected) {
        if (isTidalConnected && TidalRepository.tracks.value.isEmpty() && !TidalRepository.isLoading.value) {
            TidalRepository.loadLibrary(context)
        }
    }

    if (showTidalSetupDialog) {
        TidalClientIdDialog(
            context = context,
            onDismiss = { showTidalSetupDialog = false },
            onSavedAndConnect = {
                TidalManager.createAuthorizationUri(context)?.let { uri ->
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                }
            }
        )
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
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(playlists, key = { it.id }, contentType = { "playlist_dialog_row" }) { playlist ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        libraryViewModel.addTrackToPlaylist(playlist.id, activeTrack)
                                        trackToAdd = null
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(paddingValues),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 840.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "My Library",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Streaming Integration Chips — wraps cleanly on 360dp / 1.3x font scale with 48dp touch targets
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { role = Role.Button }
                            .clickable {
                                if (!isSpotifyConnected) {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        SpotifyManager.getAuthorizationUrl(context).toUri()
                                    )
                                    context.startActivity(intent)
                                } else {
                                    StreamingAuthState.setSpotifyConnected(context, false)
                                    StreamingAuthState.clearSpotifyToken(context)
                                    SpotifyRepository.clear()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isSpotifyConnected) Color(0xFF1DB954)
                                    else Color(0xFF1DB954).copy(alpha = 0.2f)
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (isSpotifyConnected) "Spotify ✓" else "Spotify",
                                color = if (isSpotifyConnected) Color.Black else Color(0xFF1DB954),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.dynamicSp(),
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { role = Role.Button }
                            .clickable {
                                if (!isTidalConnected) {
                                    val authUri = TidalManager.createAuthorizationUri(context)
                                    if (authUri != null) {
                                        context.startActivity(
                                            android.content.Intent(android.content.Intent.ACTION_VIEW, authUri)
                                        )
                                    } else {
                                        showTidalSetupDialog = true
                                    }
                                } else {
                                    coroutineScope.launch { TidalRepository.disconnect(context) }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isTidalConnected) Color(0xFF00E5FF)
                                    else Color(0xFF00E5FF).copy(alpha = 0.16f)
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (isTidalConnected) "TIDAL ✓" else "TIDAL",
                                color = if (isTidalConnected) Color.Black else Color(0xFF00E5FF),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.dynamicSp(),
                                maxLines = 1
                            )
                        }
                    }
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
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { page ->
                when (page) {
                    0 -> SongsList(tracks, spotifyTracks, isSpotifyDataLoading, tidalTracks, isTidalDataLoading) { trackToAdd = it }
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongsList(
    localTracks: List<LibraryTrack>,
    spotifyTracks: List<LibraryTrack> = emptyList(),
    isSpotifyLoading: Boolean = false,
    tidalTracks: List<LibraryTrack> = emptyList(),
    isTidalLoading: Boolean = false,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val isTidalConnected by StreamingAuthState.isTidalConnected.collectAsState()

    LazyColumn(contentPadding = PaddingValues(bottom = 80.dp)) {
        // ── Spotify Liked Songs ──────────────────────────────────────────────
        if (isSpotifyLoading && spotifyTracks.isEmpty()) {
            item(key = "spotify_loading", contentType = "loading_row") {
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
            item(key = "spotify_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = Color(0xFF1DB954),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Couldn’t load your Spotify library",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Check your connection or tap Retry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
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
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954))
                    ) {
                        Text("Retry", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (spotifyTracks.isNotEmpty()) {
            item(key = "header_spotify", contentType = "section_header") {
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
            items(spotifyTracks, key = { "sp_${it.uri}" }, contentType = { "spotify_track" }) { track ->
                SpotifyTrackRow(track, spotifyTracks, context, onTrackAddClick)
            }
        }

        // ── TIDAL Collection Tracks (Native In-App Media3 Streaming) ─────────
        if (isTidalLoading && tidalTracks.isEmpty()) {
            item(key = "tidal_loading", contentType = "loading_row") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF00E5FF),
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Loading TIDAL collection…", color = Color(0xFF00E5FF), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (isTidalConnected && tidalTracks.isNotEmpty()) {
            item(key = "header_tidal", contentType = "section_header") {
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
                            .background(Color(0xFF00E5FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("T", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 11.dynamicSp())
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "My Collection · TIDAL HiFi",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF00E5FF),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            items(tidalTracks, key = { "td_${it.uri}" }, contentType = { "tidal_track" }) { track ->
                val artUrl = remember(track.albumId) { TidalRepository.albumArtCache[track.albumId] }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { TidalRepository.playTrackInApp(context, track, tidalTracks) }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF102830)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artUrl != null) {
                            AsyncImage(
                                model = artUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF00E5FF))
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF00E5FF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream in Eqking", tint = Color(0xFF00E5FF))
                }
            }
        }

        // ── Local Songs ──────────────────────────────────────────────────────
        if ((spotifyTracks.isNotEmpty() || tidalTracks.isNotEmpty()) && localTracks.isNotEmpty()) {
            item(key = "header_local", contentType = "section_header") {
                Text(
                    "On This Device",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.Gray,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
                )
            }
        }
        items(localTracks, key = { it.id }, contentType = { "local_track" }) { track ->
            Row(
                modifier = Modifier
                    .animateItem()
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
    queue: List<LibraryTrack>,
    context: android.content.Context,
    onTrackAddClick: (LibraryTrack) -> Unit
) {
    val albumArtUrl = remember(track.albumId) { SpotifyRepository.albumArtCache[track.albumId] }
    val coroutineScope = rememberCoroutineScope()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                coroutineScope.launch {
                    SpotifyRepository.playTrackInApp(context, track, queue)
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
        columns = GridCells.Adaptive(minSize = 156.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        items(albums, key = { it.id }, contentType = { "album_card" }) { album ->
            val interactionSource = remember { MutableInteractionSource() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .animateItem()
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
        items(artists, key = { it.id }, contentType = { "artist_row" }) { artist ->
            Row(
                modifier = Modifier.animateItem().fillMaxWidth().clickable { onArtistClick(artist) }.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val artistImageUri = remember(artist.artist, allAlbums) {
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
                    Text("${artist.albumCount} Albums • ${artist.trackCount} Tracks", style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    var selectedSpotifyPlaylist by remember { mutableStateOf<SpotifyPlaylist?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (selectedPlaylist != null) {
        PlaylistDetailScreen(
            playlist = selectedPlaylist!!,
            libraryViewModel = libraryViewModel,
            onBack = { selectedPlaylist = null }
        )
        return
    }

    if (selectedSpotifyPlaylist != null) {
        SpotifyLibraryPlaylistDetailScreen(
            playlist = selectedSpotifyPlaylist!!,
            onBack = {
                SpotifyRepository.closePlaylist()
                selectedSpotifyPlaylist = null
            }
        )
        return
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        singleLine = true,
                        label = { Text("Playlist Name") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(80.dp), tint = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Text("No Playlists Yet", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Tap the + button to create your first locally hosted Playlist.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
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
                        item(key = "sp_loading", contentType = "loading_row") {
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
                        items(spotifyPlaylists, key = { "sppl_${it.id}" }, contentType = { "spotify_playlist" }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                                    .clickable {
                                        selectedSpotifyPlaylist = playlist
                                        scope.launch {
                                            SpotifyRepository.openPlaylist(context, playlist)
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
                                    Text("Spotify · ${playlist.trackCount} songs • Tap to browse", style = MaterialTheme.typography.bodySmall, color = Color(0xFF1DB954), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                
                if (isTidalConnected) {
                    item(key = "tidal_mix", contentType = "tidal_playlist") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, "tidal://".toUri())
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
                                Text("My Mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Tidal", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                            }
                        }
                    }
                }

                if (isDeezerConnected) {
                    item(key = "deezer_flow", contentType = "deezer_playlist") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, "deezer://".toUri())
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
                                Text("Flow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Deezer", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFEAA2D).copy(0.7f))
                            }
                        }
                    }
                }

                items(playlists, key = { it.id }, contentType = { "local_playlist" }) { playlist ->
                    Row(
                        modifier = Modifier
                            .animateItem()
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

    val playlistBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = playlistBackState,
        onBackCompleted = onBack
    )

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
                    val uris = tracks.map { it.trackUri.toUri() }
                    LocalMediaController.playUris(context, uris)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play All", fontWeight = FontWeight.Bold)
            }
            
            LazyColumn(contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp)) {
                items(tracks, key = { it.id }, contentType = { "playlist_track" }) { track ->
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clickable {
                                val queue = tracks.dropWhile { it.id != track.id }
                                LocalMediaController.playUris(context, queue.map { it.trackUri.toUri() })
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
    val albumTracks = remember(album.id, allTracks) { allTracks.filter { it.albumId == album.id } }
    
    val albumBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = albumBackState,
        onBackCompleted = onBack
    )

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
            item(key = "album_header", contentType = "album_header") {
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
                                val uris = albumTracks.map { it.uri }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                val uris = albumTracks.shuffled().map { it.uri }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shuffle", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            itemsIndexed(albumTracks, key = { _, track -> track.id }, contentType = { _, _ -> "album_track" }) { index, track ->
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clickable {
                            val queue = albumTracks.dropWhile { it.id != track.id }
                            LocalMediaController.playUris(context, queue.map { it.uri })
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
                    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.get(0) ?: java.util.Locale.US
                    Text(
                        text = String.format(locale, "%d:%02d", minutes, seconds),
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
    val artistTracks = remember(artist.id, allTracks) { allTracks.filter { it.artist == artist.artist } }
    val artistImageUri = remember(artist.id, allAlbums) {
        allAlbums.firstOrNull { it.artist == artist.artist }?.albumArtUri
    }

    val artistBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = artistBackState,
        onBackCompleted = onBack
    )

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
            item(key = "artist_header", contentType = "artist_header") {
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
                                val uris = artistTracks.map { it.uri }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                val uris = artistTracks.shuffled().map { it.uri }
                                LocalMediaController.playUris(context, uris)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shuffle", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            itemsIndexed(artistTracks, key = { _, track -> track.id }, contentType = { _, _ -> "artist_track" }) { index, track ->
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clickable {
                            val queue = artistTracks.dropWhile { it.id != track.id }
                            LocalMediaController.playUris(context, queue.map { it.uri })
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
                    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.get(0) ?: java.util.Locale.US
                    Text(
                        text = String.format(locale, "%d:%02d", minutes, seconds),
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

@Composable
private fun SpotifyLibraryPlaylistDetailScreen(
    playlist: SpotifyPlaylist,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spotifyGreen = Color(0xFF1DB954)
    val playlistTracks by SpotifyRepository.playlistTracks.collectAsState()
    val isLoading by SpotifyRepository.isPlaylistLoading.collectAsState()
    val hasMore by SpotifyRepository.hasMorePlaylistTracks.collectAsState()
    val isLoadingMore by SpotifyRepository.isLoadingMorePlaylistTracks.collectAsState()
    val notice by SpotifyRepository.playbackNotice.collectAsState()
    val error by SpotifyRepository.errorMessage.collectAsState()

    val backState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = true,
        onBackCompleted = onBack
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(spotifyGreen.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                if (!playlist.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = spotifyGreen)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Spotify · ${playlist.trackCount} songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = spotifyGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = { scope.launch { SpotifyRepository.playPlaylistInApp(context, playlist) } },
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = spotifyGreen),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        val bannerText = notice ?: error
        if (!bannerText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = spotifyGreen.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading) {
                item(key = "sp_lib_pl_loading", contentType = "loading") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = spotifyGreen, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Loading Spotify playlist…", color = spotifyGreen)
                    }
                }
            } else if (playlistTracks.isEmpty()) {
                item(key = "sp_lib_pl_empty", contentType = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "No tracks available to display in-app for this playlist.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = { SpotifyRepository.openExternalUri(context, "spotify:playlist:${playlist.id}") },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Open in Spotify", color = spotifyGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                items(playlistTracks, key = { "sp_lib_plt_${it.uri}" }, contentType = { "spotify_track" }) { track ->
                    SpotifyTrackRow(
                        track = track,
                        queue = playlistTracks,
                        context = context,
                        onTrackAddClick = {}
                    )
                }
                if (hasMore) {
                    item(key = "sp_lib_pl_more", contentType = "load_more") {
                        OutlinedButton(
                            onClick = { scope.launch { SpotifyRepository.loadMorePlaylistTracks(context) } },
                            enabled = !isLoadingMore,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (isLoadingMore) "Loading more tracks…" else "Load More Tracks",
                                color = spotifyGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

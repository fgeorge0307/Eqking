package com.geofelixprimesolution.eqking.ui.streaming

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.geofelixprimesolution.eqking.audio.LibraryTrack
import com.geofelixprimesolution.eqking.streaming.SpotifyConnectDevice
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.SpotifyRepository
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.streaming.TidalPlayerController
import com.geofelixprimesolution.eqking.streaming.TidalRepository
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1DB954)
private val TidalCyanDark = Color(0xFF00E5FF)
private val TidalCyanLight = Color(0xFF007799)

// ═════════════════════════════════════════════════════════════════════════════
// API CLIENT ID CONFIGURATION DIALOGS (TIDAL & SPOTIFY)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun TidalClientIdDialog(
    context: Context,
    onDismiss: () -> Unit,
    onSavedAndConnect: (() -> Unit)? = null
) {
    val existing by StreamingAuthState.customTidalClientId.collectAsState()
    var input by remember(existing) { mutableStateOf(existing.ifBlank { TidalManager.resolvedClientId() }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("TIDAL Developer Client ID", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "TIDAL native in-app streaming uses the official TIDAL Android SDK (OAuth 2.1 + Media3). Create an app at developer.tidal.com with Redirect URI:",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = TidalManager.REDIRECT_URI,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Client ID") },
                    placeholder = { Text("Paste TIDAL Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Scopes: user.read, collection.read, playlists.read, playback, search.read",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = input.trim()
                    StreamingAuthState.setCustomTidalClientId(context, trimmed)
                    onDismiss()
                    if (trimmed.isNotBlank()) {
                        onSavedAndConnect?.invoke()
                    }
                }
            ) {
                Text(if (onSavedAndConnect != null && input.isNotBlank()) "Save & Sign In" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SpotifyClientIdDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    val existing by StreamingAuthState.customSpotifyClientId.collectAsState()
    val existingRedirect by StreamingAuthState.customSpotifyRedirectUri.collectAsState()
    var input by remember(existing) { mutableStateOf(existing) }
    var redirectInput by remember(existingRedirect) { mutableStateOf(existingRedirect) }
    val activeRedirect = redirectInput.ifBlank { SpotifyManager.REDIRECT_URI }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Spotify Client ID", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Optional: Enter your own Spotify Developer Client ID (from developer.spotify.com) to bypass Spotify's Development Mode 5-user limit. Add this Redirect URI in your Spotify Dashboard app settings:",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Redirect URI: $activeRedirect",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Spotify Redirect URI", activeRedirect))
                                Toast.makeText(context, "Redirect URI copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Copy Redirect URI",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Spotify Client ID (optional)") },
                    placeholder = { Text("Default Eqking Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = redirectInput,
                    onValueChange = { redirectInput = it },
                    label = { Text("Redirect URI override (optional)") },
                    placeholder = { Text(SpotifyManager.REDIRECT_URI) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = redirectInput.isBlank() || redirectInput == SpotifyManager.REDIRECT_URI,
                        onClick = { redirectInput = "" },
                        label = { Text("HTTPS (2026)", fontSize = 11.dynamicSp()) }
                    )
                    FilterChip(
                        selected = redirectInput == SpotifyManager.LEGACY_REDIRECT_URI,
                        onClick = { redirectInput = SpotifyManager.LEGACY_REDIRECT_URI },
                        label = { Text("Legacy eqking://", fontSize = 11.dynamicSp()) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    StreamingAuthState.setCustomSpotifyClientId(context, input.trim())
                    StreamingAuthState.setCustomSpotifyRedirectUri(context, redirectInput.trim())
                    Toast.makeText(
                        context,
                        if (input.isBlank()) "Saved Spotify settings (default Client ID)" else "Custom Spotify settings saved",
                        Toast.LENGTH_SHORT
                    ).show()
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// SPOTIFY STREAMING HUB (IN-APP CONNECT PLAYBACK + PLAYLISTS + SEARCH)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun SpotifyStreamingHubView(
    context: Context,
    onBase: Color,
    onOpenSpotifyApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val userDisplayName by SpotifyRepository.userDisplayName.collectAsState()
    val isLoading by SpotifyRepository.isLoading.collectAsState()
    val isLoadingMore by SpotifyRepository.isLoadingMore.collectAsState()
    val isLoadingMorePlaylists by SpotifyRepository.isLoadingMorePlaylists.collectAsState()
    val isPlaylistLoading by SpotifyRepository.isPlaylistLoading.collectAsState()
    val isLoadingMorePlaylistTracks by SpotifyRepository.isLoadingMorePlaylistTracks.collectAsState()
    val isSearching by SpotifyRepository.isSearching.collectAsState()
    val hasMoreTracks by SpotifyRepository.hasMoreTracks.collectAsState()
    val hasMorePlaylists by SpotifyRepository.hasMorePlaylists.collectAsState()
    val hasMorePlaylistTracks by SpotifyRepository.hasMorePlaylistTracks.collectAsState()
    val tracks by SpotifyRepository.tracks.collectAsState()
    val playlists by SpotifyRepository.playlists.collectAsState()
    val activePlaylist by SpotifyRepository.activePlaylist.collectAsState()
    val playlistTracks by SpotifyRepository.playlistTracks.collectAsState()
    val searchResults by SpotifyRepository.searchResults.collectAsState()
    val devices by SpotifyRepository.devices.collectAsState()
    val selectedDeviceId by SpotifyRepository.selectedDeviceId.collectAsState()
    val errorMessage by SpotifyRepository.errorMessage.collectAsState()
    val playbackNotice by SpotifyRepository.playbackNotice.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showDevicePicker by remember { mutableStateOf(false) }
    var showClientIdDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isConnected) {
        if (isConnected && tracks.isEmpty() && playlists.isEmpty() && !isLoading) {
            SpotifyRepository.loadLibrary(context)
        }
    }

    LaunchedEffect(searchQuery, isConnected) {
        if (!isConnected) return@LaunchedEffect
        if (searchQuery.isBlank()) {
            SpotifyRepository.search(context, "")
        } else {
            delay(350)
            SpotifyRepository.search(context, searchQuery)
        }
    }

    if (showClientIdDialog) {
        SpotifyClientIdDialog(context = context, onDismiss = { showClientIdDialog = false })
    }

    if (showDevicePicker) {
        SpotifyConnectDeviceDialog(
            devices = devices,
            selectedDeviceId = selectedDeviceId,
            onRefresh = { scope.launch { SpotifyRepository.refreshDevices(context) } },
            onSelect = { deviceId ->
                SpotifyRepository.selectDevice(deviceId)
                showDevicePicker = false
            },
            onOpenSpotify = {
                showDevicePicker = false
                onOpenSpotifyApp()
            },
            onDismiss = { showDevicePicker = false }
        )
    }

    val spotifyBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = spotifyBackState,
        isBackEnabled = activePlaylist != null,
        onBackCompleted = { SpotifyRepository.closePlaylist() }
    )

    val activeDevice = remember(devices, selectedDeviceId) {
        devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull { it.isActive }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ── Header Row ───────────────────────────────────────────────────────
        item(key = "sp_header", contentType = "streaming_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("S", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 12.dynamicSp())
                    }
                    Column {
                        Text(
                            text = if (isConnected) "Spotify Connect" else "Connect Spotify",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = onBase
                        )
                        Text(
                            text = if (isConnected) {
                                when {
                                    activeDevice != null && !userDisplayName.isNullOrBlank() ->
                                        "$userDisplayName • ${activeDevice.name}"
                                    activeDevice != null -> "Output: ${activeDevice.name}"
                                    !userDisplayName.isNullOrBlank() -> "$userDisplayName • In-app library"
                                    else -> "In-app library & Connect control"
                                }
                            } else {
                                "Stream & control with Eqking 8-band EQ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConnected) SpotifyGreen else onBase.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isConnected) {
                        IconButton(
                            onClick = {
                                scope.launch { SpotifyRepository.refreshDevices(context) }
                                showDevicePicker = true
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Devices, contentDescription = "Spotify Connect Devices", tint = SpotifyGreen)
                        }
                    } else {
                        IconButton(
                            onClick = { showClientIdDialog = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = "Custom Spotify Client ID", tint = onBase.copy(alpha = 0.7f))
                        }
                    }
                    Button(
                        onClick = {
                            if (!isConnected) {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, SpotifyManager.getAuthorizationUrl(context).toUri())
                                )
                            } else {
                                StreamingAuthState.setSpotifyConnected(context, false)
                                StreamingAuthState.clearSpotifyToken(context)
                                SpotifyRepository.clear()
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isConnected) onBase.copy(alpha = 0.12f) else SpotifyGreen
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isConnected) "Disconnect" else "Sign In",
                            color = if (isConnected) onBase else Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.dynamicSp(),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // ── Actionable Error / Notice Banner ─────────────────────────────────
        val activeNotice = playbackNotice ?: errorMessage
        if (!activeNotice.isNullOrBlank()) {
            item(key = "sp_notice", contentType = "notice_banner") {
                StreamingNoticeBanner(
                    message = activeNotice,
                    accentColor = SpotifyGreen,
                    onBase = onBase,
                    actionLabel = if (activeNotice.contains("No active Spotify", ignoreCase = true)) "Open Spotify" else null,
                    onAction = onOpenSpotifyApp,
                    onDismiss = { SpotifyRepository.clearNotices() }
                )
            }
        }

        if (!isConnected) {
            item(key = "sp_disconnected_info", contentType = "info_card") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = onBase.copy(alpha = 0.05f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Browse Liked Songs, Playlists & Search inside Eqking",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBase
                        )
                        Text(
                            "Spotify Premium accounts play directly via Spotify Connect without leaving Eqking while your 8-band EQ stays active in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onBase.copy(alpha = 0.65f)
                        )
                    }
                }
            }
            return@LazyColumn
        }

        // ── In-App Spotify Search Bar ────────────────────────────────────────
        item(key = "sp_search", contentType = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Spotify tracks…", fontSize = 13.dynamicSp()) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = SpotifyGreen) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = onBase.copy(alpha = 0.6f))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ── Search Results Mode ──────────────────────────────────────────────
        if (searchQuery.isNotBlank()) {
            if (isSearching) {
                item(key = "sp_searching", contentType = "loading_row") {
                    StreamingLoadingRow("Searching Spotify…", SpotifyGreen)
                }
            } else if (searchResults.isEmpty()) {
                item(key = "sp_search_empty", contentType = "empty_text") {
                    Text(
                        "No Spotify tracks matched \"$searchQuery\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = onBase.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(searchResults, key = { "sp_sr_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = SpotifyRepository.albumArtCache[track.albumId],
                        accentColor = SpotifyGreen,
                        onBase = onBase,
                        onClick = {
                            scope.launch {
                                SpotifyRepository.playTrackInApp(context, track, searchResults)
                            }
                        }
                    )
                }
            }
            return@LazyColumn
        }

        // ── Playlist Drill-Down Mode ─────────────────────────────────────────
        val openedPlaylist = activePlaylist
        if (openedPlaylist != null) {
            item(key = "sp_pl_header", contentType = "playlist_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = { SpotifyRepository.closePlaylist() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onBase)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                openedPlaylist.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = onBase,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${openedPlaylist.trackCount} songs · Spotify Playlist",
                                style = MaterialTheme.typography.labelSmall,
                                color = SpotifyGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = { scope.launch { SpotifyRepository.playPlaylistInApp(context, openedPlaylist) } },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.dynamicSp())
                    }
                }
            }
            if (isPlaylistLoading) {
                item(key = "sp_pl_loading", contentType = "loading_row") {
                    StreamingLoadingRow("Loading playlist tracks…", SpotifyGreen)
                }
            } else if (playlistTracks.isEmpty()) {
                item(key = "sp_pl_empty", contentType = "empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "No playable tracks available in-app for this playlist.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onBase.copy(alpha = 0.72f)
                        )
                        OutlinedButton(
                            onClick = {
                                SpotifyRepository.openExternalUri(context, "spotify:playlist:${openedPlaylist.id}")
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, SpotifyGreen),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = SpotifyGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Open in Spotify", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                items(playlistTracks, key = { "sp_plt_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = SpotifyRepository.albumArtCache[track.albumId],
                        accentColor = SpotifyGreen,
                        onBase = onBase,
                        onClick = {
                            scope.launch {
                                SpotifyRepository.playTrackInApp(context, track, playlistTracks)
                            }
                        }
                    )
                }
                if (hasMorePlaylistTracks) {
                    item(key = "sp_pl_load_more", contentType = "load_more") {
                        OutlinedButton(
                            onClick = { scope.launch { SpotifyRepository.loadMorePlaylistTracks(context) } },
                            enabled = !isLoadingMorePlaylistTracks,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (isLoadingMorePlaylistTracks) "Loading more tracks…" else "Load More Playlist Tracks",
                                color = SpotifyGreen
                            )
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // ── Main Library Mode (Playlists + Liked Songs) ──────────────────────
        if (isLoading && tracks.isEmpty() && playlists.isEmpty()) {
            item(key = "sp_loading", contentType = "loading_row") {
                StreamingLoadingRow("Syncing Spotify library…", SpotifyGreen)
            }
        } else if (tracks.isEmpty() && playlists.isEmpty()) {
            item(key = "sp_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No Spotify tracks synced yet", style = MaterialTheme.typography.bodyMedium, color = onBase)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { scope.launch { SpotifyRepository.loadLibrary(context) } },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen)
                    ) {
                        Text("Retry Sync", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            if (playlists.isNotEmpty()) {
                item(key = "sp_playlists_label", contentType = "section_label") {
                    Text(
                        "Your Spotify Playlists (${playlists.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SpotifyGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                item(key = "sp_playlists_row", contentType = "playlists_carousel") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(playlists, key = { "sp_pl_${it.id}" }, contentType = { "playlist_card" }) { pl ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = onBase.copy(alpha = 0.06f),
                                modifier = Modifier
                                    .width(156.dp)
                                    .clickable { scope.launch { SpotifyRepository.openPlaylist(context, pl) } }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!pl.coverUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = pl.coverUrl,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.MusicNote, null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            pl.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = onBase,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${pl.trackCount} songs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SpotifyGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (hasMorePlaylists) {
                            item(key = "sp_pl_more", contentType = "load_more") {
                                OutlinedButton(
                                    onClick = { scope.launch { SpotifyRepository.loadMorePlaylists(context) } },
                                    enabled = !isLoadingMorePlaylists,
                                    modifier = Modifier.heightIn(min = 60.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SpotifyGreen.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        if (isLoadingMorePlaylists) "Loading…" else "More Playlists",
                                        color = SpotifyGreen,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.dynamicSp()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item(key = "sp_tracks_label", contentType = "section_label") {
                    Text(
                        "Liked Songs · Spotify (${tracks.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SpotifyGreen,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(tracks, key = { "sp_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = SpotifyRepository.albumArtCache[track.albumId],
                        accentColor = SpotifyGreen,
                        onBase = onBase,
                        onClick = {
                            scope.launch {
                                SpotifyRepository.playTrackInApp(context, track, tracks)
                            }
                        }
                    )
                }
                if (hasMoreTracks) {
                    item(key = "sp_load_more", contentType = "load_more") {
                        OutlinedButton(
                            onClick = { scope.launch { SpotifyRepository.loadMoreTracks(context) } },
                            enabled = !isLoadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isLoadingMore) "Loading more…" else "Load More Liked Songs", color = SpotifyGreen)
                        }
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// TIDAL NATIVE IN-APP STREAMING HUB (OFFICIAL TIDAL AUTH + MEDIA3 PLAYER)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun TidalStreamingHubView(
    context: Context,
    onBase: Color
) {
    val scope = rememberCoroutineScope()
    val isDark = onBase.luminance() > 0.5f
    val accent = if (isDark) TidalCyanDark else TidalCyanLight

    val isConnected by StreamingAuthState.isTidalConnected.collectAsState()
    val customClientId by StreamingAuthState.customTidalClientId.collectAsState()
    val isConfigured = remember(customClientId) { TidalManager.isConfigured() }

    val userProfile by TidalRepository.userProfile.collectAsState()
    val tracks by TidalRepository.tracks.collectAsState()
    val playlists by TidalRepository.playlists.collectAsState()
    val activePlaylist by TidalRepository.activePlaylist.collectAsState()
    val playlistTracks by TidalRepository.playlistTracks.collectAsState()
    val searchResults by TidalRepository.searchResults.collectAsState()
    val isLoading by TidalRepository.isLoading.collectAsState()
    val isLoadingMore by TidalRepository.isLoadingMore.collectAsState()
    val isPlaylistLoading by TidalRepository.isPlaylistLoading.collectAsState()
    val isSearching by TidalRepository.isSearching.collectAsState()
    val hasMoreTracks by TidalRepository.hasMoreTracks.collectAsState()
    val repoError by TidalRepository.errorMessage.collectAsState()
    val playerError by TidalPlayerController.playbackError.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showClientIdDialog by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, isConnected) {
        if (!isConnected) return@LaunchedEffect
        if (searchQuery.isBlank()) {
            TidalRepository.search(context, "")
        } else {
            delay(350)
            TidalRepository.search(context, searchQuery)
        }
    }

    fun launchTidalLogin() {
        val uri = TidalManager.createAuthorizationUri(context)
        if (uri != null) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } else {
            showClientIdDialog = true
        }
    }

    if (showClientIdDialog) {
        TidalClientIdDialog(
            context = context,
            onDismiss = { showClientIdDialog = false },
            onSavedAndConnect = { launchTidalLogin() }
        )
    }

    val tidalBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = tidalBackState,
        isBackEnabled = activePlaylist != null,
        onBackCompleted = { TidalRepository.closePlaylist() }
    )

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ── Header Row ───────────────────────────────────────────────────────
        item(key = "td_header", contentType = "streaming_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("T", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.dynamicSp())
                    }
                    Column {
                        Text(
                            text = if (isConnected) "TIDAL HiFi · Direct" else "Connect TIDAL",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = onBase
                        )
                        Text(
                            text = when {
                                isConnected -> userProfile?.let { "${it.username} • Native Media3 In-App" }
                                    ?: "Native Media3 Hi-Res In-App Player"
                                isConfigured -> "Ready to sign in with OAuth 2.1 PKCE"
                                else -> "Configure TIDAL Client ID to stream in-app"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConnected) accent else onBase.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showClientIdDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = "Configure TIDAL Client ID", tint = onBase.copy(alpha = 0.7f))
                    }
                    Button(
                        onClick = {
                            if (!isConnected) {
                                if (isConfigured) launchTidalLogin() else showClientIdDialog = true
                            } else {
                                scope.launch { TidalRepository.disconnect(context) }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isConnected) onBase.copy(alpha = 0.12f) else accent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = when {
                                isConnected -> "Disconnect"
                                isConfigured -> "Sign In"
                                else -> "Setup"
                            },
                            color = if (isConnected) onBase else Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.dynamicSp(),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // ── Error Banner ─────────────────────────────────────────────────────
        val activeError = playerError ?: repoError
        if (!activeError.isNullOrBlank()) {
            item(key = "td_error", contentType = "notice_banner") {
                StreamingNoticeBanner(
                    message = activeError,
                    accentColor = accent,
                    onBase = onBase,
                    actionLabel = null,
                    onAction = {},
                    onDismiss = {
                        TidalRepository.clearError()
                        TidalPlayerController.clearError()
                    }
                )
            }
        }

        if (!isConnected) {
            item(key = "td_setup_card", contentType = "info_card") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = onBase.copy(alpha = 0.05f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Native Hi-Res TIDAL Streaming Inside Eqking",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBase
                        )
                        Text(
                            "Powered by the official TIDAL Android SDK (OAuth 2.1 PKCE + Media3 Player). Stream your Liked Tracks, Playlists, and Catalog directly through Eqking's 8-band EQ without leaving the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onBase.copy(alpha = 0.68f)
                        )
                        if (!isConfigured) {
                            OutlinedButton(
                                onClick = { showClientIdDialog = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, accent),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Enter TIDAL Developer Client ID", color = accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // ── In-App TIDAL Search Bar ──────────────────────────────────────────
        item(key = "td_search", contentType = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search TIDAL catalog…", fontSize = 13.dynamicSp()) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accent) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = onBase.copy(alpha = 0.6f))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ── Search Results Mode ──────────────────────────────────────────────
        if (searchQuery.isNotBlank()) {
            if (isSearching) {
                item(key = "td_searching", contentType = "loading_row") {
                    StreamingLoadingRow("Searching TIDAL…", accent)
                }
            } else if (searchResults.isEmpty()) {
                item(key = "td_search_empty", contentType = "empty_text") {
                    Text(
                        "No TIDAL tracks matched \"$searchQuery\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = onBase.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(searchResults, key = { "td_sr_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = TidalRepository.albumArtCache[track.albumId],
                        accentColor = accent,
                        onBase = onBase,
                        onClick = { TidalRepository.playTrackInApp(context, track, searchResults) }
                    )
                }
            }
            return@LazyColumn
        }

        // ── Playlist Drill-Down Mode ─────────────────────────────────────────
        val openedPlaylist = activePlaylist
        if (openedPlaylist != null) {
            item(key = "td_pl_header", contentType = "playlist_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = { TidalRepository.closePlaylist() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onBase)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                openedPlaylist.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = onBase,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${openedPlaylist.trackCount} songs · TIDAL Playlist",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (playlistTracks.isNotEmpty()) {
                        Button(
                            onClick = { TidalRepository.playTrackInApp(context, playlistTracks.first(), playlistTracks) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.dynamicSp())
                        }
                    }
                }
            }
            if (isPlaylistLoading) {
                item(key = "td_pl_loading", contentType = "loading_row") {
                    StreamingLoadingRow("Loading TIDAL playlist…", accent)
                }
            } else {
                items(playlistTracks, key = { "td_plt_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = TidalRepository.albumArtCache[track.albumId],
                        accentColor = accent,
                        onBase = onBase,
                        onClick = { TidalRepository.playTrackInApp(context, track, playlistTracks) }
                    )
                }
            }
            return@LazyColumn
        }

        // ── Main Library Mode ────────────────────────────────────────────────
        if (isLoading && tracks.isEmpty()) {
            item(key = "td_loading", contentType = "loading_row") {
                StreamingLoadingRow("Syncing TIDAL collection…", accent)
            }
        } else if (tracks.isEmpty() && playlists.isEmpty()) {
            item(key = "td_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No TIDAL tracks loaded yet", style = MaterialTheme.typography.bodyMedium, color = onBase)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { scope.launch { TidalRepository.loadLibrary(context) } },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text("Retry Sync", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            if (playlists.isNotEmpty()) {
                item(key = "td_playlists_label", contentType = "section_label") {
                    Text(
                        "Your TIDAL Playlists",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                item(key = "td_playlists_row", contentType = "playlists_carousel") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(playlists, key = { "td_pl_${it.id}" }, contentType = { "playlist_card" }) { pl ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = onBase.copy(alpha = 0.06f),
                                modifier = Modifier
                                    .width(148.dp)
                                    .heightIn(min = 56.dp)
                                    .clickable { scope.launch { TidalRepository.openPlaylist(context, pl) } }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        pl.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = onBase,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${pl.trackCount} songs • Tap to stream",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item(key = "td_tracks_label", contentType = "section_label") {
                    Text(
                        "My Collection · TIDAL (${tracks.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(tracks, key = { "td_${it.uri}" }, contentType = { "track_row" }) { track ->
                    StreamingTrackItemRow(
                        track = track,
                        artUrl = TidalRepository.albumArtCache[track.albumId],
                        accentColor = accent,
                        onBase = onBase,
                        onClick = { TidalRepository.playTrackInApp(context, track, tracks) }
                    )
                }
                if (hasMoreTracks) {
                    item(key = "td_load_more", contentType = "load_more") {
                        OutlinedButton(
                            onClick = { scope.launch { TidalRepository.loadMoreTracks(context) } },
                            enabled = !isLoadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isLoadingMore) "Loading more…" else "Load More TIDAL Tracks", color = accent)
                        }
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// SHARED SUB-COMPONENTS
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun StreamingTrackItemRow(
    track: LibraryTrack,
    artUrl: String?,
    accentColor: Color,
    onBase: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (!artUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = accentColor)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = onBase,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artist,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = "Play",
            tint = accentColor
        )
    }
}

@Composable
private fun StreamingLoadingRow(label: String, accentColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            color = accentColor,
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp
        )
        Spacer(Modifier.width(12.dp))
        Text(label, color = accentColor, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StreamingNoticeBanner(
    message: String,
    accentColor: Color,
    onBase: Color,
    actionLabel: String?,
    onAction: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = onBase,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = onBase.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                }
            }
            if (!actionLabel.isNullOrBlank()) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(actionLabel, color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SpotifyConnectDeviceDialog(
    devices: List<SpotifyConnectDevice>,
    selectedDeviceId: String?,
    onRefresh: () -> Unit,
    onSelect: (String) -> Unit,
    onOpenSpotify: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Spotify Connect Devices", fontWeight = FontWeight.Bold)
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh devices")
                }
            }
        },
        text = {
            if (devices.isEmpty()) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "No active Spotify Connect devices detected. Open the Spotify app briefly on this phone or speaker so Spotify Connect wakes up, then tap Refresh.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = onOpenSpotify,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Open Spotify App")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    devices.forEach { dev ->
                        val selected = dev.id == selectedDeviceId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) SpotifyGreen.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSelect(dev.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${dev.type}${if (dev.isActive) " • Active" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dev.isActive) SpotifyGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Text("Selected", color = SpotifyGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

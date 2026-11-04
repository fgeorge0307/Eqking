package com.geofelixprimesolution.eqking.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geofelixprimesolution.eqking.ui.dashboard.EqViewModel
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.streaming.DeezerManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(0.3f), CircleShape)
            )
        }
    ) {
        SettingsContent(paddingValues = PaddingValues(bottom = 48.dp))
    }
}

/**
 * Full-screen Settings tab — shown when the Settings nav item is selected.
 */
@Composable
fun SettingsFullScreen(paddingValues: PaddingValues) {
    SettingsContent(paddingValues = paddingValues)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    paddingValues: PaddingValues,
    eqViewModel: EqViewModel = viewModel()
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val pInfo = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0) } catch (_: Exception) { null }
    }
    val versionName = pInfo?.versionName ?: "1.0"
    val versionCode = pInfo?.longVersionCode ?: 1L

    val startupPreset by eqViewModel.startupPresetName.collectAsState()
    val themePreference by eqViewModel.themePreference.collectAsState()
    val refreshRatePreference by eqViewModel.refreshRatePreference.collectAsState()
    val refreshRateInfo = com.geofelixprimesolution.eqking.ui.theme.LocalRefreshRateInfo.current

    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val isTidalConnected   by StreamingAuthState.isTidalConnected.collectAsState()
    val isDeezerConnected  by StreamingAuthState.isDeezerConnected.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(paddingValues)
            .padding(horizontal = 24.dp)
    ) {
        // ── Header ──────────────────────────────────────────────────────────
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )

        // ── Permissions section ──────────────────────────────────────────────
        SettingsSectionLabel("Permissions")

        SettingsRow(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notification Access",
            subtitle = "Required for cross-app Now Playing",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )

        SettingsRow(
            icon = Icons.Rounded.Bluetooth,
            title = "Bluetooth Permissions",
            subtitle = "Required for codec & device detection",
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                )
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── Streaming Accounts ───────────────────────────────────────────────
        SettingsSectionLabel("Streaming Accounts")

        SettingsServiceRow(
            iconBackground = Color(0xFF1DB954),
            iconLabel = "S",
            title = "Spotify",
            subtitle = if (isSpotifyConnected) "Liked Songs synced" else "Connect your Spotify account",
            isConnected = isSpotifyConnected,
            brandColor = Color(0xFF1DB954),
            onConnect = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW,
                        SpotifyManager.getAuthorizationUrl(context).toUri())
                )
            },
            onDisconnect = {
                StreamingAuthState.setSpotifyConnected(context, false)
                StreamingAuthState.clearSpotifyToken(context)
                com.geofelixprimesolution.eqking.streaming.SpotifyRepository.clear()
            }
        )

        SettingsServiceRow(
            iconBackground = Color(0xFF000000),
            iconLabel = "T",
            title = "Tidal",
            subtitle = if (isTidalConnected) "Tidal library connected" else "Connect your Tidal account",
            isConnected = isTidalConnected,
            brandColor = MaterialTheme.colorScheme.onSurface,
            onConnect = {
                if (TidalManager.isConfigured()) {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW,
                            TidalManager.getAuthorizationUrl().toUri())
                    )
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "Tidal playback & EQ work automatically via Notification Access. Direct API requires a Tidal Developer Client ID.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDisconnect = {
                StreamingAuthState.setTidalConnected(context, false)
            }
        )

        SettingsServiceRow(
            iconBackground = Color(0xFFFEAA2D),
            iconLabel = "D",
            title = "Deezer",
            subtitle = if (isDeezerConnected) "Deezer library connected" else "Connect your Deezer account",
            isConnected = isDeezerConnected,
            brandColor = Color(0xFFFEAA2D),
            onConnect = {
                if (DeezerManager.isConfigured()) {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW,
                            DeezerManager.getAuthorizationUrl().toUri())
                    )
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "Deezer playback & EQ work automatically via Notification Access. Direct API requires a Deezer App ID.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDisconnect = {
                StreamingAuthState.setDeezerConnected(context, false)
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── Audio section ────────────────────────────────────────────────────
        SettingsSectionLabel("Audio")

        SettingsRow(
            icon = Icons.Rounded.Speaker,
            title = "System Sound Settings",
            subtitle = "Open Android audio & sound settings",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── Equalizer section ────────────────────────────────────────────────
        SettingsSectionLabel("Equalizer")

        SettingsRow(
            icon = Icons.Rounded.Tune,
            title = "Startup Preset",
            subtitle = startupPreset ?: "None — set one from the EQ tab",
            onClick = {},
            trailingContent = if (startupPreset != null) {
                {
                    TextButton(onClick = { eqViewModel.setStartupPreset(null) }) {
                        Text(
                            "Clear",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else null
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── Appearance & Motion section ──────────────────────────────────────
        SettingsSectionLabel("Appearance & Motion")

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                "Display Refresh Rate",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Default 120Hz • Supports up to ${refreshRateInfo.maxSupportedHz}Hz (${String.format(java.util.Locale.US, "%.1f", refreshRateInfo.frameBudgetMs)}ms frame)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (refreshRateInfo.targetHz == 185) "Up to 185Hz" else "${refreshRateInfo.targetHz}Hz",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val hzOptions = listOf("120Hz Default", "Up to 185Hz")
                val hzKeys    = listOf(
                    com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_120HZ,
                    com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_185HZ
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    hzOptions.forEachIndexed { index, label ->
                        val isSelected = if (index == 1) {
                            refreshRatePreference == com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_185HZ
                        } else {
                            refreshRatePreference != com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_185HZ
                        }
                        SegmentedButton(
                            selected = isSelected,
                            onClick = { eqViewModel.setRefreshRatePreference(hzKeys[index]) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = hzOptions.size
                            ),
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(
                        "Theme",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(14.dp))
                val themeOptions = listOf("System", "Light", "Dark")
                val themeKeys    = listOf("system", "light", "dark")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeOptions.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = themePreference == themeKeys[index],
                            onClick = { eqViewModel.setThemePreference(themeKeys[index]) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = themeOptions.size
                            ),
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── About section ────────────────────────────────────────────────────
        SettingsSectionLabel("About")

        SettingsRow(
            icon = Icons.Rounded.Info,
            title = "App Version",
            subtitle = "Eqking $versionName (build $versionCode)",
            onClick = {}
        )

        SettingsRow(
            icon = Icons.Rounded.Code,
            title = "Open Source Licences",
            subtitle = "Third-party libraries used in Eqking",
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                )
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── Support section ──────────────────────────────────────────────────
        SettingsSectionLabel("Support")

        SettingsRow(
            icon = Icons.Rounded.FavoriteBorder,
            title = "Support the Developer",
            subtitle = "Buy me a coffee via PayPal",
            tintColor = MaterialTheme.colorScheme.error,
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW,
                        "https://www.paypal.com/donate?business=amassomago@gmail.com&item_name=Support+Eqking+Development".toUri()
                    )
                )
            }
        )

        SettingsRow(
            icon = Icons.Rounded.StarRate,
            title = "Rate on Play Store",
            subtitle = "Your review helps more audiophiles find Eqking",
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW,
                        "market://details?id=${context.packageName}".toUri()
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        )

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tintColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(tintColor.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tintColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (trailingContent != null) {
                trailingContent()
            } else {
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ─── Streaming service row ────────────────────────────────────────────────────

@Composable
private fun SettingsServiceRow(
    iconBackground: Color,
    iconLabel: String,
    title: String,
    subtitle: String,
    isConnected: Boolean,
    brandColor: Color,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Brand icon circle
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(iconBackground, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    iconLabel,
                    color = if (iconBackground == Color(0xFF000000)) Color.White else Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.dynamicSp()
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isConnected) brandColor
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isConnected) {
                TextButton(onClick = onDisconnect) {
                    Text(
                        "Disconnect",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                TextButton(onClick = onConnect) {
                    Text(
                        "Connect",
                        color = brandColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

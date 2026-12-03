package com.geofelixprimesolution.eqking.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geofelixprimesolution.eqking.audio.DeviceEqProfile
import com.geofelixprimesolution.eqking.audio.normalizeDeviceKey
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geofelixprimesolution.eqking.ui.dashboard.EqViewModel
import com.geofelixprimesolution.eqking.streaming.StreamingAuthState
import com.geofelixprimesolution.eqking.streaming.SpotifyManager
import com.geofelixprimesolution.eqking.streaming.TidalManager
import com.geofelixprimesolution.eqking.streaming.TidalRepository
import com.geofelixprimesolution.eqking.streaming.DeezerManager
import com.geofelixprimesolution.eqking.ui.streaming.SpotifyClientIdDialog
import com.geofelixprimesolution.eqking.ui.streaming.TidalClientIdDialog
import androidx.compose.material.icons.rounded.Key
import kotlinx.coroutines.launch
import java.util.Locale

private val YtmSettingsRed = Color(0xFFFF0033)
private val YtmSettingsDark = Color(0xFF030303)
private val YtmSettingsCardDark = Color(0xFF181818)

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
        Box(modifier = Modifier.navigationBarsPadding()) {
            SettingsContent(paddingValues = PaddingValues(bottom = 32.dp))
        }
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
    val versionCode = pInfo?.let {
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it)
    } ?: 1L

    val startupPreset by eqViewModel.startupPresetName.collectAsState()
    val deviceProfiles by eqViewModel.deviceProfiles.collectAsState()
    val connectedDevice by eqViewModel.connectedDevice.collectAsState()
    val themePreference by eqViewModel.themePreference.collectAsState()
    val refreshRatePreference by eqViewModel.refreshRatePreference.collectAsState()
    val refreshRateInfo = com.geofelixprimesolution.eqking.ui.theme.LocalRefreshRateInfo.current
    val haptic = LocalHapticFeedback.current

    val isSpotifyConnected by StreamingAuthState.isSpotifyConnected.collectAsState()
    val isTidalConnected   by StreamingAuthState.isTidalConnected.collectAsState()
    val isDeezerConnected  by StreamingAuthState.isDeezerConnected.collectAsState()
    val customTidalClientId by StreamingAuthState.customTidalClientId.collectAsState()
    val isTidalConfigured = remember(customTidalClientId) { TidalManager.isConfigured() }
    val coroutineScope = rememberCoroutineScope()
    var showTidalConfigDialog by remember { mutableStateOf(false) }
    var showSpotifyConfigDialog by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    if (showTidalConfigDialog) {
        TidalClientIdDialog(
            context = context,
            onDismiss = { showTidalConfigDialog = false },
            onSavedAndConnect = {
                TidalManager.createAuthorizationUri(context)?.let { uri ->
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }
        )
    }

    if (showSpotifyConfigDialog) {
        SpotifyClientIdDialog(
            context = context,
            onDismiss = { showSpotifyConfigDialog = false }
        )
    }

    @Suppress("UnusedBoxWithConstraintsScope")
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) YtmSettingsDark else MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
    ) {
        val isExpandedSettings = maxWidth >= 840.dp
        val contentMaxWidth = if (isExpandedSettings) 1120.dp else 720.dp

        // Authentic YouTube Music Top Ambient Gradient Wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            YtmSettingsRed.copy(alpha = if (isDark) 0.22f else 0.10f),
                            Color.Transparent
                        )
                    )
                )
        )

        val permissionsAndStreamingAndAudio: @Composable () -> Unit = {
            // ── Permissions section ──────────────────────────────────────────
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

            // ── Streaming Accounts ───────────────────────────────────────────
            SettingsSectionLabel("Streaming Accounts")

            SettingsServiceRow(
                iconBackground = Color(0xFF1DB954),
                iconLabel = "S",
                title = "Spotify",
                subtitle = if (isSpotifyConnected) "Connected · In-app library & Connect control" else "Connect Spotify (OAuth 2.0 PKCE)",
                isConnected = isSpotifyConnected,
                brandColor = Color(0xFF1DB954),
                onConfigure = { showSpotifyConfigDialog = true },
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
                title = "TIDAL",
                subtitle = when {
                    isTidalConnected -> "Connected · Native Hi-Res Media3 in-app streaming"
                    isTidalConfigured -> "Ready to sign in (OAuth 2.1 PKCE)"
                    else -> "Tap Connect to add TIDAL Developer Client ID"
                },
                isConnected = isTidalConnected,
                brandColor = if (isDark) Color(0xFF00E5FF) else Color(0xFF007799),
                onConfigure = { showTidalConfigDialog = true },
                onConnect = {
                    val authUri = TidalManager.createAuthorizationUri(context)
                    if (authUri != null) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, authUri))
                    } else {
                        showTidalConfigDialog = true
                    }
                },
                onDisconnect = {
                    coroutineScope.launch { TidalRepository.disconnect(context) }
                }
            )

            if (DeezerManager.isConfigured()) {
                SettingsServiceRow(
                    iconBackground = Color(0xFFFEAA2D),
                    iconLabel = "D",
                    title = "Deezer",
                    subtitle = if (isDeezerConnected) "Deezer library connected" else "Connect your Deezer account",
                    isConnected = isDeezerConnected,
                    brandColor = if (isDark) Color(0xFFFEAA2D) else Color(0xFFC77700),
                    onConnect = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, DeezerManager.getAuthorizationUrl().toUri())
                        )
                    },
                    onDisconnect = {
                        StreamingAuthState.setDeezerConnected(context, false)
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Audio section ────────────────────────────────────────────────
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

            // ── Equalizer section ────────────────────────────────────────────
            SettingsSectionLabel("Equalizer")

            SettingsRow(
                icon = Icons.Rounded.Tune,
                title = "Startup Preset",
                subtitle = startupPreset ?: "None — set one from the EQ tab",
                onClick = {},
                trailingContent = if (startupPreset != null) {
                    {
                        TextButton(
                            onClick = { eqViewModel.setStartupPreset(null) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                "Clear",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else null
            )

            SavedDeviceProfilesCard(
                profiles = deviceProfiles,
                connectedDeviceName = connectedDevice.name,
                isDark = isDark,
                onApply = { profile ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    eqViewModel.applySavedDeviceProfile(profile)
                },
                onDelete = { deviceName ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    eqViewModel.deleteDeviceProfile(deviceName)
                }
            )
        }

        val appearanceAboutAndSupport: @Composable () -> Unit = {
            // ── Appearance & Motion section ──────────────────────────────────
            SettingsSectionLabel("Appearance & Motion")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isDark) YtmSettingsCardDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Display Refresh Rate",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Default 120Hz • Supports up to ${refreshRateInfo.maxSupportedHz}Hz (${String.format(Locale.US, "%.1f", refreshRateInfo.frameBudgetMs)}ms frame)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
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
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val hzOptions = listOf("120Hz Default", "Up to 185Hz")
                    val hzKeys = listOf(
                        com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_120HZ,
                        com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_185HZ
                    )
                    val selectedHzIndex = if (
                        refreshRatePreference == com.geofelixprimesolution.eqking.ui.theme.HighRefreshRateManager.POLICY_185HZ
                    ) 1 else 0
                    SettingsSegmentedControl(
                        options = hzOptions,
                        selectedIndex = selectedHzIndex,
                        onSelect = { index -> eqViewModel.setRefreshRatePreference(hzKeys[index]) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isDark) YtmSettingsCardDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                    val themeKeys = listOf("system", "light", "dark")
                    val selectedThemeIndex = themeKeys.indexOf(themePreference).coerceAtLeast(0)
                    SettingsSegmentedControl(
                        options = themeOptions,
                        selectedIndex = selectedThemeIndex,
                        onSelect = { index -> eqViewModel.setThemePreference(themeKeys[index]) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── About section ────────────────────────────────────────────────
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

            // ── Support section ──────────────────────────────────────────────
            SettingsSectionLabel("Support")

            SettingsRow(
                icon = Icons.Rounded.FavoriteBorder,
                title = "Support the Developer",
                subtitle = "Buy me a coffee via PayPal",
                tintColor = MaterialTheme.colorScheme.error,
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW,
                                "https://www.paypal.com/donate?business=amassomago@gmail.com&item_name=Support+Eqking+Development".toUri()
                            )
                        )
                    }
                }
            )

            SettingsRow(
                icon = Icons.Rounded.StarRate,
                title = "Rate on Play Store",
                subtitle = "Your review helps more audiophiles find Eqking",
                onClick = {
                    val marketIntent = Intent(
                        Intent.ACTION_VIEW,
                        "market://details?id=${context.packageName}".toUri()
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    runCatching { context.startActivity(marketIntent) }.onFailure {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    "https://play.google.com/store/apps/details?id=${context.packageName}".toUri()
                                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                            )
                        }
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = contentMaxWidth)
            ) {
                // ── YouTube Music Top Header ─────────────────────────────────
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(YtmSettingsRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            "Settings",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Audio engine, streaming & display",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isExpandedSettings) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            permissionsAndStreamingAndAudio()
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            appearanceAboutAndSupport()
                        }
                    }
                } else {
                    permissionsAndStreamingAndAudio()
                    Spacer(modifier = Modifier.height(16.dp))
                    appearanceAboutAndSupport()
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun SettingsSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val containerColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "settingsSegmentBg_$index"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    label = "settingsSegmentFg_$index"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(containerColor)
                        .selectable(
                            selected = selected,
                            onClick = { onSelect(index) },
                            role = Role.RadioButton
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) YtmSettingsCardDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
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
    onDisconnect: () -> Unit,
    onConfigure: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) YtmSettingsCardDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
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
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isConnected) brandColor
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onConfigure != null) {
                IconButton(
                    onClick = onConfigure,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Rounded.Key,
                        contentDescription = "Configure $title Client ID",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        "Disconnect",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                TextButton(
                    onClick = onConnect,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        "Connect",
                        color = brandColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedDeviceProfilesCard(
    profiles: Map<String, DeviceEqProfile>,
    connectedDeviceName: String,
    isDark: Boolean,
    onApply: (DeviceEqProfile) -> Unit,
    onDelete: (String) -> Unit
) {
    val connectedKey = remember(connectedDeviceName) { normalizeDeviceKey(connectedDeviceName) }
    val sortedProfiles = remember(profiles, connectedKey) {
        profiles.values.sortedWith(
            compareByDescending<DeviceEqProfile> { normalizeDeviceKey(it.deviceName) == connectedKey }
                .thenBy { normalizeDeviceKey(it.deviceName) }
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) YtmSettingsCardDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSurface,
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Remembered Audio Devices",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (sortedProfiles.isEmpty()) {
                                "Auto-recall saved EQ curves per device"
                            } else {
                                "Auto-applied when AutoEq is enabled"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (sortedProfiles.isNotEmpty()) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                    }
                ) {
                    Text(
                        text = if (sortedProfiles.isEmpty()) "None" else "${sortedProfiles.size} saved",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (sortedProfiles.isNotEmpty()) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (sortedProfiles.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Tap Remember EQ on the device card inside AutoEq to pin your curve for headphones, speakers, or USB DACs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            } else {
                Spacer(Modifier.height(12.dp))
                sortedProfiles.forEachIndexed { index, profile ->
                    val isConnected = normalizeDeviceKey(profile.deviceName) == connectedKey
                    val gainDb = profile.masterGain * 15f
                    val gainLabel = if (gainDb >= 0f) {
                        String.format(Locale.US, "+%.1f dB", gainDb)
                    } else {
                        String.format(Locale.US, "%.1f dB", gainDb)
                    }
                    val detailSummary = buildString {
                        append(profile.presetName)
                        append(" · ")
                        append(gainLabel)
                        if (profile.isSpatialAudioEnabled) append(" · Spatial")
                        if (profile.isBassTunerEnabled) append(" · Bass")
                    }

                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (profile.deviceName.equals("Phone Speaker", ignoreCase = true)) {
                                Icons.Rounded.Smartphone
                            } else {
                                Icons.Rounded.Headphones
                            },
                            contentDescription = null,
                            tint = if (isConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = profile.deviceName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isConnected) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = detailSummary,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { onApply(profile) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Apply",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        IconButton(
                            onClick = { onDelete(profile.deviceName) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete saved profile for ${profile.deviceName}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

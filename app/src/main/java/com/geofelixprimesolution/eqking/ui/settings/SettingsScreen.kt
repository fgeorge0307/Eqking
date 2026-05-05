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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri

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

@Composable
private fun SettingsContent(paddingValues: PaddingValues) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val pInfo = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0) } catch (_: Exception) { null }
    }
    val versionName = pInfo?.versionName ?: "1.0"
    val versionCode = pInfo?.longVersionCode ?: 1L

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
    tintColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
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
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

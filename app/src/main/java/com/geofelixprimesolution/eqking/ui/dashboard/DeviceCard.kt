package com.geofelixprimesolution.eqking.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.geofelixprimesolution.eqking.audio.normalizeDeviceKey
import com.geofelixprimesolution.eqking.ui.theme.EqMotion
import com.geofelixprimesolution.eqking.ui.theme.pressScale

@Composable
fun DeviceCard(viewModel: EqViewModel) {
    val connectedDevice by viewModel.connectedDevice.collectAsState()
    val deviceProfiles by viewModel.deviceProfiles.collectAsState()
    val bands by viewModel.bands.collectAsState()
    val masterGain by viewModel.masterGain.collectAsState()
    val isSpatialAudioEnabled by viewModel.isSpatialAudioEnabled.collectAsState()
    val isBassTunerEnabled by viewModel.isBassTunerEnabled.collectAsState()
    val bassBoostStrength by viewModel.bassBoostStrength.collectAsState()
    val activePresetName by viewModel.activePresetName.collectAsState()

    val haptic = LocalHapticFeedback.current
    val scanInteractionSource = remember { MutableInteractionSource() }
    val isScanPressed by scanInteractionSource.collectIsPressedAsState()

    val deviceKey = remember(connectedDevice.name) { normalizeDeviceKey(connectedDevice.name) }
    val savedProfile = deviceProfiles[deviceKey]
    val isProfileSynced = savedProfile?.matchesLiveState(
        presetName = activePresetName,
        bands = bands,
        masterGain = masterGain,
        isSpatialAudioEnabled = isSpatialAudioEnabled,
        isBassTunerEnabled = isBassTunerEnabled,
        bassBoostStrength = bassBoostStrength
    ) == true

    val borderColor by animateColorAsState(
        targetValue = when {
            savedProfile != null -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
            connectedDevice.isHiRes -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        },
        animationSpec = tween(240),
        label = "deviceCardBorder"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isScanPressed) 0.dp else 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(scanInteractionSource)
                    .clickable(
                        interactionSource = scanInteractionSource,
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.scanBluetoothDevices()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Load real image if available, else fallback to icon
                if (connectedDevice.imageUrl != null) {
                    // PERF: plain AsyncImage (no subcomposition). The headphone icon sits underneath
                    // and acts as both the loading placeholder and the error fallback.
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                        AsyncImage(
                            model = connectedDevice.imageUrl,
                            contentDescription = connectedDevice.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = connectedDevice.name == "Phone Speaker",
                            transitionSpec = { EqMotion.iconMorphTransition() },
                            label = "deviceIconMorph"
                        ) { isSpeaker ->
                            Icon(
                                imageVector = if (isSpeaker) Icons.Rounded.Smartphone else Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = connectedDevice.name,
                        transitionSpec = { EqMotion.metadataSlideTransition() },
                        label = "deviceNameMorph"
                    ) { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val codecBgColor by animateColorAsState(
                            targetValue = if (connectedDevice.isHiRes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            animationSpec = tween(220),
                            label = "codecBg"
                        )
                        val codecFgColor by animateColorAsState(
                            targetValue = if (connectedDevice.isHiRes) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(220),
                            label = "codecFg"
                        )
                        Surface(
                            color = codecBgColor,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            AnimatedContent(
                                targetState = connectedDevice.codec,
                                transitionSpec = { EqMotion.metadataSlideTransition() },
                                label = "codecTextMorph"
                            ) { codec ->
                                Text(
                                    text = codec,
                                    color = codecFgColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (connectedDevice.isHiRes) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        AnimatedContent(
                            targetState = connectedDevice.sampleRate,
                            transitionSpec = { EqMotion.metadataSlideTransition() },
                            label = "sampleRateMorph"
                        ) { rate ->
                            Text(
                                text = rate,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Scan audio devices",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            // Per-Device Auto-Preset Memory Footer
            AnimatedContent(
                targetState = savedProfile != null,
                transitionSpec = { EqMotion.metadataSlideTransition() },
                label = "deviceProfileMemoryFooter"
            ) { hasSavedProfile ->
                if (hasSavedProfile && savedProfile != null) {
                    val updateInteraction = remember { MutableInteractionSource() }
                    val clearInteraction = remember { MutableInteractionSource() }
                    val statusTint by animateColorAsState(
                        targetValue = if (isProfileSynced) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        animationSpec = tween(180),
                        label = "profileSyncTint"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = statusTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auto-recall: ${savedProfile.presetName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isProfileSynced) {
                                Text(
                                    text = "Synced",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .pressScale(updateInteraction)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(
                                            interactionSource = updateInteraction,
                                            indication = LocalIndication.current
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.saveCurrentProfileForConnectedDevice()
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Update",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .pressScale(clearInteraction)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = clearInteraction,
                                        indication = LocalIndication.current
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.clearProfileForConnectedDevice()
                                    }
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Forget saved EQ for ${connectedDevice.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val rememberInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Device preset memory",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .pressScale(rememberInteraction)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = rememberInteraction,
                                    indication = LocalIndication.current
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.saveCurrentProfileForConnectedDevice()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Remember EQ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

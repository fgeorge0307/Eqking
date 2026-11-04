package com.geofelixprimesolution.eqking.ui.onboarding

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geofelixprimesolution.eqking.ui.theme.dynamicSp
import android.content.res.Configuration
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration

private const val PREFS_NAME = "eqking_prefs"
private const val PREFS_KEY_ONBOARDING = "onboarding_complete"

fun isOnboardingComplete(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(PREFS_KEY_ONBOARDING, false)
}

private fun markOnboardingComplete(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(PREFS_KEY_ONBOARDING, true)
        .apply()
}

// ─────────────────────────────────────────────────────────────
// Data model for each onboarding page
// ─────────────────────────────────────────────────────────────
private data class OnboardingPage(
    val icon: ImageVector,
    val accentColor: Color,
    val title: String,
    val subtitle: String,
    val body: String
)

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var currentPage by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val pages = listOf(
        OnboardingPage(
            icon = Icons.Rounded.Equalizer,
            accentColor = Color(0xFFFF5C00),
            title = "Welcome to Eqking",
            subtitle = "Master Your Sound",
            body = "Shape every frequency. From deep sub-bass to crisp highs — \n" +
                    "Eqking gives you audiophile-grade control over your speakers\nand Bluetooth headphones."
        ),
        OnboardingPage(
            icon = Icons.Rounded.MusicNote,
            accentColor = Color(0xFF8B5CF6),
            title = "Now Playing",
            subtitle = "Media Listener Permission",
            body = "To show your album art, song title, and playback controls, \n" +
                    "Eqking needs permission to read your active media notifications.\n\n" +
                    "Your music data never leaves your device."
        ),
        OnboardingPage(
            icon = Icons.Rounded.Bluetooth,
            accentColor = Color(0xFF10B981),
            title = "Smart Codec Detection",
            subtitle = "Bluetooth & Notification Access",
            body = "Eqking detects your headphone's audio codec (LDAC, aptX HD, AAC)\n" +
                    "in real-time so you always know your audio quality.\n\n" +
                    "It also needs notification access to keep the EQ engine running\nin the background."
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF09090B),
                    0.5f to Color(0xFF18181B),
                    1f to Color(0xFF09090B)
                )
            )
            .systemBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(if (isLandscape) 16.dp else 48.dp))

            // ── Animated page content ──
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    (slideInHorizontally(tween(380)) { it / 3 } + fadeIn(tween(380)))
                        .togetherWith(slideOutHorizontally(tween(280)) { -it / 3 } + fadeOut(tween(200)))
                },
                label = "page"
            ) { pageIndex ->
                val page = pages[pageIndex]
                PageContent(page = page, compact = isLandscape)
            }

            // ── Dot indicators ──
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = if (isLandscape) 16.dp else 32.dp)
            ) {
                pages.indices.forEach { i ->
                    val width by animateFloatAsState(
                        targetValue = if (i == currentPage) 28f else 8f,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                        label = "dot"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width.dp)
                            .clip(CircleShape)
                            .background(
                                if (i == currentPage) pages[i].accentColor else Color.White.copy(alpha = 0.25f)
                            )
                    )
                }
            }

            // ── Action buttons ──
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = if (isLandscape) 16.dp else 40.dp)
            ) {
                if (currentPage == 1) {
                    // Notification Listener permission requires a Settings deep-link
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        shape = RoundedCornerShape(100.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8B5CF6)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFF8B5CF6),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Enable Media Listener",
                            color = Color(0xFF8B5CF6),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (currentPage < pages.lastIndex) {
                            currentPage++
                        } else {
                            markOnboardingComplete(context)
                            onComplete()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .shadow(16.dp, RoundedCornerShape(100.dp), spotColor = pages[currentPage].accentColor.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pages[currentPage].accentColor
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text(
                        text = if (currentPage < pages.lastIndex) "Next" else "Let's Go 👑",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                if (currentPage < pages.lastIndex) {
                    TextButton(
                        onClick = {
                            markOnboardingComplete(context)
                            onComplete()
                        }
                    ) {
                        Text(
                            "Skip for now",
                            color = Color.White.copy(alpha = 0.35f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageContent(page: OnboardingPage, compact: Boolean = false) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        // Icon circle with glow
        val iconCircleSize = if (compact) 80.dp else 120.dp
        val iconInnerSize  = if (compact) 54.dp else 80.dp
        val iconSize       = if (compact) 28.dp else 40.dp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(iconCircleSize)
                .shadow(
                    elevation = 32.dp,
                    shape = CircleShape,
                    spotColor = page.accentColor.copy(alpha = 0.5f)
                )
                .background(page.accentColor.copy(alpha = 0.15f), CircleShape)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(iconInnerSize)
                    .background(page.accentColor.copy(alpha = 0.25f), CircleShape)
            ) {
                Icon(
                    imageVector = page.icon,
                    contentDescription = null,
                    tint = page.accentColor,
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        Spacer(Modifier.height(if (compact) 16.dp else 40.dp))

        // Subtitle badge
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = page.accentColor.copy(alpha = 0.15f),
            modifier = Modifier.alpha(0.9f)
        ) {
            Text(
                text = page.subtitle,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                color = page.accentColor,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = page.title,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            ),
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = page.body,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            lineHeight = 22.dynamicSp()
        )
    }
}

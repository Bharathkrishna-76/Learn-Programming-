package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.SignalWifiConnectedNoInternet4
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.NetworkQuality
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.OnAmberContainer
import kotlin.math.roundToInt

@Composable
fun NetworkStatusBanner(
    quality: NetworkQuality,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = quality != NetworkQuality.ONLINE,
        enter = fadeIn(tween(240)) + expandVertically(tween(260)),
        exit = fadeOut(tween(220)) + shrinkVertically(tween(220)),
        modifier = modifier,
    ) {
        val isOffline = quality == NetworkQuality.OFFLINE
        val containerColor = if (isOffline) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            AmberContainer
        }
        val contentColor = if (isOffline) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            OnAmberContainer
        }

        val pulseTransition = rememberInfiniteTransition(label = "network_pulse")
        val ringScale by pulseTransition.animateFloat(
            initialValue = 0.86f,
            targetValue = 1.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ring_scale",
        )
        val iconAlpha by pulseTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "icon_alpha",
        )

        Surface(
            color = containerColor,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag(if (isOffline) "network_offline_banner" else "network_low_banner"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .scale(ringScale)
                            .clip(CircleShape)
                            .background(contentColor.copy(alpha = 0.16f)),
                    )
                    Icon(
                        imageVector = if (isOffline) {
                            Icons.Rounded.WifiOff
                        } else {
                            Icons.Rounded.SignalWifiConnectedNoInternet4
                        },
                        contentDescription = if (isOffline) "No internet connection" else "Low internet connection",
                        tint = contentColor,
                        modifier = Modifier
                            .size(20.dp)
                            .alpha(iconAlpha),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isOffline) "No internet connection" else "Low / slow internet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isOffline) {
                            "Waiting for connection to sync documents and open files."
                        } else {
                            "Network speed is low — loading documents may take longer."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun ApkDownloadProgressIndicator(
    tagName: String,
    progressFraction: Float?,
    downloadedBytes: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
) {
    val pulseTransition = rememberInfiniteTransition(label = "apk_dl_pulse")
    val iconScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dl_icon_scale",
    )

    val animatedProgress by animateFloatAsState(
        targetValue = (progressFraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "dl_bar_progress",
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CobaltContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("apk_download_progress"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (progressFraction != null) {
                        CircularProgressIndicator(
                            progress = { animatedProgress },
                            color = CobaltPrimary,
                            trackColor = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(40.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = CobaltPrimary,
                            trackColor = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Downloading,
                        contentDescription = "Downloading update",
                        tint = CobaltPrimary,
                        modifier = Modifier
                            .size(20.dp)
                            .scale(iconScale),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Downloading CampusVault $tagName…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = if (totalBytes > 0L && progressFraction != null) {
                        val pct = (progressFraction * 100f).roundToInt().coerceIn(0, 100)
                        "$pct% · ${formatFileSize(downloadedBytes)} / ${formatFileSize(totalBytes)}"
                    } else if (downloadedBytes > 0L) {
                        "${formatFileSize(downloadedBytes)} downloaded…"
                    } else {
                        "Connecting to release server…"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CobaltPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (progressFraction != null) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = CobaltPrimary,
                    trackColor = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            } else {
                LinearProgressIndicator(
                    color = CobaltPrimary,
                    trackColor = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

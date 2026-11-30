package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.JarvisMode
import com.example.model.VoiceGender
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@Composable
fun ArcReactorHeader(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    rmsLevel: Float,
    activeMode: JarvisMode,
    voiceGender: VoiceGender,
    isMuted: Boolean,
    unreadCount: Int,
    showSideToggleButtons: Boolean,
    onOpenControls: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenMemory: () -> Unit,
    onToggleVoiceGender: () -> Unit,
    onToggleMute: () -> Unit,
    onSignOut: () -> Unit,
    autopilotEnabled: Boolean = true,
    isOnline: Boolean = true
) {
    Surface(
        color = HudSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactWidth = maxWidth < 395.dp
            val orbSize = if (isCompactWidth) 38.dp else 46.dp
            val actionButtonModifier = if (isCompactWidth) {
                Modifier.size(38.dp)
            } else {
                Modifier.minimumInteractiveComponentSize()
            }
            val actionIconSize = if (isCompactWidth) 20.dp else 22.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 8.dp else 10.dp)
                    ) {
                        ArcReactorOrb(
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            isThinking = isThinking,
                            rmsLevel = rmsLevel,
                            modifier = Modifier.size(orbSize)
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "J.A.R.V.I.S.",
                                style = if (isCompactWidth) {
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.1.sp
                                    )
                                } else {
                                    MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.2.sp
                                    )
                                },
                                color = ArcCyan,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            val statusText = when {
                                isListening -> "LISTENING..."
                                isThinking -> "PROCESSING..."
                                isSpeaking -> "SPEAKING..."
                                else -> activeMode.label.uppercase()
                            }
                            val statusColor = when {
                                isListening -> StarkGold
                                isSpeaking || isThinking -> EmeraldOnline
                                else -> TextSecondary
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 0.dp else 2.dp)
                    ) {
                        if (showSideToggleButtons) {
                            IconButton(
                                onClick = onOpenControls,
                                modifier = actionButtonModifier.testTag("open_controls_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Open Phone Controls",
                                    tint = ArcCyan,
                                    modifier = Modifier.size(actionIconSize)
                                )
                            }

                            IconButton(
                                onClick = onOpenSchedule,
                                modifier = actionButtonModifier.testTag("open_schedule_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge(containerColor = StarkGold, contentColor = ObsidianBlack) {
                                                Text("$unreadCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (unreadCount > 0) {
                                            Icons.Filled.NotificationsActive
                                        } else {
                                            Icons.Filled.CalendarMonth
                                        },
                                        contentDescription = "Open Tasks, Timetable, and Notifications",
                                        tint = StarkGold,
                                        modifier = Modifier.size(actionIconSize)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onOpenMemory,
                            modifier = actionButtonModifier.testTag("open_memory_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = "Jarvis Memory",
                                tint = ArcCyan,
                                modifier = Modifier.size(actionIconSize)
                            )
                        }

                        IconButton(
                            onClick = onToggleMute,
                            modifier = actionButtonModifier.testTag("toggle_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (isMuted) "Unmute Jarvis Voice" else "Mute Jarvis Voice",
                                tint = if (isMuted) TextSecondary else EmeraldOnline,
                                modifier = Modifier.size(actionIconSize)
                            )
                        }

                        IconButton(
                            onClick = onSignOut,
                            modifier = actionButtonModifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign Out",
                                tint = TextSecondary,
                                modifier = Modifier.size(actionIconSize)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(HudSurfaceElevated)
                            .border(1.dp, HudSurfaceBorder, RoundedCornerShape(50))
                            .clickable(onClick = onToggleVoiceGender)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("voice_gender_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            tint = StarkGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Voice: ${voiceGender.displayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarkGold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ArcCyan.copy(alpha = 0.12f))
                            .border(1.dp, ArcCyan.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = activeMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (autopilotEnabled) EmeraldOnline.copy(alpha = 0.12f)
                                else HudSurfaceElevated
                            )
                            .border(
                                1.dp,
                                if (autopilotEnabled) EmeraldOnline.copy(alpha = 0.45f) else HudSurfaceBorder,
                                RoundedCornerShape(50)
                            )
                            .clickable(onClick = onOpenControls)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (autopilotEnabled) EmeraldOnline else TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (autopilotEnabled) {
                                if (isOnline) "Autopilot • Online" else "Autopilot • Offline"
                            } else {
                                "Autopilot Paused"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (autopilotEnabled) EmeraldOnline else TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArcReactorOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier
) {
    val active = isListening || isSpeaking || isThinking
    val infinite = rememberInfiniteTransition(label = "arc_reactor")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 2400 else 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 480 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = (minOf(size.width, size.height) / 2f) * 0.94f
        val dynamicBoost = if (isListening) (1f + rmsLevel * 0.22f) else 1f
        val primaryRingColor = if (isListening) StarkGold else ArcCyan

        // Outer glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryRingColor.copy(alpha = 0.42f * pulse),
                    Color.Transparent
                ),
                center = center,
                radius = outerR * 1.15f * dynamicBoost
            ),
            radius = outerR * 1.15f * dynamicBoost,
            center = center
        )

        // Outer segmented arc ring
        rotate(degrees = spin, pivot = center) {
            val arcSize = Size(outerR * 2f, outerR * 2f)
            val topLeft = Offset(center.x - outerR, center.y - outerR)
            for (angle in listOf(0f, 120f, 240f)) {
                drawArc(
                    color = primaryRingColor,
                    startAngle = angle,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Counter-rotating gold inner ring
        rotate(degrees = -spin * 1.4f, pivot = center) {
            val innerR = outerR * 0.68f
            val arcSize = Size(innerR * 2f, innerR * 2f)
            val topLeft = Offset(center.x - innerR, center.y - innerR)
            for (angle in listOf(30f, 210f)) {
                drawArc(
                    color = StarkGold.copy(alpha = 0.85f),
                    startAngle = angle,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Glowing core
        drawCircle(
            color = primaryRingColor.copy(alpha = 0.9f * pulse),
            radius = outerR * 0.36f * dynamicBoost,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.95f),
            radius = outerR * 0.16f,
            center = center
        )
    }
}

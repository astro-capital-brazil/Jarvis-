package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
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
    onSignOut: () -> Unit
) {
    Surface(
        color = HudSurface.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(1.dp, HudSurfaceBorder),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArcReactorOrb(
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isThinking = isThinking,
                        rmsLevel = rmsLevel,
                        modifier = Modifier.size(46.dp)
                    )
                    Column {
                        Text(
                            text = "J.A.R.V.I.S.",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ArcCyan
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
                            color = statusColor
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (showSideToggleButtons) {
                        IconButton(
                            onClick = onOpenControls,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_controls_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Open Phone Controls",
                                tint = ArcCyan
                            )
                        }

                        IconButton(
                            onClick = onOpenSchedule,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_schedule_button")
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
                                    tint = StarkGold
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenMemory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "Jarvis Memory",
                            tint = ArcCyan
                        )
                    }

                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = if (isMuted) "Unmute Jarvis Voice" else "Mute Jarvis Voice",
                            tint = if (isMuted) TextSecondary else EmeraldOnline
                        )
                    }

                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign Out",
                            tint = TextSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudSurfaceBorder, RoundedCornerShape(50))
                        .clickable(onClick = onToggleVoiceGender)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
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
                        color = StarkGold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ArcCyan.copy(alpha = 0.12f))
                        .border(1.dp, ArcCyan.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = activeMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan
                    )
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

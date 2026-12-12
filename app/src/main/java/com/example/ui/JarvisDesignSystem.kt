package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ObsidianBlack

/**
 * Professional 3D Tactile Button for Main Action Buttons in Jarvis.
 * Features 3D gradient shading (top highlight, bottom shadow) and tactile press scaling.
 */
@Composable
fun Jarvis3DButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = ArcCyan,
    cornerRadius: Dp = 16.dp,
    height: Dp = 54.dp,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (isPressed) 0.97f else 1f, label = "button_3d_scale")

    val brush = Brush.verticalGradient(
        colors = listOf(
            color.copy(alpha = 1f),
            color.copy(alpha = 0.82f),
            color.copy(alpha = 0.68f)
        )
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        color = Color.Transparent,
        modifier = modifier
            .height(height)
            .scale(scale)
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
            .border(
                BorderStroke(
                    1.5.dp,
                    Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.5f), color.copy(alpha = 0.2f), ObsidianBlack.copy(alpha = 0.8f))
                    )
                ),
                RoundedCornerShape(cornerRadius)
            ),
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            content = content
        )
    }
}

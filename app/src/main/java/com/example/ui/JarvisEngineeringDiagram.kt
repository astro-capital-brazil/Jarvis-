package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary

@Composable
fun JarvisEngineeringDiagram(
    title: String,
    systemType: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianBlack)
            .border(1.dp, StarkGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            Text(text = description, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(HudSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height

                    when (systemType) {
                        "thermodynamic_cycle" -> {
                            val p1 = Offset(w * 0.2f, h * 0.8f)
                            val p2 = Offset(w * 0.2f, h * 0.3f)
                            val p3 = Offset(w * 0.8f, h * 0.3f)
                            val p4 = Offset(w * 0.7f, h * 0.8f)

                            drawRect(color = ArcCyan.copy(alpha = 0.15f), topLeft = Offset(w * 0.2f, h * 0.3f), size = Size(w * 0.6f, h * 0.5f))
                            drawLine(ArcCyan, p1, p2, strokeWidth = 3f)
                            drawLine(StarkGold, p2, p3, strokeWidth = 3f)
                            drawLine(ArcCyan, p3, p4, strokeWidth = 3f)
                            drawLine(StarkGold, p4, p1, strokeWidth = 3f)

                            drawCircle(StarkGold, radius = 5f, center = p1)
                            drawCircle(StarkGold, radius = 5f, center = p2)
                            drawCircle(StarkGold, radius = 5f, center = p3)
                            drawCircle(StarkGold, radius = 5f, center = p4)
                        }
                        "fluid_pipe" -> {
                            drawRect(color = Color.DarkGray.copy(alpha = 0.3f), topLeft = Offset(20f, h * 0.25f), size = Size(w - 40f, h * 0.5f), style = Stroke(2f))
                            val centerY = h * 0.5f
                            drawLine(ArcCyan, Offset(40f, centerY), Offset(w - 40f, centerY), strokeWidth = 2f)
                            for (x in 60.until((w - 60).toInt()).step(30)) {
                                val speed = 35f * (1f - ((x - w/2f)/(w/2f)).let { it * it })
                                drawLine(StarkGold, Offset(x.toFloat(), centerY - speed), Offset(x.toFloat(), centerY + speed), strokeWidth = 2f)
                            }
                        }
                        else -> {
                            drawLine(StarkGold, Offset(40f, h * 0.5f), Offset(w - 40f, h * 0.5f), strokeWidth = 4f)
                            drawCircle(ArcCyan, 6f, Offset(40f, h * 0.5f))
                            drawCircle(ArcCyan, 6f, Offset(w - 40f, h * 0.5f))
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(40f, h * 0.5f)
                                quadraticBezierTo(w / 2f, h * 0.8f, w - 40f, h * 0.5f)
                            }
                            drawPath(path, ArcCyan, style = Stroke(3f))
                        }
                    }
                }
            }
        }
    }
}

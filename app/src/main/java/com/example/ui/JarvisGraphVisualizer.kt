package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun JarvisGraphVisualizer(
    title: String,
    formula: String,
    points: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianBlack)
            .border(1.dp, ArcCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = StarkGold, fontWeight = FontWeight.Bold)
            Text(text = "Function: $formula", style = MaterialTheme.typography.labelSmall, color = ArcCyan)
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(HudSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val width = size.width
                    val height = size.height

                    val minX = points.minOf { it.first }
                    val maxX = points.maxOf { it.first }
                    val minY = points.minOf { it.second }
                    val maxY = points.maxOf { it.second }

                    val rangeX = (maxX - minX).coerceAtLeast(1e-5f)
                    val rangeY = (maxY - minY).coerceAtLeast(1e-5f)

                    val gridColor = Color.DarkGray.copy(alpha = 0.4f)
                    for (i in 1..4) {
                        val gx = width * (i / 5f)
                        drawLine(gridColor, Offset(gx, 0f), Offset(gx, height), strokeWidth = 1f)
                        val gy = height * (i / 5f)
                        drawLine(gridColor, Offset(0f, gy), Offset(width, gy), strokeWidth = 1f)
                    }

                    val mappedPoints = points.map { (x, y) ->
                        val px = ((x - minX) / rangeX) * (width - 24f) + 12f
                        val py = height - (((y - minY) / rangeY) * (height - 24f) + 12f)
                        Offset(px, py)
                    }

                    val path = Path().apply {
                        if (mappedPoints.isNotEmpty()) {
                            moveTo(mappedPoints.first().x, mappedPoints.first().y)
                            for (p in mappedPoints.drop(1)) {
                                lineTo(p.x, p.y)
                            }
                        }
                    }

                    drawPath(
                        path = path,
                        color = ArcCyan,
                        style = Stroke(width = 3f)
                    )

                    for (p in mappedPoints) {
                        drawCircle(color = StarkGold, radius = 3.5f, center = p)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            RowTextInfo(minX = points.minOf { it.first }, maxX = points.maxOf { it.first }, minY = points.minOf { it.second }, maxY = points.maxOf { it.second })
        }
    }
}

@Composable
private fun RowTextInfo(minX: Float, maxX: Float, minY: Float, maxY: Float) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
    ) {
        Text("X: [${String.format(Locale.US, "%.1f", minX)} to ${String.format(Locale.US, "%.1f", maxX)}]", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text("Y: [${String.format(Locale.US, "%.1f", minY)} to ${String.format(Locale.US, "%.1f", maxY)}]", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

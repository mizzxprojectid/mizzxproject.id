package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.overlay.FpsMetrics
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

/**
 * Draggable in-app floating FPS HUD rendered over Mizzx PRIME with zero special permissions.
 */
@Composable
fun InAppFpsOverlay(
    metrics: FpsMetrics,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(160f) }

    val target = metrics.refreshRateHz.coerceAtLeast(30)
    val accentColor = when {
        metrics.fps == 0 -> MaterialTheme.colorScheme.secondary
        metrics.fps >= (target * 0.85f) -> MaterialTheme.colorScheme.primary
        metrics.fps >= (target * 0.55f) -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    Box(
        modifier = modifier
            .statusBarsPadding()
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .testTag("in_app_fps_overlay")
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.75f)),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (metrics.fps > 0) "${metrics.fps} FPS" else "-- FPS",
                            style = TextStyle(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = accentColor
                            )
                        )
                    }
                    Text(
                        text = "${"%.1f".format(metrics.frameTimeMs)}ms • ${metrics.refreshRateHz}Hz • ${metrics.sourceLabel}",
                        style = TextStyle(
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }

                if (metrics.history.size >= 2) {
                    FpsMiniSparkline(
                        history = metrics.history,
                        maxFps = target,
                        barColor = accentColor,
                        modifier = Modifier
                            .width(44.dp)
                            .height(22.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("close_in_app_fps_overlay")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup FPS overlay",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FpsMiniSparkline(
    history: List<Int>,
    maxFps: Int,
    barColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (history.isEmpty()) return@Canvas
        val count = history.size
        val gap = 1.5.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val ceiling = maxFps.coerceAtLeast(30).toFloat()

        history.forEachIndexed { index, value ->
            val ratio = (value / ceiling).coerceIn(0.1f, 1f)
            val barHeight = size.height * ratio
            val x = index * (barWidth + gap)
            val y = size.height - barHeight
            drawRoundRect(
                color = barColor.copy(alpha = 0.35f + 0.65f * ratio),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

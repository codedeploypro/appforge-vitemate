package com.example.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AudioVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    barCount: Int = 34
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audio_visualizer")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "visualizer_phase"
    )
    val effectivePhase = if (isPlaying) phase else 0.9f

    // Static envelope weights matching the organic peaks in the design mockup
    val envelope = listOf(
        0.18f, 0.24f, 0.35f, 0.28f, 0.54f, 0.78f, 0.94f, 0.68f, 0.46f, 0.32f,
        0.22f, 0.45f, 0.72f, 0.96f, 0.82f, 0.56f, 0.35f, 0.25f, 0.20f, 0.36f,
        0.58f, 0.86f, 0.65f, 0.80f, 0.44f, 0.28f, 0.42f, 0.64f, 0.76f, 0.52f,
        0.34f, 0.26f, 0.20f, 0.16f
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val count = barCount.coerceAtLeast(12)
        val slotWidth = size.width / count.toFloat()
        val barWidth = (slotWidth * 0.46f).coerceIn(3.dp.toPx(), 6.dp.toPx())
        val maxH = size.height * 0.92f
        val minH = 4.dp.toPx()
        val bottomY = size.height

        for (i in 0 until count) {
            val baseWeight = envelope[i % envelope.size]
            val pulse = if (isPlaying) {
                0.42f + 0.58f * abs(sin(effectivePhase + i * 0.42f))
            } else {
                0.55f
            }
            val barH = (maxH * baseWeight * pulse).coerceAtLeast(minH)
            val progressRatio = i.toFloat() / (count - 1).coerceAtLeast(1).toFloat()
            val barColor = when {
                progressRatio < 0.33f -> PlayerPalette.VividViolet
                progressRatio < 0.66f -> PlayerPalette.NeonPurple
                else -> PlayerPalette.BrightAzure
            }
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        barColor,
                        barColor.copy(alpha = 0.65f)
                    )
                ),
                topLeft = Offset(x, bottomY - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

package com.example.ui.player

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun AudioArtwork(
    isPlaying: Boolean,
    albumArt: Bitmap? = null,
    ringSize: Dp = 186.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audio_artwork_anim")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = if (isPlaying) 1.045f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "artwork_pulse"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "side_wave_phase"
    )

    val effectiveAngle = if (isPlaying) ringRotation else 35f
    val effectivePhase = if (isPlaying) wavePhase else 0.7f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ringSize + 44.dp),
        contentAlignment = Alignment.Center
    ) {
        // Flowing neon ribbons + symmetrical side bars behind the ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val ringRadiusPx = (ringSize / 2f).toPx()

            // Flowing wave ribbons across the artwork width
            for (waveIdx in 0..3) {
                val path = Path()
                val amp = (14f + waveIdx * 8f).dp.toPx() * if (isPlaying) 1f else 0.65f
                val step = 18f
                var x = 0f
                while (x <= size.width) {
                    val normX = (x / size.width.coerceAtLeast(1f)) * 2f * PI.toFloat()
                    val yOffset = sin(normX * 1.4f + effectivePhase + waveIdx * 0.65f) * amp
                    val y = cy + yOffset
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += step
                }
                val waveColor = if (waveIdx % 2 == 0) {
                    PlayerPalette.VividViolet.copy(alpha = 0.16f)
                } else {
                    PlayerPalette.BrightAzure.copy(alpha = 0.16f)
                }
                drawPath(
                    path = path,
                    color = waveColor,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Symmetrical glowing bars flanking Left (Purple) & Right (Electric Blue)
            val barCount = 5
            val barWidth = 5.5.dp.toPx()
            val barGap = 9.dp.toPx()
            val maxBarHalfH = 44.dp.toPx()
            val baseHeights = listOf(0.85f, 0.58f, 0.95f, 0.64f, 0.38f)

            for (i in 0 until barCount) {
                val animFactor = if (isPlaying) {
                    0.55f + 0.45f * kotlin.math.abs(sin(effectivePhase + i * 0.85f))
                } else {
                    0.72f
                }
                val barHeight = maxBarHalfH * 2f * baseHeights[i] * animFactor

                val leftX = cx - ringRadiusPx - 20.dp.toPx() - i * barGap - barWidth
                if (leftX > 8.dp.toPx()) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                PlayerPalette.VividViolet.copy(alpha = 0.92f),
                                PlayerPalette.NeonPurple.copy(alpha = 0.65f)
                            )
                        ),
                        topLeft = Offset(leftX, cy - barHeight / 2f),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }

                val rightX = cx + ringRadiusPx + 20.dp.toPx() + i * barGap
                if (rightX + barWidth < size.width - 8.dp.toPx()) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                PlayerPalette.BrightAzure.copy(alpha = 0.92f),
                                PlayerPalette.ElectricBlue.copy(alpha = 0.65f)
                            )
                        ),
                        topLeft = Offset(rightX, cy - barHeight / 2f),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            // Outer Ambient Neon Glow around ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        PlayerPalette.NeonPurple.copy(alpha = 0.34f),
                        PlayerPalette.ElectricBlue.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = ringRadiusPx * 1.38f
                ),
                center = Offset(cx, cy),
                radius = ringRadiusPx * 1.38f
            )

            // Rotating Purple -> Electric Blue Neon Border Ring
            rotate(degrees = effectiveAngle, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = PlayerPalette.RingSweepGradient,
                    radius = ringRadiusPx,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.5.dp.toPx())
                )
            }
        }

        // Inner Circular Disc (Embedded Album Art OR Glowing Music Note Icon)
        Box(
            modifier = Modifier
                .scale(pulse)
                .size(ringSize - 14.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1D1B4B),
                            Color(0xFF0E122B),
                            Color(0xFF070918)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (albumArt != null) {
                Image(
                    bitmap = albumArt.asImageBitmap(),
                    contentDescription = "Audio album artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = "Audio artwork",
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(ringSize * 0.44f)
                )
            }
        }
    }
}

package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object PlayerPalette {
    val DeepBlack = Color(0xFF05060F)
    val DeepNavy = Color(0xFF0A0D1E)
    val NavySurface = Color(0xFF11152D)
    val GlassFill = Color(0xCC111633)
    val GlassPillFill = Color(0xB3161C3D)
    val GlassBorder = Color(0x389DB2FF)
    val CircleBtnFill = Color(0xB3141936)
    val CircleBtnBorder = Color(0x2EFFFFFF)

    val NeonPurple = Color(0xFF8B5CF6)
    val VividViolet = Color(0xFFA855F7)
    val ElectricBlue = Color(0xFF2563EB)
    val BrightAzure = Color(0xFF38BDF8)
    val CyanAccent = Color(0xFF22D3EE)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFB3C0D9)
    val TextMuted = Color(0xFF7D8BAE)

    val PurpleBlueGradient = Brush.linearGradient(
        colors = listOf(VividViolet, NeonPurple, ElectricBlue)
    )
    val HorizontalTrackGradient = Brush.horizontalGradient(
        colors = listOf(VividViolet, NeonPurple, BrightAzure)
    )
    val RingSweepGradient = Brush.sweepGradient(
        colors = listOf(
            VividViolet,
            ElectricBlue,
            BrightAzure,
            NeonPurple,
            VividViolet
        )
    )
}

@Composable
fun PlayerAmbientBackdrop(
    modifier: Modifier = Modifier,
    showBottomRibbons: Boolean = true,
    showCenterGlow: Boolean = true
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        PlayerPalette.DeepBlack,
                        PlayerPalette.DeepNavy,
                        PlayerPalette.DeepBlack
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle top-left purple glow & top-right blue glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        PlayerPalette.NeonPurple.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.2f, h * 0.08f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.2f, h * 0.08f),
                radius = w * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        PlayerPalette.ElectricBlue.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.85f, h * 0.14f),
                    radius = w * 0.6f
                ),
                center = Offset(w * 0.85f, h * 0.14f),
                radius = w * 0.6f
            )

            if (showCenterGlow) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PlayerPalette.NeonPurple.copy(alpha = 0.18f),
                            PlayerPalette.ElectricBlue.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, h * 0.34f),
                        radius = w * 0.72f
                    ),
                    center = Offset(w * 0.5f, h * 0.34f),
                    radius = w * 0.72f
                )
            }

            if (showBottomRibbons) {
                // Soft wave ribbons at bottom edge matching the design mockup
                val wavePath1 = Path().apply {
                    moveTo(0f, h * 0.91f)
                    cubicTo(w * 0.28f, h * 0.84f, w * 0.62f, h * 1.01f, w, h * 0.90f)
                }
                val wavePath2 = Path().apply {
                    moveTo(0f, h * 0.95f)
                    cubicTo(w * 0.35f, h * 1.02f, w * 0.68f, h * 0.86f, w, h * 0.96f)
                }
                drawPath(
                    path = wavePath1,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            PlayerPalette.VividViolet.copy(alpha = 0.35f),
                            PlayerPalette.ElectricBlue.copy(alpha = 0.42f),
                            PlayerPalette.BrightAzure.copy(alpha = 0.25f)
                        )
                    ),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = wavePath2,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            PlayerPalette.NeonPurple.copy(alpha = 0.25f),
                            PlayerPalette.BrightAzure.copy(alpha = 0.32f),
                            PlayerPalette.VividViolet.copy(alpha = 0.28f)
                        )
                    ),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
fun PlayerTopCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = PlayerPalette.TextPrimary,
    size: Dp = 44.dp
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = PlayerPalette.CircleBtnFill,
        border = BorderStroke(1.dp, PlayerPalette.CircleBtnBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun MediavultBrandLogo(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Gradient Rounded Play Triangle Badge
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(PlayerPalette.VividViolet, PlayerPalette.ElectricBlue, PlayerPalette.CyanAccent)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                    append("Media")
                }
                withStyle(SpanStyle(color = PlayerPalette.BrightAzure, fontWeight = FontWeight.Bold)) {
                    append("vult")
                }
            },
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                letterSpacing = (-0.2).sp
            )
        )
    }
}

@Composable
fun GlassControlContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = PlayerPalette.GlassFill,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.20f),
                    PlayerPalette.NeonPurple.copy(alpha = 0.16f)
                )
            )
        ),
        shadowElevation = 12.dp
    ) {
        Box(content = content)
    }
}

@Composable
fun GlassSecondaryPill(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = PlayerPalette.GlassPillFill,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Box(content = content)
    }
}

@Composable
fun PlayerTransportButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    buttonSize: Dp = 46.dp,
    iconSize: Dp = 23.dp
) {
    val bgBrush = if (active) {
        Brush.linearGradient(
            colors = listOf(
                PlayerPalette.NeonPurple.copy(alpha = 0.45f),
                PlayerPalette.ElectricBlue.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }
    val borderColor = when {
        active -> PlayerPalette.BrightAzure.copy(alpha = 0.7f)
        enabled -> Color.White.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.05f)
    }
    val iconTint = when {
        active -> Color.White
        enabled -> PlayerPalette.TextPrimary
        else -> PlayerPalette.TextMuted.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(buttonSize)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun PlayerPrimaryPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 66.dp
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = PlayerPalette.NeonPurple,
                spotColor = PlayerPalette.ElectricBlue
            )
            .clip(CircleShape)
            .background(PlayerPalette.PurpleBlueGradient)
            .border(1.5.dp, Color.White.copy(alpha = 0.32f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = Color.White,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun GradientSeekBar(
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackHeight: Dp = 4.dp,
    thumbRadius: Dp = 7.dp
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val displayFraction = if (isDragging) dragFraction else progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeekFraction(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeekFraction(dragFraction)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = fraction
                        onSeekFraction(fraction)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val hPx = trackHeight.toPx()
            val yCenter = size.height / 2f
            val thumbR = thumbRadius.toPx()
            val usableWidth = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + displayFraction * usableWidth

            // Inactive Track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.16f),
                topLeft = Offset(thumbR, yCenter - hPx / 2f),
                size = Size(usableWidth, hPx),
                cornerRadius = CornerRadius(hPx / 2f, hPx / 2f)
            )

            // Active Purple -> Electric Blue Track
            if (displayFraction > 0f) {
                drawRoundRect(
                    brush = PlayerPalette.HorizontalTrackGradient,
                    topLeft = Offset(thumbR, yCenter - hPx / 2f),
                    size = Size((thumbX - thumbR).coerceAtLeast(0f), hPx),
                    cornerRadius = CornerRadius(hPx / 2f, hPx / 2f)
                )
            }

            // Soft Thumb Halo
            drawCircle(
                color = PlayerPalette.BrightAzure.copy(alpha = 0.28f),
                radius = thumbR * 1.75f,
                center = Offset(thumbX, yCenter)
            )
            // Primary Glowing Thumb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, PlayerPalette.ElectricBlue),
                    center = Offset(thumbX, yCenter),
                    radius = thumbR
                ),
                radius = thumbR,
                center = Offset(thumbX, yCenter)
            )
        }
    }
}

@Composable
fun CompactVolumeControl(
    volumeFraction: Float,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (volumeFraction <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = "Volume",
            tint = PlayerPalette.TextPrimary,
            modifier = Modifier
                .size(20.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onVolumeChange(if (volumeFraction <= 0.01f) 0.6f else 0f)
                }
        )
        GradientSeekBar(
            progress = volumeFraction,
            onSeekFraction = onVolumeChange,
            trackHeight = 3.5.dp,
            thumbRadius = 5.5.dp,
            modifier = Modifier
                .weight(1f)
                .testTag("player_volume_slider")
        )
    }
}

@Composable
fun SecondaryPanelAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    compactLabel: Boolean = true
) {
    val tint = if (active) PlayerPalette.BrightAzure else PlayerPalette.TextPrimary
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        if (compactLabel && label.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (active) PlayerPalette.BrightAzure else PlayerPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassVerticalDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(1.dp)
            .height(22.dp)
            .background(Color.White.copy(alpha = 0.14f))
    )
}

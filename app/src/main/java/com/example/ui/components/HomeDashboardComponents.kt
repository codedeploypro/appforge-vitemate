package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.BookmarkEntity
import com.example.data.local.DownloadItemEntity
import com.example.data.model.MediaType
import com.example.ui.theme.BrightAzure
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MediaVaultGradients
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.VividPurple
import com.example.util.FormatUtils
import java.io.File

@Composable
fun HomeAmbientBackground(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "home_bg_glow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bg_pulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ObsidianBg,
                        Color(0xFF0A0E22),
                        ObsidianBg
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VividPurple.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.15f, h * 0.08f),
                    radius = w * 0.65f * glowPulse
                ),
                center = Offset(w * 0.15f, h * 0.08f),
                radius = w * 0.65f * glowPulse
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ElectricBlue.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.22f),
                    radius = w * 0.58f * glowPulse
                ),
                center = Offset(w * 0.88f, h * 0.22f),
                radius = w * 0.58f * glowPulse
            )
        }
    }
}

@Composable
fun HomeBrandTopBar(
    adBlockEnabled: Boolean,
    blockedAdsCount: Int,
    tabCount: Int,
    activeQueueCount: Int,
    onOpenTabs: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "adblock_pulse")
    val shieldAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_alpha"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Menu / Tabs button
        Box {
            Surface(
                onClick = onOpenTabs,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .testTag("browser_tabs_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Browser tabs ($tabCount)",
                        tint = TextPrimaryDark,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            if (tabCount > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(NeonViolet),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tabCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // Center-Left: Mediavult Logo & Tagline
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .shadow(8.dp, RoundedCornerShape(10.dp), ambientColor = VividPurple, spotColor = ElectricBlue)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MediaVaultGradients.PrimaryAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                            append("Media")
                        }
                        withStyle(SpanStyle(color = BrightAzure, fontWeight = FontWeight.Bold)) {
                            append("vult")
                        }
                    },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp,
                        letterSpacing = (-0.3).sp
                    ),
                    maxLines = 1
                )
                Text(
                    text = "Download • Play • Enjoy",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right: Glowing Ad-Block ON Pill + Downloads Tray Button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onToggleAdBlock,
                shape = RoundedCornerShape(14.dp),
                color = if (adBlockEnabled) {
                    EmeraldSuccess.copy(alpha = 0.14f)
                } else {
                    ObsidianCard.copy(alpha = 0.8f)
                },
                border = BorderStroke(
                    1.dp,
                    if (adBlockEnabled) EmeraldSuccess.copy(alpha = shieldAlpha) else Color.White.copy(alpha = 0.14f)
                ),
                modifier = Modifier
                    .height(42.dp)
                    .testTag("ad_block_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = if (adBlockEnabled) "Ad Block ON ($blockedAdsCount)" else "Ad Block OFF",
                        tint = if (adBlockEnabled) EmeraldSuccess else TextSecondaryDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Ad",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = if (adBlockEnabled) EmeraldSuccess else TextSecondaryDark
                        )
                        Text(
                            text = if (adBlockEnabled) "Block ON" else "Block OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = if (adBlockEnabled) Color.White else TextSecondaryDark
                        )
                    }
                }
            }

            Box {
                Surface(
                    onClick = onOpenDownloads,
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianCard.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .testTag("header_downloads_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Open Downloads",
                            tint = BrightAzure,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (activeQueueCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(VividPurple),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeQueueCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeGlassSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitUrlOrSearch: () -> Unit,
    onPasteButtonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pasteInteraction = remember { MutableInteractionSource() }
    val pastePressed by pasteInteraction.collectIsPressedAsState()
    val pasteScale by animateFloatAsState(
        targetValue = if (pastePressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "paste_btn_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ObsidianCard.copy(alpha = 0.88f),
            border = BorderStroke(
                1.dp,
                Brush.horizontalGradient(
                    colors = listOf(
                        VividPurple.copy(alpha = 0.45f),
                        ElectricBlue.copy(alpha = 0.35f)
                    )
                )
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TextSecondaryDark,
                    modifier = Modifier.size(20.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search or paste link…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondaryDark.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TextPrimaryDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        cursorBrush = SolidColor(BrightAzure),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onSubmitUrlOrSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("browser_url_field")
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = TextSecondaryDark,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Glowing Purple-to-Blue Square Paste Action Button
        Box(
            modifier = Modifier
                .scale(pasteScale)
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = VividPurple,
                    spotColor = ElectricBlue
                )
                .clip(RoundedCornerShape(16.dp))
                .background(MediaVaultGradients.PrimaryAccent)
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = pasteInteraction,
                    indication = null,
                    onClick = onPasteButtonClick
                )
                .testTag("home_paste_icon_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = "Paste link and download",
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimatedHeroDownloaderCard(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onPasteLinkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hero_card_anim")
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -4f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clapper_float"
    )
    val haloRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "clapper_halo_spin"
    )
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cta_shimmer"
    )

    val ctaInteraction = remember { MutableInteractionSource() }
    val ctaPressed by ctaInteraction.collectIsPressedAsState()
    val ctaScale by animateFloatAsState(
        targetValue = if (ctaPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "hero_cta_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = VividPurple.copy(alpha = 0.45f),
                spotColor = ElectricBlue.copy(alpha = 0.45f)
            ),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                colors = listOf(
                    VividPurple.copy(alpha = 0.7f),
                    BrightAzure.copy(alpha = 0.55f)
                )
            )
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MediaVaultGradients.HeroSurface)
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                lineHeight = 26.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = TextSecondaryDark,
                            maxLines = 2
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroFormatChip(icon = Icons.Rounded.Hd, text = "1080p HD", tint = BrightAzure)
                            HeroFormatChip(icon = Icons.Rounded.PlayArrow, text = "MP4", tint = NeonViolet)
                            HeroFormatChip(icon = Icons.Rounded.MusicNote, text = "MP3", tint = BrightAzure)
                        }
                    }

                    // Animated 3D-Style Clapperboard + Orbiting Rings + Download Badge
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .offset(y = floatOffset.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val radius = size.minDimension * 0.44f

                            // Outer glowing neon halo
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        VividPurple.copy(alpha = 0.34f),
                                        ElectricBlue.copy(alpha = 0.22f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy),
                                    radius = radius * 1.35f
                                ),
                                center = Offset(cx, cy),
                                radius = radius * 1.35f
                            )

                            // Rotating swept orbital rings
                            rotate(degrees = haloRotation, pivot = Offset(cx, cy)) {
                                drawOval(
                                    brush = Brush.sweepGradient(
                                        listOf(VividPurple, BrightAzure, Color.Transparent, VividPurple)
                                    ),
                                    topLeft = Offset(cx - radius * 1.1f, cy - radius * 0.42f),
                                    size = Size(radius * 2.2f, radius * 0.84f),
                                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            rotate(degrees = -haloRotation * 0.7f, pivot = Offset(cx, cy)) {
                                drawOval(
                                    brush = Brush.sweepGradient(
                                        listOf(BrightAzure, VividPurple, Color.Transparent, BrightAzure)
                                    ),
                                    topLeft = Offset(cx - radius * 0.96f, cy - radius * 0.34f),
                                    size = Size(radius * 1.92f, radius * 0.68f),
                                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        // Clapperboard glass card
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = VividPurple)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF1F2758), Color(0xFF0E1330))
                                    )
                                )
                                .border(1.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        // Floating Download Badge at Bottom-Right
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = (-2).dp, y = (-4).dp)
                                .size(38.dp)
                                .shadow(10.dp, CircleShape, ambientColor = BrightAzure)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(BrightAzure, ElectricBlue))
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Shimmering Full-Width Gradient CTA Button
                Box(
                    modifier = Modifier
                        .scale(ctaScale)
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(12.dp, RoundedCornerShape(25.dp), ambientColor = VividPurple, spotColor = ElectricBlue)
                        .clip(RoundedCornerShape(25.dp))
                        .background(MediaVaultGradients.HorizontalAccent)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(25.dp))
                        .clickable(
                            interactionSource = ctaInteraction,
                            indication = null,
                            onClick = onPasteLinkClick
                        )
                        .testTag("home_paste_link_button"),
                    contentAlignment = Alignment.Center
                ) {
                    // Animated shimmer sweep overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bandW = size.width * 0.28f
                        val startX = shimmerProgress * size.width - bandW
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                startX = startX,
                                endX = startX + bandW
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = ctaLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFormatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF192046).copy(alpha = 0.85f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PopularSitesSection(
    bookmarks: List<BookmarkEntity>,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onLongPressBookmark: (BookmarkEntity) -> Unit,
    onAddBookmarkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAllSites by remember { mutableStateOf(false) }

    // Order the 12 core social & video platforms cleanly first so they match the 4x3 grid in the mockup
    val preferredOrder = listOf(
        "tiktok", "youtube", "facebook", "instagram",
        "likee", "snack", "dailymotion", "pinterest",
        "twitter", "telegram", "whatsapp", "vimeo"
    )
    val orderedBookmarks = remember(bookmarks) {
        bookmarks.sortedWith(compareBy<BookmarkEntity> { item ->
            val t = item.title.lowercase()
            val idx = preferredOrder.indexOfFirst { key -> t.contains(key) || item.url.lowercase().contains(key) }
            if (idx >= 0) idx else 100
        }.thenBy { it.id })
    }
    val visibleBookmarks = if (showAllSites) orderedBookmarks else orderedBookmarks.take(12)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = Color(0xFFFF8A00),
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "Popular Sites",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimaryDark
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showAllSites) {
                    Surface(
                        onClick = onAddBookmarkClick,
                        shape = RoundedCornerShape(10.dp),
                        color = NeonViolet.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("add_bookmark_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Site", tint = BrightAzure, modifier = Modifier.size(14.dp))
                            Text("Add", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrightAzure)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAllSites = !showAllSites }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("popular_sites_view_all"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (showAllSites) "Show Less" else "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = BrightAzure
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = BrightAzure,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Fixed 4-column glass tile rows inside LazyColumn item (zero nested scroll conflict)
        val rows = remember(visibleBookmarks) { visibleBookmarks.chunked(4) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { bookmark ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val tileScale by animateFloatAsState(
                            targetValue = if (pressed) 0.93f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "site_tile_scale"
                        )

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianCard.copy(alpha = 0.86f),
                            border = BorderStroke(
                                1.dp,
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        NeonViolet.copy(alpha = 0.14f)
                                    )
                                )
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .scale(tileScale)
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onOpenBookmark(bookmark) },
                                    onLongClick = { onLongPressBookmark(bookmark) }
                                )
                                .testTag("bookmark_card_${bookmark.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                PlatformBrandBadge(bookmark = bookmark)
                                Text(
                                    text = bookmark.title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = TextPrimaryDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformBrandBadge(bookmark: BookmarkEntity) {
    val key = "${bookmark.title} ${bookmark.url}".lowercase()
    when {
        key.contains("tiktok") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0F))
                    .border(1.dp, Color(0xFF25F4EE).copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = bookmark.title,
                    tint = Color(0xFF25F4EE),
                    modifier = Modifier.offset(x = (-1).dp, y = (-1).dp).size(22.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFFFE2C55),
                    modifier = Modifier.offset(x = 1.dp, y = 1.dp).size(22.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        key.contains("youtube") -> {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFFF0000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = bookmark.title,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        key.contains("facebook") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1877F2)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "f",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        key.contains("instagram") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF833AB4), Color(0xFFFD1D1D), Color(0xFFFCAF45))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    drawRoundRect(
                        color = Color.White,
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.23f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 1.5.dp.toPx(),
                        center = Offset(size.width * 0.76f, size.height * 0.24f)
                    )
                }
            }
        }
        key.contains("likee") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1B1330)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = bookmark.title,
                    tint = Color(0xFFFF3D7F),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        key.contains("snack") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFC107)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF141414)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = bookmark.title,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        key.contains("dailymotion") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0066DC)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "d",
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        key.contains("pinterest") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE60023)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "P",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        key.contains("twitter") || key.contains("x.com") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0F1419))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "𝕏",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        key.contains("telegram") || key.contains("t.me") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2AABEE)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = bookmark.title,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        key.contains("whatsapp") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF25D366)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.42f,
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.16f
                    )
                }
            }
        }
        key.contains("vimeo") -> {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1AB7EA)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "v",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        else -> {
            val catColor = when (bookmark.category) {
                "Audio" -> BrightAzure
                "Video", "Social" -> NeonViolet
                else -> EmeraldSuccess
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(catColor.copy(alpha = 0.22f))
                    .border(1.dp, catColor.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (bookmark.category) {
                        "Audio" -> Icons.Rounded.MusicNote
                        "Video", "Social" -> Icons.Rounded.Videocam
                        else -> Icons.Rounded.Language
                    },
                    contentDescription = bookmark.title,
                    tint = catColor,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
fun QuickAccessSection(
    onMusicDownloadClick: () -> Unit,
    onVideoDownloadClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = Color(0xFFFACC15),
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "Quick Access",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimaryDark
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onMoreClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "More",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrightAzure
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = BrightAzure,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickAccessCard(
                title = "Music\nDownload",
                icon = Icons.Rounded.MusicNote,
                brush = MediaVaultGradients.MusicCard,
                borderColor = VividPurple.copy(alpha = 0.65f),
                onClick = onMusicDownloadClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_access_music")
            )
            QuickAccessCard(
                title = "Video\nDownload",
                icon = Icons.Rounded.VideoLibrary,
                brush = MediaVaultGradients.VideoCard,
                borderColor = BrightAzure.copy(alpha = 0.65f),
                onClick = onVideoDownloadClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_access_video")
            )
        }
    }
}

@Composable
private fun QuickAccessCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    brush: Brush,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "quick_card_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(brush)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp
                    ),
                    color = Color.White,
                    maxLines = 2
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun RecentDownloadsSection(
    recentItems: List<DownloadItemEntity>,
    onPlayItem: (Long) -> Unit,
    onSeeAllClick: () -> Unit,
    onPasteLinkClick: () -> Unit,
    onShareItem: (DownloadItemEntity) -> Unit,
    onOpenWithItem: (DownloadItemEntity) -> Unit,
    onDeleteItem: (DownloadItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = BrightAzure,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "Recent Downloads",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimaryDark
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSeeAllClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("recent_downloads_see_all"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "See All",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrightAzure
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = BrightAzure,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        if (recentItems.isEmpty()) {
            Surface(
                onClick = onPasteLinkClick,
                shape = RoundedCornerShape(18.dp),
                color = ObsidianCard.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeonViolet.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = BrightAzure)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No completed downloads yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Tap any site above or paste a link to save HD video & audio offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            maxLines = 2
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                recentItems.take(3).forEach { item ->
                    RecentDownloadCard(
                        item = item,
                        onPlay = { onPlayItem(item.id) },
                        onShare = { onShareItem(item) },
                        onOpenWith = { onOpenWithItem(item) },
                        onDelete = { onDeleteItem(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentDownloadCard(
    item: DownloadItemEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val sizeText = FormatUtils.formatBytes(item.totalBytes)

    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        color = ObsidianCard.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_download_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF28174B), Color(0xFF14244F))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                val thumbFile = item.thumbnailPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.parsedMediaType == MediaType.AUDIO) Icons.Rounded.MusicNote else Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = BrightAzure,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$sizeText • Completed",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondaryDark
                    )
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MediaVaultGradients.PrimaryAccent)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = TextSecondaryDark
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(ObsidianSurface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Open With", color = TextPrimaryDark) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = TextSecondaryDark) },
                        onClick = {
                            showMenu = false
                            onOpenWith()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Share", color = TextPrimaryDark) },
                        leadingIcon = { Icon(Icons.Rounded.Share, null, tint = TextSecondaryDark) },
                        onClick = {
                            showMenu = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = Color(0xFFF87171)) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFF87171)) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

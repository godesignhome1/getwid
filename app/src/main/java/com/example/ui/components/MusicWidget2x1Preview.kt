package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BackdropPreset
import com.example.model.FrameStyle
import com.example.model.PlaybackUiState
import com.example.model.WidgetConfig
import com.example.model.WidgetLayoutStyle
import com.example.model.formatRemainingTime
import com.example.model.formatTrackTime
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PlusJakartaSansFamily

/**
 * Atmospheric blurred wallpaper stage showcasing the interactive 2:1 Music Widget.
 * Echoes the warm amber-and-charcoal bokeh aesthetic from the user's reference mockup.
 */
@Composable
fun AmbientWallpaperStage(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stageShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(stageShape)
            .drawBehind {
                when (config.backdropPreset) {
                    BackdropPreset.AMBER_DUSK -> {
                        drawRect(Color(0xFF2B221E))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xCC9A481E), Color.Transparent),
                                center = Offset(size.width * 0.14f, size.height * 0.12f),
                                radius = size.maxDimension * 0.68f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xC4B45E2A), Color.Transparent),
                                center = Offset(size.width * 0.88f, size.height * 0.90f),
                                radius = size.maxDimension * 0.66f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x88605854), Color.Transparent),
                                center = Offset(size.width * 0.78f, size.height * 0.18f),
                                radius = size.maxDimension * 0.55f
                            )
                        )
                    }
                    BackdropPreset.GRAPHITE_STUDIO -> {
                        drawRect(Color(0xFF1A1A1C))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x994A4A52), Color.Transparent),
                                center = Offset(size.width * 0.2f, size.height * 0.2f),
                                radius = size.maxDimension * 0.75f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x8835302D), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.85f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                    BackdropPreset.MIDNIGHT_BLUE -> {
                        drawRect(Color(0xFF111927))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xBB234678), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.15f),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xAA6A385C), Color.Transparent),
                                center = Offset(size.width * 0.86f, size.height * 0.88f),
                                radius = size.maxDimension * 0.68f
                            )
                        )
                    }
                    BackdropPreset.WARM_SAND -> {
                        drawRect(Color(0xFFDCCDC0))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xAAEAB58D), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.20f),
                                radius = size.maxDimension * 0.7f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x99FFFFFF), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.85f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                }
            }
            .border(1.dp, Color.White.copy(alpha = 0.09f), stageShape)
            .padding(horizontal = 16.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MusicWidget2x1Card(
                state = state,
                config = config,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeek = onSeek,
                onToggleFavorite = onToggleFavorite,
                onShare = onShare,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            )
        }
    }
}

/**
 * Interactive 2:1 Music Widget styled directly after the smoked-glass rounded reference,
 * refactored cleanly for panoramic 2:1 proportions with full-bleed album art or split layout.
 */
@Composable
fun MusicWidget2x1Card(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val outerRadius = config.cornerRadiusDp.dp
    val bezelPadding = if (config.frameStyle == FrameStyle.FRAMELESS) 0.dp else 7.dp
    val innerRadius = (config.cornerRadiusDp - if (config.frameStyle == FrameStyle.FRAMELESS) 0f else 6f)
        .coerceAtLeast(14f).dp

    val outerShape = RoundedCornerShape(outerRadius)
    val innerShape = RoundedCornerShape(innerRadius)

    val outerFrameBg = when (config.frameStyle) {
        FrameStyle.SMOKED_DARK -> Color(0xFF151210).copy(alpha = (config.glassOpacity + 0.14f).coerceIn(0.45f, 0.88f))
        FrameStyle.FROSTED_LIGHT -> Color(0xFFF3ECE6).copy(alpha = (config.glassOpacity * 0.68f).coerceIn(0.24f, 0.62f))
        FrameStyle.FRAMELESS -> Color.Transparent
    }
    val outerBorderColor = when (config.frameStyle) {
        FrameStyle.SMOKED_DARK -> Color.White.copy(alpha = 0.14f)
        FrameStyle.FROSTED_LIGHT -> Color.White.copy(alpha = 0.42f)
        FrameStyle.FRAMELESS -> Color.White.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .aspectRatio(2f) // Strict 2:1 aspect ratio requested by user
            .testTag("music_widget_2x1_preview")
            .shadow(
                elevation = 24.dp,
                shape = outerShape,
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = Color.Black.copy(alpha = 0.7f)
            )
            .clip(outerShape)
            .background(outerFrameBg)
            .border(1.dp, outerBorderColor, outerShape)
            .padding(bezelPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(Color(0xFF1A1715))
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), innerShape)
        ) {
            // Background Artwork Layer
            AnimatedContent(
                targetState = Triple(
                    state.currentTrack.id,
                    config.customCoverUri,
                    state.systemCoverBitmap
                ),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "cover_crossfade"
            ) { (_, customCover, sysBitmap) ->
                CoverArtworkImage(
                    customCoverUri = customCover,
                    systemBitmap = sysBitmap,
                    embeddedBitmap = state.currentTrack.embeddedCoverBitmap,
                    resId = state.currentTrack.coverResId ?: R.drawable.img_cover_amber_soul_1795113974665,
                    contentDescription = stringResource(R.string.cd_album_cover),
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (config.layoutStyle == WidgetLayoutStyle.IMMERSIVE_2X1) {
                Immersive2x1Content(
                    state = state,
                    config = config,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onToggleFavorite = onToggleFavorite,
                    onShare = onShare
                )
            } else {
                EditorialSplit2x1Content(
                    state = state,
                    config = config,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onToggleFavorite = onToggleFavorite,
                    onShare = onShare
                )
            }
        }
    }
}

@Composable
private fun Immersive2x1Content(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit
) {
    // Top soft vignette + rich bottom scrim matching the reference mood
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color(0x55120F0E),
                    0.35f to Color.Transparent,
                    0.62f to Color(0x66120F0E),
                    1.0f to Color(0xDD0D0B0A)
                )
            )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Overlay Row: Artist Avatar Pill + Share & Heart circular frosted buttons
        TopOverlayRow(
            state = state,
            config = config,
            onShare = onShare,
            onToggleFavorite = onToggleFavorite
        )

        // Bottom Overlay: Scrubber + Centered Transport Controls
        BottomTransportBlock(
            state = state,
            config = config,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek
        )
    }
}

@Composable
private fun EditorialSplit2x1Content(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit
) {
    // Rich dark frosted veil behind split content
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to Color(0xB8141110),
                    0.5f to Color(0xCC12100F),
                    1.0f to Color(0xDE0E0C0B)
                )
            )
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left: Crisp uncropped rounded-square Album Cover
        val squareShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(1f)
                .shadow(10.dp, squareShape)
                .clip(squareShape)
                .border(1.dp, Color.White.copy(alpha = 0.22f), squareShape)
        ) {
            CoverArtworkImage(
                customCoverUri = config.customCoverUri,
                systemBitmap = state.systemCoverBitmap,
                embeddedBitmap = state.currentTrack.embeddedCoverBitmap,
                resId = state.currentTrack.coverResId ?: R.drawable.img_cover_amber_soul_1795113974665,
                contentDescription = stringResource(R.string.cd_album_cover),
                modifier = Modifier.fillMaxSize()
            )
        }

        // Right: Artist Pill + Actions on top, Scrubber + Controls below
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TopOverlayRow(
                state = state,
                config = config,
                onShare = onShare,
                onToggleFavorite = onToggleFavorite
            )

            BottomTransportBlock(
                state = state,
                config = config,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeek = onSeek
            )
        }
    }
}

@Composable
private fun TopOverlayRow(
    state: PlaybackUiState,
    config: WidgetConfig,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val track = state.currentTrack
    val glassBg = Color(0xFF181614).copy(alpha = config.glassOpacity.coerceIn(0.35f, 0.85f))
    val glassBorder = Color.White.copy(alpha = 0.16f)

    val primaryText = track.artist
    val secondaryText = if (config.showTrackTitleFirst) {
        track.album
    } else {
        track.artistHandle
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left slot takes all remaining horizontal space so right action circles stay flush right
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            // Frosted Artist Pill (matching reference top-left pill)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(glassBg)
                    .border(0.75.dp, glassBorder, CircleShape)
                    .padding(
                        start = if (config.showArtistAvatar) 4.dp else 12.dp,
                        end = 13.dp,
                        top = 4.dp,
                        bottom = 4.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showArtistAvatar) {
                    ArtistAvatarCircle(
                        customArtistUri = config.customArtistUri,
                        artistResId = track.artistResId,
                        fallbackBitmap = state.systemCoverBitmap ?: track.embeddedCoverBitmap,
                        artistName = track.artist,
                        size = 30.dp
                    )
                    Spacer(Modifier.width(8.dp))
                }

                Column(modifier = Modifier.padding(vertical = 1.dp)) {
                    Text(
                        text = primaryText,
                        color = Color.White,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = secondaryText,
                        color = Color.White.copy(alpha = 0.74f),
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Top-right frosted action circles (Share + Favorite) aligned flush right
        if (config.showShareButton || config.showFavoriteButton) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            if (config.showShareButton) {
                GlassCircleIconButton(
                    icon = Icons.Rounded.IosShare,
                    contentDescription = stringResource(R.string.cd_share_track),
                    glassBg = glassBg,
                    glassBorder = glassBorder,
                    visualSize = 34.dp,
                    iconSize = 16.dp,
                    onClick = onShare,
                    modifier = Modifier.testTag("widget_share_button")
                )
            }
            if (config.showFavoriteButton) {
                val heartScale by animateFloatAsState(
                    targetValue = if (state.isCurrentFavorite) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "heart_bounce"
                )
                GlassCircleIconButton(
                    icon = if (state.isCurrentFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(
                        if (state.isCurrentFavorite) R.string.cd_unfavorite_track else R.string.cd_favorite_track
                    ),
                    glassBg = glassBg,
                    glassBorder = glassBorder,
                    visualSize = 34.dp,
                    iconSize = 16.dp,
                    iconTint = if (state.isCurrentFavorite) Color.White else Color.White.copy(alpha = 0.85f),
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .scale(heartScale)
                        .testTag("widget_favorite_button")
                )
            }
            }
        }
    }
}

@Composable
private fun BottomTransportBlock(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val glassBg = Color(0xFF181614).copy(alpha = config.glassOpacity.coerceIn(0.35f, 0.85f))
    val glassBorder = Color.White.copy(alpha = 0.16f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp)
    ) {
        // Track Name (left) + Remaining/Total Time (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = state.currentTrack.title,
                color = Color.White.copy(alpha = 0.96f),
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .testTag("widget_track_title")
            )
            Text(
                text = if (config.showRemainingTime) {
                    formatRemainingTime(state.positionMs, state.durationMs)
                } else {
                    formatTrackTime(state.durationMs)
                },
                color = Color.White.copy(alpha = 0.88f),
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp
            )
        }

        Spacer(Modifier.height(4.dp))

        // Interactive Sleek White Scrubber Bar
        InteractiveWidgetScrubber(
            progress = state.progressFraction,
            onSeek = onSeek
        )

        Spacer(Modifier.height(6.dp))

        // Centered Transport Dock (Prev · Play/Pause · Next)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleIconButton(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.cd_previous_track),
                glassBg = glassBg,
                glassBorder = glassBorder,
                visualSize = 34.dp,
                iconSize = 20.dp,
                onClick = onPrevious,
                modifier = Modifier.testTag("widget_prev_button")
            )

            GlassCircleIconButton(
                icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.cd_pause_track else R.string.cd_play_track
                ),
                glassBg = glassBg,
                glassBorder = Color.White.copy(alpha = 0.24f),
                visualSize = 40.dp,
                iconSize = 24.dp,
                onClick = onPlayPause,
                modifier = Modifier.testTag("widget_play_pause_button")
            )

            GlassCircleIconButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.cd_next_track),
                glassBg = glassBg,
                glassBorder = glassBorder,
                visualSize = 34.dp,
                iconSize = 20.dp,
                onClick = onNext,
                modifier = Modifier.testTag("widget_next_button")
            )
        }
    }
}

@Composable
private fun InteractiveWidgetScrubber(
    progress: Float,
    onSeek: (Float) -> Unit
) {
    var widthPx by remember { mutableStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .testTag("widget_progress_scrubber")
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeek((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onSeek((change.position.x / widthPx).coerceIn(0f, 1f))
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackHeight = if (isDragging) 5.dp else 3.5.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.30f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.01f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    glassBg: Color,
    glassBorder: Color,
    visualSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.White
) {
    // 48dp accessible hit area wrapping crisp visual glass circle
    Box(
        modifier = modifier
            .size(visualSize.coerceAtLeast(36.dp))
            .clip(CircleShape)
            .background(glassBg)
            .border(0.75.dp, glassBorder, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White),
                onClick = onClick
            ),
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
fun CoverArtworkImage(
    customCoverUri: String?,
    systemBitmap: android.graphics.Bitmap?,
    embeddedBitmap: android.graphics.Bitmap?,
    resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    when {
        customCoverUri != null -> {
            AsyncImage(
                model = Uri.parse(customCoverUri),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        systemBitmap != null -> {
            Image(
                bitmap = systemBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        embeddedBitmap != null -> {
            Image(
                bitmap = embeddedBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        else -> {
            Image(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
    }
}

@Composable
fun ArtistAvatarCircle(
    customArtistUri: String?,
    artistResId: Int?,
    fallbackBitmap: android.graphics.Bitmap?,
    artistName: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF2A2420))
            .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            customArtistUri != null -> {
                AsyncImage(
                    model = Uri.parse(customArtistUri),
                    contentDescription = stringResource(R.string.cd_artist_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            artistResId != null -> {
                Image(
                    painter = painterResource(id = artistResId),
                    contentDescription = stringResource(R.string.cd_artist_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            fallbackBitmap != null -> {
                Image(
                    bitmap = fallbackBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_artist_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Text(
                    text = artistName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

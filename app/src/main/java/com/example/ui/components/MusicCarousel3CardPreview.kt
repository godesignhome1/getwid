package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BackdropPreset
import com.example.model.FrostedTone
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.widget.CarouselWidgetRenderer
import com.example.widget.FastBlur
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Atmospheric studio stage showcasing the interactive 3-card horizontal music carousel.
 * - Exact 1:1 square album artwork on all 3 cards
 * - Center card uses light frosted cover-blurred background
 * - Side cards sit flat/upright at 50% opacity with wallpaper-blending frosted glass
 * - Smooth staggered cascade animation across all 3 cards whenever the track changes
 */
@Composable
fun AmbientCarouselStage(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenActivePlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stageShape = RoundedCornerShape(28.dp)
    val hintTextColor = if (config.backdropPreset == BackdropPreset.WARM_SAND) {
        Color(0xFF3E352F).copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(stageShape)
            .drawBehind {
                when (config.backdropPreset) {
                    BackdropPreset.CRIMSON_GOLD -> {
                        drawRect(Color(0xFF140D0B))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xD69C141A), Color.Transparent),
                                center = Offset(size.width * 0.14f, size.height * 0.45f),
                                radius = size.maxDimension * 0.66f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xD2C8901E), Color.Transparent),
                                center = Offset(size.width * 0.80f, size.height * 0.36f),
                                radius = size.maxDimension * 0.60f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x88321D14), Color.Transparent),
                                center = Offset(size.width * 0.50f, size.height * 0.90f),
                                radius = size.maxDimension * 0.55f
                            )
                        )
                    }
                    BackdropPreset.GRAPHITE_STUDIO -> {
                        drawRect(Color(0xFF171719))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x99494A52), Color.Transparent),
                                center = Offset(size.width * 0.22f, size.height * 0.22f),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0x883A332E), Color.Transparent),
                                center = Offset(size.width * 0.84f, size.height * 0.84f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                    BackdropPreset.MIDNIGHT_BLUE -> {
                        drawRect(Color(0xFF0E1626))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xCC214A82), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.28f),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xB8733864), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.72f),
                                radius = size.maxDimension * 0.68f
                            )
                        )
                    }
                    BackdropPreset.WARM_SAND -> {
                        drawRect(Color(0xFFE2D6CB))
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xB8F0C29A), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.25f),
                                radius = size.maxDimension * 0.70f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(Color(0xAAFFFFFF), Color.Transparent),
                                center = Offset(size.width * 0.84f, size.height * 0.78f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                }
            }
            .padding(horizontal = 0.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MusicCarousel3CardWidget(
                state = state,
                config = config,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onOpenActivePlayer = onOpenActivePlayer
            )

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Swipe,
                    contentDescription = null,
                    tint = hintTextColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.carousel_drag_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = hintTextColor
                )
            }
        }
    }
}

/**
 * Interactive 3-Card Horizontal Carousel with staggered cascade animation on track change:
 * - All album covers maintain a strict 1:1 square aspect ratio.
 * - Left & Right cards stay flat/upright at 50% opacity with wallpaper-blended frosted blur.
 * - Center card uses light frosted cover-blurred background with Play/Pause on the right.
 */
@Composable
fun MusicCarousel3CardWidget(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenActivePlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val dragProgress = remember { Animatable(0f) } // -1f = dragging left (next), +1f = dragging right (prev)

    // Independent staggered cascade wave Animatables (1f = entering offset, 0f = settled)
    val prevCascade = remember { Animatable(0f) }
    val centerCascade = remember { Animatable(0f) }
    val nextCascade = remember { Animatable(0f) }

    // Trigger unmistakable staggered cascade waterfall whenever a track changes (drag, tap, list, or external player)
    LaunchedEffect(state.transitionSequence, state.currentTrack.id) {
        if (state.transitionSequence <= 0L) return@LaunchedEffect
        val springSpec = spring<Float>(
            dampingRatio = 0.72f,
            stiffness = 260f
        )
        prevCascade.snapTo(1f)
        centerCascade.snapTo(1f)
        nextCascade.snapTo(1f)

        if (state.transitionDirection >= 0) {
            // Forward cascade: Right -> Center -> Left
            launch { nextCascade.animateTo(0f, springSpec) }
            launch {
                delay(80L)
                centerCascade.animateTo(0f, springSpec)
            }
            launch {
                delay(160L)
                prevCascade.animateTo(0f, springSpec)
            }
        } else {
            // Backward cascade: Left -> Center -> Right
            launch { prevCascade.animateTo(0f, springSpec) }
            launch {
                delay(80L)
                centerCascade.animateTo(0f, springSpec)
            }
            launch {
                delay(160L)
                nextCascade.animateTo(0f, springSpec)
            }
        }
    }

    fun triggerNext() {
        scope.launch {
            dragProgress.snapTo(0f)
            onNext()
        }
    }

    fun triggerPrevious() {
        scope.launch {
            dragProgress.snapTo(0f)
            onPrevious()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("music_carousel_3card_preview")
            .pointerInput(state.currentTrack.id) {
                val dragSpanPx = (size.width * 0.40f).coerceAtLeast(140f)
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount / dragSpanPx
                        scope.launch {
                            dragProgress.snapTo((dragProgress.value + delta).coerceIn(-1f, 1f))
                        }
                    },
                    onDragEnd = {
                        val p = dragProgress.value
                        when {
                            p <= -0.22f -> triggerNext()
                            p >= 0.22f -> triggerPrevious()
                            else -> scope.launch {
                                dragProgress.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragProgress.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val availableWidthDp = maxWidth
        val cardWidth = (availableWidthDp * 0.46f).coerceIn(156.dp, 210.dp)
        // Exact card height computed from 1:1 square artwork (cardWidth - 16.dp horizontal padding) + footer
        val artSquareSize = cardWidth - 16.dp
        val cardHeight = artSquareSize + 62.dp
        val stageHeight = cardHeight + 30.dp

        // Span 100% of available horizontal width edge-to-edge (left card flush start, right card flush end)
        // while keeping tight overlap behind the center card.
        val sideVisualWidthDp = cardWidth * 0.84f
        val edgeToEdgeOffsetDp = ((availableWidthDp - sideVisualWidthDp) / 2f).coerceAtLeast(cardWidth * 0.42f)
        val sideOffsetPx = with(density) { edgeToEdgeOffsetDp.toPx() }
        val cascadeDropPx = with(density) { 30.dp.toPx() }
        val dirSign = if (state.transitionDirection >= 0) 1f else -1f
        val p = dragProgress.value // -1..+1

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight),
            contentAlignment = Alignment.Center
        ) {
            // --- LEFT CARD (Previous Track: flat upright, 50% opacity at rest, exact 1:1 art) ---
            val prevProgress = (-1f + p).coerceIn(-1.5f, 0.5f)
            val prevFocus = (1f - abs(prevProgress)).coerceIn(0f, 1f)
            val prevW = prevCascade.value
            val prevScale = lerp(0.84f, 1f, prevFocus) * lerp(1f, 0.80f, prevW)
            val prevTx = prevProgress * sideOffsetPx + dirSign * prevW * sideOffsetPx * 0.78f
            val prevTy = prevW * cascadeDropPx
            val prevAlpha = (lerp(0.50f, 1f, prevFocus) * lerp(1f, 0.15f, prevW)).coerceIn(0f, 1f)
            val prevZ = if (p > 0.35f) 3f else 1f

            FrostedCarouselCard(
                track = state.previousTrack,
                customCoverUri = null,
                config = config,
                useCoverBlurBackground = false,
                showPlayButton = false,
                isPlaying = false,
                onPlayPause = {},
                onCardClick = { triggerPrevious() },
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(prevZ)
                    .graphicsLayer {
                        translationX = prevTx
                        translationY = prevTy
                        scaleX = prevScale
                        scaleY = prevScale
                        alpha = prevAlpha
                    }
                    .testTag("carousel_card_previous")
            )

            // --- RIGHT CARD (Next Track: flat upright, 50% opacity at rest, exact 1:1 art) ---
            val nextProgress = (1f + p).coerceIn(-0.5f, 1.5f)
            val nextFocus = (1f - abs(nextProgress)).coerceIn(0f, 1f)
            val nextW = nextCascade.value
            val nextScale = lerp(0.84f, 1f, nextFocus) * lerp(1f, 0.80f, nextW)
            val nextTx = nextProgress * sideOffsetPx + dirSign * nextW * sideOffsetPx * 0.78f
            val nextTy = nextW * cascadeDropPx
            val nextAlpha = (lerp(0.50f, 1f, nextFocus) * lerp(1f, 0.15f, nextW)).coerceIn(0f, 1f)
            val nextZ = if (p < -0.35f) 3f else 1f

            FrostedCarouselCard(
                track = state.nextTrack,
                customCoverUri = null,
                config = config,
                useCoverBlurBackground = false,
                showPlayButton = false,
                isPlaying = false,
                onPlayPause = {},
                onCardClick = { triggerNext() },
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(nextZ)
                    .graphicsLayer {
                        translationX = nextTx
                        translationY = nextTy
                        scaleX = nextScale
                        scaleY = nextScale
                        alpha = nextAlpha
                    }
                    .testTag("carousel_card_next")
            )

            // --- CENTER CARD (Currently Playing Track: front, cover-blurred light frosted backdrop, exact 1:1 art) ---
            val centerFocus = (1f - abs(p)).coerceIn(0f, 1f)
            val centerW = centerCascade.value
            val centerScale = lerp(0.84f, 1f, centerFocus) * lerp(1f, 0.82f, centerW)
            val centerTx = p * sideOffsetPx + dirSign * centerW * sideOffsetPx * 0.72f
            val centerTy = centerW * (cascadeDropPx * 0.88f)
            val centerAlpha = (lerp(0.50f, 1f, centerFocus) * lerp(1f, 0.20f, centerW)).coerceIn(0f, 1f)
            val centerZ = if (abs(p) > 0.35f) 1.5f else 4f

            FrostedCarouselCard(
                track = state.currentTrack,
                customCoverUri = config.customCoverUri,
                config = config,
                useCoverBlurBackground = true,
                showPlayButton = true,
                isPlaying = state.isPlaying,
                onPlayPause = onPlayPause,
                onCardClick = onOpenActivePlayer,
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(centerZ)
                    .graphicsLayer {
                        translationX = centerTx
                        translationY = centerTy
                        scaleX = centerScale
                        scaleY = centerScale
                        alpha = centerAlpha
                    }
                    .testTag("carousel_card_current")
            )
        }
    }
}

@Composable
private fun FrostedCarouselCard(
    track: TrackItem,
    customCoverUri: String?,
    config: WidgetConfig,
    useCoverBlurBackground: Boolean,
    showPlayButton: Boolean,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val outerRadius = config.cornerRadiusDp.dp
    val innerRadius = (config.cornerRadiusDp - 7f).coerceAtLeast(10f).dp
    val cardShape = RoundedCornerShape(outerRadius)
    val artShape = RoundedCornerShape(innerRadius)

    // Center card uses cover-blurred frosted backdrop; side cards blend with wallpaper
    val blurredCoverBitmap = remember(
        useCoverBlurBackground,
        track.id,
        track.coverBitmap,
        track.coverUri,
        track.coverResId,
        customCoverUri,
        config.blurStrength
    ) {
        if (!useCoverBlurBackground) {
            null
        } else {
            val src = CarouselWidgetRenderer.loadTrackCover(context, track, customCoverUri)
            if (src != null) {
                val radius = (8 + config.blurStrength * 18f).toInt().coerceIn(8, 26)
                FastBlur.blur(src, radius = radius, scaleFactor = 0.25f)
            } else {
                null
            }
        }
    }

    val wallpaperColors = remember(config.backdropPreset) {
        when (config.backdropPreset) {
            BackdropPreset.CRIMSON_GOLD -> listOf(Color(0xFFC95A52), Color(0xFFD9AE6A))
            BackdropPreset.GRAPHITE_STUDIO -> listOf(Color(0xFFA8A9B0), Color(0xFF9C9590))
            BackdropPreset.MIDNIGHT_BLUE -> listOf(Color(0xFF6B92C4), Color(0xFFB084A6))
            BackdropPreset.WARM_SAND -> listOf(Color(0xFFF3DBC5), Color(0xFFF8F4F0))
        }
    }

    val userAlpha = config.cardOpacity.coerceIn(0.32f, 0.86f)
    val frostTintAlpha = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) {
        (userAlpha * 0.42f).coerceIn(0.14f, 0.40f)
    } else {
        (userAlpha * 0.30f).coerceIn(0.12f, 0.32f)
    }
    val milkyAlpha = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) {
        (userAlpha * 0.68f).coerceIn(0.24f, 0.64f)
    } else {
        ((userAlpha + 0.16f).coerceAtMost(0.90f) * 0.84f).coerceIn(0.40f, 0.78f)
    }

    val centerVeilTop = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) {
        (0.58f + userAlpha * 0.28f).coerceIn(0.64f, 0.86f)
    } else {
        (0.74f + userAlpha * 0.20f).coerceIn(0.80f, 0.94f)
    }
    val centerVeilBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFCFAF8).copy(alpha = centerVeilTop),
            Color(0xFFF2ECE7).copy(alpha = (centerVeilTop - 0.10f).coerceAtLeast(0.54f))
        )
    )

    val wallpaperFrostBrush = Brush.linearGradient(
        colors = listOf(
            wallpaperColors.first().copy(alpha = frostTintAlpha),
            wallpaperColors.last().copy(alpha = frostTintAlpha * 0.85f)
        )
    )
    val lightGlassBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFCFAF8).copy(alpha = (milkyAlpha + 0.08f).coerceAtMost(0.86f)),
            Color(0xFFF2ECE7).copy(alpha = milkyAlpha)
        )
    )

    val titleColor = Color(0xFF181615)
    val artistColor = Color(0xFF3E3834)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (showPlayButton) 18.dp else 6.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            )
            .clip(cardShape)
            .then(
                if (useCoverBlurBackground) {
                    Modifier.background(Color(0xFFEAE3DD))
                } else {
                    Modifier
                        .background(wallpaperFrostBrush)
                        .background(lightGlassBrush)
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.48f), cardShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White),
                onClick = onCardClick
            )
    ) {
        // Center card blur configuration: blurred album art + light frosted veil
        if (useCoverBlurBackground) {
            if (blurredCoverBitmap != null) {
                Image(
                    bitmap = blurredCoverBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(centerVeilBrush)
            )
        }

        // Card Content: Strict 1:1 Square Album Photo on top + Left-aligned Title/Artist & Right Play Button below
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(artShape)
                    .background(Color.Black)
            ) {
                CoverArtworkImage(
                    customCoverUri = customCoverUri,
                    coverBitmap = track.coverBitmap,
                    coverUri = track.coverUri,
                    resId = track.coverResId,
                    contentDescription = stringResource(R.string.cd_album_cover),
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = track.title.ifBlank { stringResource(R.string.unknown_track) },
                        color = titleColor,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (showPlayButton) 14.sp else 12.5.sp,
                        lineHeight = if (showPlayButton) 17.sp else 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (showPlayButton) Modifier.testTag("carousel_current_title") else Modifier
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = track.artist.ifBlank { stringResource(R.string.unknown_artist) },
                        color = artistColor,
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = if (showPlayButton) 11.sp else 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (showPlayButton) Modifier.testTag("carousel_current_artist") else Modifier
                    )
                }

                if (showPlayButton) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF181615))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = Color.White),
                                onClick = onPlayPause
                            )
                            .testTag("carousel_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.cd_pause_track else R.string.cd_play_track
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CoverArtworkImage(
    customCoverUri: String?,
    coverBitmap: android.graphics.Bitmap?,
    coverUri: String? = null,
    resId: Int?,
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
        coverBitmap != null -> {
            Image(
                bitmap = coverBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        !coverUri.isNullOrBlank() -> {
            AsyncImage(
                model = coverUri,
                contentDescription = contentDescription,
                placeholder = painterResource(id = R.drawable.ic_default_music_cover),
                error = painterResource(id = R.drawable.ic_default_music_cover),
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        resId != null -> {
            Image(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        else -> {
            Box(
                modifier = modifier.background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_default_music_cover),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun lerp(start: Float, end: Float, fraction: Float): Float {
    return start + (end - start) * fraction
}

package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.example.model.MediaSource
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
 * - Smooth carousel frame-swap rotation animation when tapping Next/Previous or dragging horizontally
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
            .padding(horizontal = 10.dp, vertical = 20.dp),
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
 * Interactive 3-Card Horizontal Carousel with true frame-swap carousel rotation animation:
 * - Clicking Right (Next) smoothly rotates the Right card into Center (scaling up & brightening)
 *   while gliding the Center card into the Left slot (scaling down to 50% opacity), then revealing
 *   the newly arriving outer card seamlessly.
 * - Clicking Left (Previous) performs the exact smooth reverse carousel rotation.
 * - All album covers maintain a strict 1:1 square aspect ratio with tight, gap-free overlap.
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
    val dragProgress = remember { Animatable(0f) } // -1f = rotating left (next), +1f = rotating right (prev)
    val incomingSideReveal = remember { Animatable(1f) } // 0f -> 1f smooth fade/slide for newly arriving outer card
    var incomingSideDirection by remember { mutableStateOf(0) } // +1 = right card entering, -1 = left card entering
    var isAnimatingSwap by remember { mutableStateOf(false) }
    var lastHandledSequence by remember { mutableStateOf(state.transitionSequence) }

    // Smooth carousel animation for external track changes (e.g., from Track List or external player controls)
    LaunchedEffect(state.transitionSequence) {
        if (state.transitionSequence <= 0L || state.transitionSequence == lastHandledSequence) {
            return@LaunchedEffect
        }
        lastHandledSequence = state.transitionSequence
        if (!isAnimatingSwap) {
            // Animate cards smoothly gliding into their new carousel slots in the track-change direction
            val startOffset = if (state.transitionDirection >= 0) 0.85f else -0.85f
            incomingSideDirection = if (state.transitionDirection >= 0) +1 else -1
            incomingSideReveal.snapTo(0f)
            dragProgress.snapTo(startOffset)
            launch {
                dragProgress.animateTo(
                    0f,
                    tween(durationMillis = 270, easing = FastOutSlowInEasing)
                )
            }
            launch {
                incomingSideReveal.animateTo(
                    1f,
                    tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    fun animateToNext() {
        if (isAnimatingSwap) return
        scope.launch {
            isAnimatingSwap = true
            val seqBefore = state.transitionSequence
            if (state.source == MediaSource.SYSTEM_SESSION) {
                onNext()
            }
            // Rotate entire carousel smoothly to the left (-1f): Right card glides into Center!
            dragProgress.animateTo(
                targetValue = -1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
            if (state.source != MediaSource.SYSTEM_SESSION) {
                onNext()
                lastHandledSequence = seqBefore + 1L
            } else {
                // Allow a brief moment for system MediaSession to publish the new track if needed
                if (state.transitionSequence == seqBefore) {
                    delay(120L)
                }
                lastHandledSequence = state.transitionSequence
            }
            // Snap seamlessly to 0f (the card that just arrived at Center is now state.currentTrack!)
            incomingSideDirection = +1
            incomingSideReveal.snapTo(0f)
            dragProgress.snapTo(0f)
            isAnimatingSwap = false
            incomingSideReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
            )
        }
    }

    fun animateToPrevious() {
        if (isAnimatingSwap) return
        scope.launch {
            isAnimatingSwap = true
            val seqBefore = state.transitionSequence
            if (state.source == MediaSource.SYSTEM_SESSION) {
                onPrevious()
            }
            // Rotate entire carousel smoothly to the right (+1f): Left card glides into Center!
            dragProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
            if (state.source != MediaSource.SYSTEM_SESSION) {
                onPrevious()
                lastHandledSequence = seqBefore + 1L
            } else {
                if (state.transitionSequence == seqBefore) {
                    delay(120L)
                }
                lastHandledSequence = state.transitionSequence
            }
            incomingSideDirection = -1
            incomingSideReveal.snapTo(0f)
            dragProgress.snapTo(0f)
            isAnimatingSwap = false
            incomingSideReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("music_carousel_3card_preview")
            .pointerInput(state.currentTrack.id) {
                val dragSpanPx = (size.width * 0.44f).coerceAtLeast(160f)
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        if (isAnimatingSwap) return@detectHorizontalDragGestures
                        change.consume()
                        val delta = dragAmount / dragSpanPx
                        scope.launch {
                            dragProgress.snapTo((dragProgress.value + delta).coerceIn(-1f, 1f))
                        }
                    },
                    onDragEnd = {
                        if (isAnimatingSwap) return@detectHorizontalDragGestures
                        val p = dragProgress.value
                        when {
                            p <= -0.22f -> animateToNext()
                            p >= 0.22f -> animateToPrevious()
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
                        if (!isAnimatingSwap) {
                            scope.launch {
                                dragProgress.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val availableWidthDp = maxWidth
        val cardWidth = (availableWidthDp * 0.50f).coerceIn(156.dp, 196.dp)
        val artSquareSize = cardWidth - 16.dp
        val cardHeight = artSquareSize + 62.dp
        val stageHeight = cardHeight + 24.dp

        val sideOffsetPx = with(density) { (cardWidth * 0.54f).toPx() }
        val p = dragProgress.value // -1..+1
        val reveal = incomingSideReveal.value

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight),
            contentAlignment = Alignment.Center
        ) {
            // --- LEFT CARD (Previous Track: flat upright, 50% opacity at rest, exact 1:1 art) ---
            val prevSlot = -1f + p // -2..0
            val prevFocus = (1f - abs(prevSlot)).coerceIn(0f, 1f)
            val prevExitFade = (1f - ((-1f - prevSlot).coerceAtLeast(0f) * 1.4f)).coerceIn(0f, 1f)
            val prevRevealFactor = if (incomingSideDirection < 0) reveal else 1f
            val prevEnterOffset = if (incomingSideDirection < 0) -(1f - reveal) * sideOffsetPx * 0.35f else 0f
            val prevScale = lerp(0.82f, 1f, prevFocus) * lerp(0.86f, 1f, prevRevealFactor)
            val prevTx = prevSlot * sideOffsetPx + prevEnterOffset
            val prevAlpha = (lerp(0.50f, 1f, prevFocus) * prevExitFade * prevRevealFactor).coerceIn(0f, 1f)
            val prevZ = if (p > 0.42f) 4.5f else 1f

            FrostedCarouselCard(
                track = state.previousTrack,
                customCoverUri = null,
                config = config,
                useCoverBlurBackground = prevFocus > 0.55f,
                showPlayButton = prevFocus > 0.65f,
                isPlaying = state.isPlaying,
                onPlayPause = onPlayPause,
                onCardClick = { animateToPrevious() },
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(prevZ)
                    .graphicsLayer {
                        translationX = prevTx
                        scaleX = prevScale
                        scaleY = prevScale
                        alpha = prevAlpha
                    }
                    .testTag("carousel_card_previous")
            )

            // --- RIGHT CARD (Next Track: flat upright, 50% opacity at rest, exact 1:1 art) ---
            val nextSlot = 1f + p // 0..2
            val nextFocus = (1f - abs(nextSlot)).coerceIn(0f, 1f)
            val nextExitFade = (1f - ((nextSlot - 1f).coerceAtLeast(0f) * 1.4f)).coerceIn(0f, 1f)
            val nextRevealFactor = if (incomingSideDirection > 0) reveal else 1f
            val nextEnterOffset = if (incomingSideDirection > 0) (1f - reveal) * sideOffsetPx * 0.35f else 0f
            val nextScale = lerp(0.82f, 1f, nextFocus) * lerp(0.86f, 1f, nextRevealFactor)
            val nextTx = nextSlot * sideOffsetPx + nextEnterOffset
            val nextAlpha = (lerp(0.50f, 1f, nextFocus) * nextExitFade * nextRevealFactor).coerceIn(0f, 1f)
            val nextZ = if (p < -0.42f) 4.5f else 1f

            FrostedCarouselCard(
                track = state.nextTrack,
                customCoverUri = null,
                config = config,
                useCoverBlurBackground = nextFocus > 0.55f,
                showPlayButton = nextFocus > 0.65f,
                isPlaying = state.isPlaying,
                onPlayPause = onPlayPause,
                onCardClick = { animateToNext() },
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(nextZ)
                    .graphicsLayer {
                        translationX = nextTx
                        scaleX = nextScale
                        scaleY = nextScale
                        alpha = nextAlpha
                    }
                    .testTag("carousel_card_next")
            )

            // --- CENTER CARD (Currently Playing Track: front, cover-blurred light frosted backdrop, exact 1:1 art) ---
            val centerFocus = (1f - abs(p)).coerceIn(0f, 1f)
            val centerScale = lerp(0.82f, 1f, centerFocus)
            val centerTx = p * sideOffsetPx
            val centerAlpha = lerp(0.50f, 1f, centerFocus).coerceIn(0f, 1f)
            val centerZ = if (abs(p) > 0.42f) 2f else 4f

            FrostedCarouselCard(
                track = state.currentTrack,
                customCoverUri = config.customCoverUri,
                config = config,
                useCoverBlurBackground = true,
                showPlayButton = centerFocus > 0.45f,
                isPlaying = state.isPlaying,
                onPlayPause = onPlayPause,
                onCardClick = onOpenActivePlayer,
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .zIndex(centerZ)
                    .graphicsLayer {
                        translationX = centerTx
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

package com.example.widget

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.DEFAULT_UNKNOWN_ARTIST
import com.example.model.DEFAULT_UNKNOWN_TITLE
import com.example.model.FrostedTone
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import com.example.model.WidgetConfig
import kotlin.math.roundToInt

/**
 * Renders the 3-card frosted-blur carousel bitmaps for the Android Home Screen Widget:
 * - Unified proportional 3-card carousel canvas (540x292, ~630 KB) responsive on any Android device
 *   with exact 1:1 square album artwork, clean borderless frosted glass cards, and a soft blurred
 *   elevation shadow behind the active center card.
 * - Real multi-frame carousel swap compositing (forward & reverse) for smooth transitions across
 *   all Android launchers.
 */
object CarouselWidgetRenderer {

    // Legacy single-card dimensions (kept for compatibility)
    const val CENTER_W = 264
    const val CENTER_H = 328
    const val SIDE_W = 196
    const val SIDE_H = 244

    // Tightly framed proportional 3-card carousel canvas (~543 KB ARGB_8888, safely under 1 MB Binder limit)
    // Minimal 3px horizontal margin lets the 3 cards fill almost 100% of the widget's horizontal area,
    // while 8px vertical margin keeps the soft blurred shadow feathering cleanly without clipping.
    const val CAROUSEL_W = 486
    const val CAROUSEL_H = 286
    const val CAROUSEL_ASPECT = CAROUSEL_W.toFloat() / CAROUSEL_H.toFloat()

    // Individual pre-rendered card dimensions:
    // inset=10 -> art=204x204 (exact 1:1 square!), footer=56 -> 224x270
    const val CARD_W = 224
    const val CARD_H = 270
    private const val SIDE_SCALE = 0.82f
    private const val SIDE_OFFSET_X = 148f

    data class CarouselTransitionAssets(
        val oldPrevSide: Bitmap,
        val oldCurrentCenter: Bitmap,
        val oldCurrentSide: Bitmap,
        val oldNextSide: Bitmap,
        val settledPrevSide: Bitmap,
        val settledCurrentCenter: Bitmap,
        val settledNextSide: Bitmap,
        val cornerRadiusPx: Float
    )

    fun renderSettledCarousel(
        context: Context,
        state: PlaybackUiState,
        config: WidgetConfig
    ): Bitmap {
        val wallpaperPalette = extractWallpaperPalette(context)
        val cornerPx = cardCornerPx(CARD_W, config)
        val prevCard = renderSideCardOpaque(
            context = context,
            track = state.previousTrack,
            wallpaperPalette = wallpaperPalette,
            config = config,
            width = CARD_W,
            height = CARD_H
        )
        val nextCard = renderSideCardOpaque(
            context = context,
            track = state.nextTrack,
            wallpaperPalette = wallpaperPalette,
            config = config,
            width = CARD_W,
            height = CARD_H
        )
        val centerCard = renderCenterCardFull(
            context = context,
            track = state.currentTrack,
            isPlaying = state.isPlaying,
            config = config,
            width = CARD_W,
            height = CARD_H
        )

        val output = Bitmap.createBitmap(CAROUSEL_W, CAROUSEL_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val cx = CAROUSEL_W / 2f
        val cy = CAROUSEL_H / 2f

        drawTransformedCard(canvas, prevCard, cx - SIDE_OFFSET_X, cy, SIDE_SCALE, 128, cornerPx, drawShadow = false)
        drawTransformedCard(canvas, nextCard, cx + SIDE_OFFSET_X, cy, SIDE_SCALE, 128, cornerPx, drawShadow = false)
        drawTransformedCard(canvas, centerCard, cx, cy, 1.0f, 255, cornerPx, drawShadow = true)
        return output
    }

    fun prepareTransitionAssets(
        context: Context,
        fromState: PlaybackUiState,
        toState: PlaybackUiState,
        direction: Int,
        config: WidgetConfig
    ): CarouselTransitionAssets {
        val wallpaperPalette = extractWallpaperPalette(context)
        val cornerPx = cardCornerPx(CARD_W, config)

        val oldPrevSide = renderSideCardOpaque(context, fromState.previousTrack, wallpaperPalette, config, CARD_W, CARD_H)
        val oldCurrentCenter = renderCenterCardFull(context, fromState.currentTrack, fromState.isPlaying, config, CARD_W, CARD_H)
        val oldCurrentSide = renderSideCardOpaque(context, fromState.currentTrack, wallpaperPalette, config, CARD_W, CARD_H)
        val oldNextSide = renderSideCardOpaque(context, fromState.nextTrack, wallpaperPalette, config, CARD_W, CARD_H)

        val settledCurrentCenter = renderCenterCardFull(context, toState.currentTrack, toState.isPlaying, config, CARD_W, CARD_H)
        val settledPrevSide = if (direction >= 0 && toState.previousTrack.id == fromState.currentTrack.id) {
            oldCurrentSide
        } else {
            renderSideCardOpaque(context, toState.previousTrack, wallpaperPalette, config, CARD_W, CARD_H)
        }
        val settledNextSide = if (direction < 0 && toState.nextTrack.id == fromState.currentTrack.id) {
            oldCurrentSide
        } else {
            renderSideCardOpaque(context, toState.nextTrack, wallpaperPalette, config, CARD_W, CARD_H)
        }

        return CarouselTransitionAssets(
            oldPrevSide = oldPrevSide,
            oldCurrentCenter = oldCurrentCenter,
            oldCurrentSide = oldCurrentSide,
            oldNextSide = oldNextSide,
            settledPrevSide = settledPrevSide,
            settledCurrentCenter = settledCurrentCenter,
            settledNextSide = settledNextSide,
            cornerRadiusPx = cornerPx
        )
    }

    fun renderTransitionFrame(
        assets: CarouselTransitionAssets,
        direction: Int,
        progress: Float
    ): Bitmap {
        val rawT = progress.coerceIn(0f, 1f)
        val t = easeOutCubic(rawT)
        val output = Bitmap.createBitmap(CAROUSEL_W, CAROUSEL_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val cx = CAROUSEL_W / 2f
        val cy = CAROUSEL_H / 2f
        val cornerPx = assets.cornerRadiusPx

        if (rawT >= 0.995f) {
            drawTransformedCard(canvas, assets.settledPrevSide, cx - SIDE_OFFSET_X, cy, SIDE_SCALE, 128, cornerPx, drawShadow = false)
            drawTransformedCard(canvas, assets.settledNextSide, cx + SIDE_OFFSET_X, cy, SIDE_SCALE, 128, cornerPx, drawShadow = false)
            drawTransformedCard(canvas, assets.settledCurrentCenter, cx, cy, 1.0f, 255, cornerPx, drawShadow = true)
            return output
        }

        val isForward = direction >= 0

        if (isForward) {
            // 1. Exiting Left card glides further left and fades out
            val exitSlot = lerp(-1f, -1.52f, t)
            val exitScale = lerp(SIDE_SCALE, 0.66f, t)
            val exitAlpha = lerp(128f, 0f, t).roundToInt().coerceIn(0, 255)
            drawTransformedCard(canvas, assets.oldPrevSide, cx + exitSlot * SIDE_OFFSET_X, cy, exitScale, exitAlpha, cornerPx, drawShadow = false)

            // 2. Incoming new Right card glides in from far right to +1
            val enterSlot = lerp(1.52f, 1f, t)
            val enterScale = lerp(0.66f, SIDE_SCALE, t)
            val enterAlpha = lerp(0f, 128f, t).roundToInt().coerceIn(0, 255)
            drawTransformedCard(canvas, assets.settledNextSide, cx + enterSlot * SIDE_OFFSET_X, cy, enterScale, enterAlpha, cornerPx, drawShadow = false)

            // 3. Departing Center card glides 0 -> -1
            val departSlot = lerp(0f, -1f, t)
            val departScale = lerp(1f, SIDE_SCALE, t)
            val departAlpha = lerp(255f, 128f, t).roundToInt().coerceIn(0, 255)

            // 4. Promoting Right card glides +1 -> 0
            val promoteSlot = lerp(1f, 0f, t)
            val promoteScale = lerp(SIDE_SCALE, 1f, t)
            val promoteAlpha = lerp(128f, 255f, t).roundToInt().coerceIn(0, 255)

            val departBitmap = if (t < 0.45f) assets.oldCurrentCenter else assets.oldCurrentSide
            val promoteBitmap = if (t < 0.40f) assets.oldNextSide else assets.settledCurrentCenter

            if (t < 0.45f) {
                drawTransformedCard(canvas, promoteBitmap, cx + promoteSlot * SIDE_OFFSET_X, cy, promoteScale, promoteAlpha, cornerPx, drawShadow = false)
                drawTransformedCard(canvas, departBitmap, cx + departSlot * SIDE_OFFSET_X, cy, departScale, departAlpha, cornerPx, drawShadow = true)
            } else {
                drawTransformedCard(canvas, departBitmap, cx + departSlot * SIDE_OFFSET_X, cy, departScale, departAlpha, cornerPx, drawShadow = false)
                drawTransformedCard(canvas, promoteBitmap, cx + promoteSlot * SIDE_OFFSET_X, cy, promoteScale, promoteAlpha, cornerPx, drawShadow = true)
            }
        } else {
            // Reverse (Previous): symmetric mirror
            val exitSlot = lerp(1f, 1.52f, t)
            val exitScale = lerp(SIDE_SCALE, 0.66f, t)
            val exitAlpha = lerp(128f, 0f, t).roundToInt().coerceIn(0, 255)
            drawTransformedCard(canvas, assets.oldNextSide, cx + exitSlot * SIDE_OFFSET_X, cy, exitScale, exitAlpha, cornerPx, drawShadow = false)

            val enterSlot = lerp(-1.52f, -1f, t)
            val enterScale = lerp(0.66f, SIDE_SCALE, t)
            val enterAlpha = lerp(0f, 128f, t).roundToInt().coerceIn(0, 255)
            drawTransformedCard(canvas, assets.settledPrevSide, cx + enterSlot * SIDE_OFFSET_X, cy, enterScale, enterAlpha, cornerPx, drawShadow = false)

            val departSlot = lerp(0f, 1f, t)
            val departScale = lerp(1f, SIDE_SCALE, t)
            val departAlpha = lerp(255f, 128f, t).roundToInt().coerceIn(0, 255)

            val promoteSlot = lerp(-1f, 0f, t)
            val promoteScale = lerp(SIDE_SCALE, 1f, t)
            val promoteAlpha = lerp(128f, 255f, t).roundToInt().coerceIn(0, 255)

            val departBitmap = if (t < 0.45f) assets.oldCurrentCenter else assets.oldCurrentSide
            val promoteBitmap = if (t < 0.40f) assets.oldPrevSide else assets.settledCurrentCenter

            if (t < 0.45f) {
                drawTransformedCard(canvas, promoteBitmap, cx + promoteSlot * SIDE_OFFSET_X, cy, promoteScale, promoteAlpha, cornerPx, drawShadow = false)
                drawTransformedCard(canvas, departBitmap, cx + departSlot * SIDE_OFFSET_X, cy, departScale, departAlpha, cornerPx, drawShadow = true)
            } else {
                drawTransformedCard(canvas, departBitmap, cx + departSlot * SIDE_OFFSET_X, cy, departScale, departAlpha, cornerPx, drawShadow = false)
                drawTransformedCard(canvas, promoteBitmap, cx + promoteSlot * SIDE_OFFSET_X, cy, promoteScale, promoteAlpha, cornerPx, drawShadow = true)
            }
        }

        return output
    }

    private fun drawTransformedCard(
        canvas: Canvas,
        bitmap: Bitmap,
        centerX: Float,
        centerY: Float,
        scale: Float,
        alpha: Int,
        cornerRadiusPx: Float,
        drawShadow: Boolean
    ) {
        if (alpha <= 1 || bitmap.isRecycled) return
        val halfW = (bitmap.width * scale) / 2f
        val halfH = (bitmap.height * scale) / 2f
        val dst = RectF(centerX - halfW, centerY - halfH, centerX + halfW, centerY + halfH)

        if (drawShadow) {
            // Soft feathered ambient elevation shadow (never a hard dark border!)
            val shadowAlpha = ((alpha / 255f) * 50f).roundToInt().coerceIn(0, 56)
            val blurRadius = (7f * scale).coerceAtLeast(3.5f)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(shadowAlpha, 0, 0, 0)
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }
            val shadowRect = RectF(dst.left + 2f, dst.top + 2.5f, dst.right - 2f, dst.bottom + 3.5f)
            val scaledCorner = cornerRadiusPx * scale
            canvas.drawRoundRect(shadowRect, scaledCorner, scaledCorner, shadowPaint)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha.coerceIn(0, 255)
        }
        canvas.drawBitmap(bitmap, null, dst, paint)
    }

    fun renderCenterCardBackdrop(
        context: Context,
        track: TrackItem,
        config: WidgetConfig
    ): Bitmap {
        val cover = loadTrackCover(context, track, config.customCoverUri)
        return drawCoverBlurredCenterCard(
            context = context,
            width = CENTER_W,
            height = CENTER_H,
            cover = cover,
            config = config,
            drawFooter = false,
            track = track,
            isPlaying = false
        )
    }

    fun renderSideFlatCard(
        context: Context,
        track: TrackItem,
        config: WidgetConfig
    ): Bitmap {
        val wallpaperPalette = extractWallpaperPalette(context)
        val opaqueCard = renderSideCardOpaque(
            context = context,
            track = track,
            wallpaperPalette = wallpaperPalette,
            config = config,
            width = SIDE_W,
            height = SIDE_H
        )

        val output = Bitmap.createBitmap(SIDE_W, SIDE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 128
        }
        canvas.drawBitmap(opaqueCard, 0f, 0f, alphaPaint)
        return output
    }

    private fun renderCenterCardFull(
        context: Context,
        track: TrackItem,
        isPlaying: Boolean,
        config: WidgetConfig,
        width: Int,
        height: Int
    ): Bitmap {
        val cover = loadTrackCover(context, track, config.customCoverUri)
        return drawCoverBlurredCenterCard(
            context = context,
            width = width,
            height = height,
            cover = cover,
            config = config,
            drawFooter = true,
            track = track,
            isPlaying = isPlaying
        )
    }

    private fun renderSideCardOpaque(
        context: Context,
        track: TrackItem,
        wallpaperPalette: IntArray,
        config: WidgetConfig,
        width: Int,
        height: Int
    ): Bitmap {
        val cover = loadTrackCover(context, track, null)
        return drawWallpaperFrostedCard(
            context = context,
            width = width,
            height = height,
            cover = cover,
            wallpaperPalette = wallpaperPalette,
            config = config,
            drawTextFooter = true,
            track = track
        )
    }

    private fun cardCornerPx(width: Int, config: WidgetConfig): Float {
        return (config.cornerRadiusDp * (width / 172f)).coerceIn(18f, 44f)
    }

    fun extractWallpaperPalette(context: Context): IntArray {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val colors = runCatching {
                WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull()
            if (colors != null) {
                val primary = colors.primaryColor.toArgb()
                val secondary = colors.secondaryColor?.toArgb() ?: primary
                val tertiary = colors.tertiaryColor?.toArgb() ?: secondary
                return intArrayOf(primary, secondary, tertiary)
            }
        }
        return intArrayOf(
            Color.parseColor("#E8DDD6"),
            Color.parseColor("#DFD5CE"),
            Color.parseColor("#F0EAE5")
        )
    }

    private fun drawCoverBlurredCenterCard(
        context: Context,
        width: Int,
        height: Int,
        cover: Bitmap?,
        config: WidgetConfig,
        drawFooter: Boolean,
        track: TrackItem,
        isPlaying: Boolean
    ): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val w = width.toFloat()
        val h = height.toFloat()
        val cornerPx = cardCornerPx(width, config)

        val cardRect = RectF(0f, 0f, w, h)
        val clipPath = Path().apply {
            addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
        }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Blurred album artwork backdrop
        if (cover != null && !cover.isRecycled) {
            val blurRadius = (8 + config.blurStrength * 18f).toInt().coerceIn(8, 26)
            val blurred = FastBlur.blur(cover, radius = blurRadius, scaleFactor = 0.25f)
            drawCenterCrop(canvas, blurred, cardRect, bitmapPaint)
        } else {
            canvas.drawColor(Color.parseColor("#E8E1DC"))
        }

        // 2. Luminous light frosted glass veil over the blurred album art (clean, borderless)
        val opacityFactor = config.cardOpacity.coerceIn(0.32f, 0.86f)
        val topVeilAlpha = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) {
            (150 + opacityFactor * 72f).toInt().coerceIn(165, 224)
        } else {
            (190 + opacityFactor * 54f).toInt().coerceIn(204, 242)
        }
        val bottomVeilAlpha = (topVeilAlpha - 24).coerceIn(135, 228)

        val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.argb(topVeilAlpha, 252, 249, 247),
                Color.argb(bottomVeilAlpha, 242, 236, 231),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(cardRect, veilPaint)

        // 3. Crisp 1:1 square rounded album cover photo in the upper area
        val inset = w * 0.04464f // 10px on 224px width -> exact 204x204 (1:1) artwork
        val artSize = w - inset * 2f
        val photoRect = RectF(
            inset,
            inset,
            inset + artSize,
            inset + artSize
        )
        val photoCorner = (cornerPx - inset * 0.55f).coerceAtLeast(12f)
        val photoPath = Path().apply {
            addRoundRect(photoRect, photoCorner, photoCorner, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(photoPath)
        if (cover != null && !cover.isRecycled) {
            drawCenterCrop(canvas, cover, photoRect, bitmapPaint)
        } else {
            drawDefaultMusicCover(context, canvas, photoRect)
        }
        canvas.restore()

        // 4. Footer: Left-aligned Title (larger) + Artist (smaller) & Right dark circular Play/Pause button
        if (drawFooter) {
            val footerTop = photoRect.bottom
            val footerHeight = (h - footerTop).coerceAtLeast(36f)
            val btnRadius = (footerHeight * 0.34f).coerceIn(15f, 22f)
            val btnCx = w - inset - btnRadius - 1f
            val btnCy = footerTop + footerHeight * 0.50f

            val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#181615")
                style = Paint.Style.FILL
            }
            canvas.drawCircle(btnCx, btnCy, btnRadius, btnPaint)

            val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            if (isPlaying) {
                val barW = btnRadius * 0.24f
                val barH = btnRadius * 0.88f
                val gap = btnRadius * 0.22f
                val leftBar = RectF(btnCx - gap / 2f - barW, btnCy - barH / 2f, btnCx - gap / 2f, btnCy + barH / 2f)
                val rightBar = RectF(btnCx + gap / 2f, btnCy - barH / 2f, btnCx + gap / 2f + barW, btnCy + barH / 2f)
                canvas.drawRoundRect(leftBar, 2f, 2f, glyphPaint)
                canvas.drawRoundRect(rightBar, 2f, 2f, glyphPaint)
            } else {
                val triSize = btnRadius * 0.52f
                val offsetX = btnRadius * 0.08f
                val triPath = Path().apply {
                    moveTo(btnCx - triSize * 0.65f + offsetX, btnCy - triSize)
                    lineTo(btnCx + triSize * 1.05f + offsetX, btnCy)
                    lineTo(btnCx - triSize * 0.65f + offsetX, btnCy + triSize)
                    close()
                }
                canvas.drawPath(triPath, glyphPaint)
            }

            val textStartX = inset * 1.15f
            val textMaxWidth = (btnCx - btnRadius - 8f - textStartX).coerceAtLeast(48f)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#181615")
                textSize = w * 0.088f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4A433E")
                textSize = w * 0.066f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            val resolvedTitle = track.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            val resolvedArtist = track.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }

            val ellipsizedTitle = TextUtils.ellipsize(
                resolvedTitle,
                titlePaint,
                textMaxWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val ellipsizedArtist = TextUtils.ellipsize(
                resolvedArtist,
                artistPaint,
                textMaxWidth,
                TextUtils.TruncateAt.END
            ).toString()

            val titleY = footerTop + footerHeight * 0.45f
            val artistY = footerTop + footerHeight * 0.78f
            canvas.drawText(ellipsizedTitle, textStartX, titleY, titlePaint)
            canvas.drawText(ellipsizedArtist, textStartX, artistY, artistPaint)
        }

        canvas.restore()
        return output
    }

    private fun drawWallpaperFrostedCard(
        context: Context,
        width: Int,
        height: Int,
        cover: Bitmap?,
        wallpaperPalette: IntArray,
        config: WidgetConfig,
        drawTextFooter: Boolean,
        track: TrackItem
    ): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val w = width.toFloat()
        val h = height.toFloat()
        val cornerPx = cardCornerPx(width, config)

        val cardRect = RectF(0f, 0f, w, h)
        val clipPath = Path().apply {
            addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
        }

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.clipPath(clipPath)

        val frostLayer = Bitmap.createBitmap((width / 2).coerceAtLeast(16), (height / 2).coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val frostCanvas = Canvas(frostLayer)
        val fw = frostLayer.width.toFloat()
        val fh = frostLayer.height.toFloat()

        val c0 = liftToLightFrost(wallpaperPalette[0], 0.58f)
        val c1 = liftToLightFrost(wallpaperPalette[1], 0.64f)
        val c2 = liftToLightFrost(wallpaperPalette[2], 0.70f)

        val baseGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, fw, fh,
                intArrayOf(c0, c1, c2),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        frostCanvas.drawRect(0f, 0f, fw, fh, baseGrad)

        val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                fw * 0.25f, fh * 0.18f, fw * 0.9f,
                Color.argb(140, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        frostCanvas.drawRect(0f, 0f, fw, fh, bloomPaint)

        val blurRadius = (6 + config.blurStrength * 16f).toInt().coerceIn(6, 22)
        val blurredFrost = FastBlur.blur(frostLayer, radius = blurRadius, scaleFactor = 0.5f)

        val userOpacity = config.cardOpacity.coerceIn(0.32f, 0.86f)
        val glassAlpha = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) {
            (userOpacity * 215f).toInt().coerceIn(88, 196)
        } else {
            ((userOpacity + 0.16f).coerceAtMost(0.92f) * 230f).toInt().coerceIn(135, 224)
        }

        val translucentGlassPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = glassAlpha
        }
        canvas.drawBitmap(blurredFrost, null, cardRect, translucentGlassPaint)

        val milkyOverlayAlpha = if (config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT) 52 else 84
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.argb(milkyOverlayAlpha + 26, 255, 255, 255),
                Color.argb(milkyOverlayAlpha, 248, 245, 242),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(cardRect, sheenPaint)

        val inset = w * 0.04464f
        val artSize = w - inset * 2f
        val photoRect = RectF(
            inset,
            inset,
            inset + artSize,
            inset + artSize
        )
        val footerHeight = (h - photoRect.bottom).coerceAtLeast(36f)
        val photoCorner = (cornerPx - inset * 0.55f).coerceAtLeast(12f)
        val photoPath = Path().apply {
            addRoundRect(photoRect, photoCorner, photoCorner, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(photoPath)
        if (cover != null && !cover.isRecycled) {
            drawCenterCrop(canvas, cover, photoRect, bitmapPaint)
        } else {
            drawDefaultMusicCover(context, canvas, photoRect)
        }
        canvas.restore()

        if (drawTextFooter) {
            val textMaxWidth = w - inset * 2.4f
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#171514")
                textSize = w * 0.088f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#3F3A36")
                textSize = w * 0.066f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            val resolvedTitle = track.title.ifBlank { DEFAULT_UNKNOWN_TITLE }
            val resolvedArtist = track.artist.ifBlank { DEFAULT_UNKNOWN_ARTIST }

            val ellipsizedTitle = TextUtils.ellipsize(
                resolvedTitle,
                titlePaint,
                textMaxWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val ellipsizedArtist = TextUtils.ellipsize(
                resolvedArtist,
                artistPaint,
                textMaxWidth,
                TextUtils.TruncateAt.END
            ).toString()

            val footerTop = photoRect.bottom
            val titleY = footerTop + footerHeight * 0.45f
            val artistY = footerTop + footerHeight * 0.78f
            canvas.drawText(ellipsizedTitle, inset * 1.15f, titleY, titlePaint)
            canvas.drawText(ellipsizedArtist, inset * 1.15f, artistY, artistPaint)
        }

        canvas.restore()
        return output
    }

    private fun liftToLightFrost(colorInt: Int, whiteMix: Float): Int {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        val nr = (r + (252 - r) * whiteMix).toInt().coerceIn(0, 255)
        val ng = (g + (250 - g) * whiteMix).toInt().coerceIn(0, 255)
        val nb = (b + (248 - b) * whiteMix).toInt().coerceIn(0, 255)
        return Color.rgb(nr, ng, nb)
    }

    fun loadTrackCover(context: Context, track: TrackItem, customCoverUri: String?): Bitmap? {
        customCoverUri?.let { uriStr ->
            decodeUriBitmap(context, Uri.parse(uriStr), 360, 360)?.let { return it }
        }
        track.coverBitmap?.takeIf { !it.isRecycled }?.let { return it }
        track.coverUri?.let { uriStr ->
            val parsed = runCatching { Uri.parse(uriStr) }.getOrNull()
            if (parsed != null && parsed.scheme in listOf("content", "file", "android.resource")) {
                decodeUriBitmap(context, parsed, 360, 360)?.let { return it }
            }
        }
        val resId = track.coverResId ?: return null
        return decodeResourceSampled(context, resId, 360, 360)
    }

    private fun drawDefaultMusicCover(context: Context, canvas: Canvas, dst: RectF) {
        canvas.drawColor(Color.BLACK)
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_default_music_cover) ?: return
        val side = minOf(dst.width(), dst.height())
        val left = (dst.centerX() - side / 2f).toInt()
        val top = (dst.centerY() - side / 2f).toInt()
        val right = (dst.centerX() + side / 2f).toInt()
        val bottom = (dst.centerY() + side / 2f).toInt()
        drawable.setBounds(left, top, right, bottom)
        drawable.draw(canvas)
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dst: RectF, paint: Paint) {
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val dstW = dst.width()
        val dstH = dst.height()
        val scale = maxOf(dstW / srcW, dstH / srcH)
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val left = dst.left + (dstW - scaledW) / 2f
        val top = dst.top + (dstH - scaledH) / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + scaledW, top + scaledH), paint)
    }

    private fun decodeResourceSampled(context: Context, resId: Int, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
    }

    private fun decodeUriBitmap(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, reqW, reqH)
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqW: Int, reqH: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float {
        return start + (end - start) * fraction
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }
}

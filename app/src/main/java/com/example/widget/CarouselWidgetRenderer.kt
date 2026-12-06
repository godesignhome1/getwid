package com.example.widget

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import com.example.model.TrackItem
import com.example.model.WidgetConfig

/**
 * Renders the 3-card frosted-blur carousel bitmaps for the Android Home Screen Widget:
 * - Center card (Playing): light luminous frosted glass backed by a real blurred version of
 *   the current album cover photo, with crisp rounded album art on top.
 * - Side cards (Left & Right): completely flat/upright (no 3D perspective tilt) at 50% opacity
 *   with translucent frosted glass blended with the phone's live wallpaper palette.
 */
object CarouselWidgetRenderer {

    // Mathematically exact 1:1 square artwork geometry:
    // Center: inset=12, art=240x240 (1:1), footer=72 -> 264x324 (ratio 0.8148, matches 150x184dp)
    // Side:   inset=10, art=176x176 (1:1), footer=58 -> 196x244 (ratio 0.8033, matches 124x154dp)
    const val CENTER_W = 264
    const val CENTER_H = 324
    const val SIDE_W = 196
    const val SIDE_H = 244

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
            config = config
        )
    }

    fun renderSideFlatCard(
        context: Context,
        track: TrackItem,
        config: WidgetConfig
    ): Bitmap {
        val cover = loadTrackCover(context, track, null)
        val wallpaperPalette = extractWallpaperPalette(context)
        val opaqueCard = drawWallpaperFrostedCard(
            context = context,
            width = SIDE_W,
            height = SIDE_H,
            cover = cover,
            wallpaperPalette = wallpaperPalette,
            config = config,
            drawTextFooter = true,
            track = track
        )

        // Render flat/upright side card cleanly at exact 50% opacity (alpha = 128/255)
        val output = Bitmap.createBitmap(SIDE_W, SIDE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 128
        }
        canvas.drawBitmap(opaqueCard, 0f, 0f, alphaPaint)
        return output
    }

    /**
     * Reads the user's real live wallpaper palette using Android's zero-permission
     * WallpaperManager.getWallpaperColors(FLAG_SYSTEM) API (API 27+).
     */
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

    /**
     * Previous luminous blur style for the center card: blurs the current track's album cover
     * and layers a bright light frosted glass veil underneath the crisp upper album photo.
     */
    private fun drawCoverBlurredCenterCard(
        context: Context,
        width: Int,
        height: Int,
        cover: Bitmap?,
        config: WidgetConfig
    ): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val w = width.toFloat()
        val h = height.toFloat()
        val cornerPx = (config.cornerRadiusDp * (width / 172f)).coerceIn(20f, 46f)

        val cardRect = RectF(1f, 1f, w - 1f, h - 1f)
        val clipPath = Path().apply {
            addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
        }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Blurred album artwork backdrop
        if (cover != null) {
            val blurRadius = (8 + config.blurStrength * 18f).toInt().coerceIn(8, 26)
            val blurred = FastBlur.blur(cover, radius = blurRadius, scaleFactor = 0.25f)
            drawCenterCrop(canvas, blurred, cardRect, bitmapPaint)
        } else {
            canvas.drawColor(Color.parseColor("#E8E1DC"))
        }

        // 2. Luminous light frosted glass veil over the blurred album art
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
        val inset = w * 0.04545f // 12px on 264px width -> exact 240x240 (1:1) artwork
        val artSize = w - inset * 2f
        val photoRect = RectF(
            inset,
            inset,
            inset + artSize,
            inset + artSize
        )
        val photoCorner = (cornerPx - inset * 0.55f).coerceAtLeast(14f)
        val photoPath = Path().apply {
            addRoundRect(photoRect, photoCorner, photoCorner, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(photoPath)
        if (cover != null) {
            drawCenterCrop(canvas, cover, photoRect, bitmapPaint)
        } else {
            drawDefaultMusicCover(context, canvas, photoRect)
        }
        canvas.restore()

        // 4. Delicate luminous glass rim highlight
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(138, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left + 1f, cardRect.top + 1f, cardRect.right - 1f, cardRect.bottom - 1f),
            cornerPx,
            cornerPx,
            rimPaint
        )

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
        val cornerPx = (config.cornerRadiusDp * (width / 172f)).coerceIn(20f, 46f)

        val cardRect = RectF(1f, 1f, w - 1f, h - 1f)
        val clipPath = Path().apply {
            addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
        }

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Build a soft blurred ambient bloom from the phone's real wallpaper colors
        //    so the frosted glass physically blends with the wallpaper behind the widget.
        val frostLayer = Bitmap.createBitmap(width / 2, height / 2, Bitmap.Config.ARGB_8888)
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

        // Soft luminous ambient highlight bloom
        val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                fw * 0.25f, fh * 0.18f, fw * 0.9f,
                Color.argb(140, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        frostCanvas.drawRect(0f, 0f, fw, fh, bloomPaint)

        // Apply real optical blur proportional to blurStrength
        val blurRadius = (6 + config.blurStrength * 16f).toInt().coerceIn(6, 22)
        val blurredFrost = FastBlur.blur(frostLayer, radius = blurRadius, scaleFactor = 0.5f)

        // Paint the blurred wallpaper-tinted glass at TRUE semi-transparency so the live
        // wallpaper pixels physically show and blend directly through the card!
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

        // Subtle luminous milky top-sheen for authentic frosted acrylic glass feel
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

        // 2. Crisp 1:1 square rounded album cover photo at full opacity in the upper card area
        val inset = w * 0.05102f // 10px on 196px width -> exact 176x176 (1:1) artwork
        val artSize = w - inset * 2f
        val photoRect = RectF(
            inset,
            inset,
            inset + artSize,
            inset + artSize
        )
        val footerHeight = (h - photoRect.bottom).coerceAtLeast(36f)
        val photoCorner = (cornerPx - inset * 0.55f).coerceAtLeast(14f)
        val photoPath = Path().apply {
            addRoundRect(photoRect, photoCorner, photoCorner, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(photoPath)
        if (cover != null) {
            drawCenterCrop(canvas, cover, photoRect, bitmapPaint)
        } else {
            drawDefaultMusicCover(context, canvas, photoRect)
        }
        canvas.restore()

        // 3. Left-aligned Title (larger) & Artist (smaller) for side cards
        if (drawTextFooter) {
            val textMaxWidth = w - inset * 2.4f
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#171514")
                textSize = w * 0.090f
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
            val titleY = footerTop + footerHeight * 0.44f
            val artistY = footerTop + footerHeight * 0.76f
            canvas.drawText(ellipsizedTitle, inset * 1.15f, titleY, titlePaint)
            canvas.drawText(ellipsizedArtist, inset * 1.15f, artistY, artistPaint)
        }

        // 4. Delicate luminous glass rim highlight
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(128, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left + 1f, cardRect.top + 1f, cardRect.right - 1f, cardRect.bottom - 1f),
            cornerPx,
            cornerPx,
            rimPaint
        )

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
        track.coverBitmap?.let { return it }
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
}

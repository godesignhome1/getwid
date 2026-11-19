package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.example.R
import com.example.model.PlaybackUiState
import com.example.model.WidgetConfig
import com.example.model.WidgetLayoutStyle

/**
 * Renders high-DPI anti-aliased bitmaps for the 2:1 Android Home Screen Widget RemoteViews,
 * ensuring rounded corners, bottom contrast scrims, editorial split artwork, and circular
 * artist avatars look identical to the smoked-glass design across all Android versions.
 */
object WidgetBitmapRenderer {

    private const val CANVAS_WIDTH = 800
    private const val CANVAS_HEIGHT = 400
    private const val AVATAR_SIZE = 112

    fun renderArtworkBitmap(
        context: Context,
        state: PlaybackUiState,
        config: WidgetConfig
    ): Bitmap {
        val rawCover = loadCoverSource(context, state, config)
        val output = Bitmap.createBitmap(CANVAS_WIDTH, CANVAS_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cornerPx = (config.cornerRadiusDp * 1.9f).coerceIn(28f, 68f)
        val clipPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat()),
                cornerPx,
                cornerPx,
                Path.Direction.CW
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Base warm obsidian fill
        canvas.drawColor(Color.parseColor("#1B1816"))

        if (rawCover != null) {
            if (config.layoutStyle == WidgetLayoutStyle.IMMERSIVE_2X1) {
                drawCenterCrop(canvas, rawCover, RectF(0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat()), paint)
                // Top subtle vignette for artist pill contrast
                val topScrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, CANVAS_HEIGHT * 0.38f,
                        Color.argb(95, 14, 12, 11),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT * 0.38f, topScrim)

                // Bottom deep gradient scrim matching the reference aesthetic
                val bottomScrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, CANVAS_HEIGHT * 0.36f, 0f, CANVAS_HEIGHT.toFloat(),
                        intArrayOf(
                            Color.TRANSPARENT,
                            Color.argb(120, 14, 12, 11),
                            Color.argb(215, 12, 10, 9)
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, CANVAS_HEIGHT * 0.36f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat(), bottomScrim)
            } else {
                // EDITORIAL_SPLIT_2X1: soft atmospheric backdrop + crisp rounded square album cover inset
                drawCenterCrop(canvas, rawCover, RectF(0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat()), paint)
                val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat(),
                        Color.argb(185, 18, 15, 13),
                        Color.argb(225, 12, 10, 9),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, CANVAS_WIDTH.toFloat(), CANVAS_HEIGHT.toFloat(), veilPaint)

                // Inset rounded square album cover on the left middle
                val coverSize = 188f
                val coverRect = RectF(28f, 112f, 28f + coverSize, 112f + coverSize)
                val coverPath = Path().apply {
                    addRoundRect(coverRect, 28f, 28f, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(coverPath)
                drawCenterCrop(canvas, rawCover, coverRect, paint)
                canvas.restore()

                val coverBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = Color.argb(72, 255, 255, 255)
                }
                canvas.drawRoundRect(coverRect, 28f, 28f, coverBorder)
            }
        }

        // Delicate inner rim specular highlight
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(38, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(1f, 1f, CANVAS_WIDTH - 1f, CANVAS_HEIGHT - 1f),
            cornerPx,
            cornerPx,
            rimPaint
        )

        canvas.restore()
        return output
    }

    fun renderCircularArtistAvatar(
        context: Context,
        state: PlaybackUiState,
        config: WidgetConfig
    ): Bitmap {
        val raw = loadArtistSource(context, state, config)
        val output = Bitmap.createBitmap(AVATAR_SIZE, AVATAR_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val radius = AVATAR_SIZE / 2f

        val clipPath = Path().apply {
            addCircle(radius, radius, radius - 2f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        if (raw != null) {
            drawCenterCrop(canvas, raw, RectF(0f, 0f, AVATAR_SIZE.toFloat(), AVATAR_SIZE.toFloat()), paint)
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2E2622")
            }
            canvas.drawCircle(radius, radius, radius, bgPaint)
            val initial = state.currentTrack.artist.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = AVATAR_SIZE * 0.44f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val textY = radius - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(initial, radius, textY, textPaint)
        }
        canvas.restore()

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(90, 255, 255, 255)
        }
        canvas.drawCircle(radius, radius, radius - 2f, ringPaint)
        return output
    }

    private fun loadCoverSource(
        context: Context,
        state: PlaybackUiState,
        config: WidgetConfig
    ): Bitmap? {
        config.customCoverUri?.let { uriStr ->
            decodeUriBitmap(context, Uri.parse(uriStr), CANVAS_WIDTH, CANVAS_HEIGHT)?.let { return it }
        }
        state.systemCoverBitmap?.let { return it }
        state.currentTrack.embeddedCoverBitmap?.let { return it }
        val resId = state.currentTrack.coverResId ?: R.drawable.img_cover_amber_soul_1795113974665
        return decodeResourceSampled(context, resId, CANVAS_WIDTH, CANVAS_HEIGHT)
    }

    private fun loadArtistSource(
        context: Context,
        state: PlaybackUiState,
        config: WidgetConfig
    ): Bitmap? {
        config.customArtistUri?.let { uriStr ->
            decodeUriBitmap(context, Uri.parse(uriStr), AVATAR_SIZE * 2, AVATAR_SIZE * 2)?.let { return it }
        }
        state.currentTrack.artistResId?.let { resId ->
            decodeResourceSampled(context, resId, AVATAR_SIZE * 2, AVATAR_SIZE * 2)?.let { return it }
        }
        state.systemCoverBitmap?.let { return it }
        state.currentTrack.embeddedCoverBitmap?.let { return it }
        return null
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

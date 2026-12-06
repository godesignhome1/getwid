package com.example.widget

import android.graphics.Bitmap

/**
 * Pure-Kotlin separable multi-pass box blur (Gaussian approximation) working identically on
 * API 24..36 for both Compose preview surfaces and Android Home Screen RemoteViews bitmaps.
 */
object FastBlur {

    fun blur(source: Bitmap, radius: Int, scaleFactor: Float = 0.25f): Bitmap {
        val safeRadius = radius.coerceIn(1, 25)
        val w = (source.width * scaleFactor).toInt().coerceAtLeast(16)
        val h = (source.height * scaleFactor).toInt().coerceAtLeast(16)

        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val working = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, true)
        }

        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        val temp = IntArray(w * h)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, w, h, safeRadius)
            boxBlurVertical(temp, pixels, w, h, safeRadius)
        }

        working.setPixels(pixels, 0, w, 0, 0, w, h)
        return working
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -r..r) {
                val p = src[rowOffset + i.coerceIn(0, w - 1)]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }

            for (x in 0 until w) {
                dst[rowOffset + x] = ((aSum / window) shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)

                val removeX = (x - r).coerceIn(0, w - 1)
                val addX = (x + r + 1).coerceIn(0, w - 1)
                val pOut = src[rowOffset + removeX]
                val pIn = src[rowOffset + addX]

                aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }

            for (y in 0 until h) {
                dst[y * w + x] = ((aSum / window) shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)

                val removeY = (y - r).coerceIn(0, h - 1)
                val addY = (y + r + 1).coerceIn(0, h - 1)
                val pOut = src[removeY * w + x]
                val pIn = src[addY * w + x]

                aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
}

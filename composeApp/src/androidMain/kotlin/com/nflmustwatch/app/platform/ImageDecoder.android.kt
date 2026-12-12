package com.nflmustwatch.app.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max
import kotlin.math.min

internal actual fun decodeImageBitmap(bytes: ByteArray, maxSizePx: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        if (maxSizePx > 0) {
            while ((bounds.outWidth / (sampleSize * 2)) >= maxSizePx &&
                (bounds.outHeight / (sampleSize * 2)) >= maxSizePx
            ) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null
        val trimmed = trimTransparentBounds(raw)
        if (trimmed !== raw) raw.recycle()
        trimmed.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

/**
 * Crops excess transparent padding baked into ESPN's 500x500 PNGs so wide and compact logos fill
 * their UI slot consistently without shrinking visually.
 */
private fun trimTransparentBounds(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 2 || height <= 2) return bitmap

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1

    for (y in 0 until height) {
        val rowOffset = y * width
        for (x in 0 until width) {
            val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
            if (alpha > ALPHA_THRESHOLD) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }

    if (maxX < minX || maxY < minY) return bitmap

    val left = max(0, minX - EDGE_MARGIN_PX)
    val top = max(0, minY - EDGE_MARGIN_PX)
    val right = min(width - 1, maxX + EDGE_MARGIN_PX)
    val bottom = min(height - 1, maxY + EDGE_MARGIN_PX)
    val cropWidth = right - left + 1
    val cropHeight = bottom - top + 1
    if (cropWidth == width && cropHeight == height) return bitmap

    return Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
}

private const val ALPHA_THRESHOLD = 12
private const val EDGE_MARGIN_PX = 2

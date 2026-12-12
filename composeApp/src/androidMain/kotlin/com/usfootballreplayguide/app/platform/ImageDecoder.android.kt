/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.app.platform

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
            while ((bounds.outWidth / sampleSize) > maxSizePx ||
                (bounds.outHeight / sampleSize) > maxSizePx
            ) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null
        val trimmed = try {
            trimTransparentBounds(raw)
        } catch (t: Throwable) {
            raw.recycle()
            throw t
        }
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

    val row = IntArray(width)

    var minY = -1
    for (y in 0 until height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        if (row.any { ((it ushr 24) and 0xFF) > ALPHA_THRESHOLD }) {
            minY = y
            break
        }
    }
    if (minY == -1) return bitmap

    var maxY = minY
    for (y in height - 1 downTo minY + 1) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        if (row.any { ((it ushr 24) and 0xFF) > ALPHA_THRESHOLD }) {
            maxY = y
            break
        }
    }

    var minX = width
    var maxX = -1
    for (y in minY..maxY) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        var x = 0
        while (x < minX) {
            if (((row[x] ushr 24) and 0xFF) > ALPHA_THRESHOLD) {
                minX = x
                break
            }
            x++
        }
        x = width - 1
        while (x > maxX) {
            if (((row[x] ushr 24) and 0xFF) > ALPHA_THRESHOLD) {
                maxX = x
                break
            }
            x--
        }
    }

    if (maxX < minX) return bitmap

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

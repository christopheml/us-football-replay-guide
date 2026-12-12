package com.nflmustwatch.app.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

internal actual fun decodeImageBitmap(bytes: ByteArray, maxSizePx: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val image = Image.makeFromEncoded(bytes)
        try {
            image.toComposeImageBitmap()
        } finally {
            image.close()
        }
    } catch (_: Throwable) {
        null
    }
}

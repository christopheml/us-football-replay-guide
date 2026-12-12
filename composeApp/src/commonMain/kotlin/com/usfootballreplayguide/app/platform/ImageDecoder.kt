package com.usfootballreplayguide.app.platform

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Decodes an encoded image payload (PNG/WebP/JPEG) into a Compose [ImageBitmap], downsampling
 * large images toward [maxSizePx] when supported. Returns null on corrupt or unreadable data.
 */
internal expect fun decodeImageBitmap(bytes: ByteArray, maxSizePx: Int): ImageBitmap?

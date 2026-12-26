package com.sedsoftware.tackle.compose.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

// Skia reads the encoded header lazily. Bound the raster before conversion.
private const val MAX_UNSAMPLED_PIXELS = 16_777_216L

internal actual fun ByteArray.profilePreview(): ImageBitmap {
    val image = Image.makeFromEncoded(this)
    return try {
        previewSample(image.width, image.height)
        require(image.width.toLong() * image.height <= MAX_UNSAMPLED_PIXELS)
        image.toComposeImageBitmap()
    } finally {
        image.close()
    }
}

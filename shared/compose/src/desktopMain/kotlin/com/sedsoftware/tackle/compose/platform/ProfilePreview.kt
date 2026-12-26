package com.sedsoftware.tackle.compose.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream

internal actual fun ByteArray.profilePreview(): ImageBitmap =
    MemoryCacheImageInputStream(ByteArrayInputStream(this)).use { stream ->
        val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return skiaPreview()
        try {
            reader.setInput(stream, true, true)
            val sample = previewSample(reader.getWidth(0), reader.getHeight(0))
            val params = reader.defaultReadParam.apply { setSourceSubsampling(sample, sample, 0, 0) }
            reader.read(0, params).toComposeImageBitmap()
        } finally {
            reader.dispose()
        }
    }

// Skia reads the encoded header lazily. Bound the raster before conversion.
private const val MAX_UNSAMPLED_PIXELS = 16_777_216L

private fun ByteArray.skiaPreview(): ImageBitmap =
    Image.makeFromEncoded(this).use { image ->
        previewSample(image.width, image.height)
        require(image.width.toLong() * image.height <= MAX_UNSAMPLED_PIXELS)
        image.toComposeImageBitmap()
    }

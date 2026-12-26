package com.sedsoftware.tackle.compose.platform

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun ByteArray.profilePreview(): ImageBitmap

// Bound codec workspace as well as output, including extreme aspect ratios.
private const val MAX_EDGE = 32_768
private const val MAX_PIXELS = 128_000_000L
private const val PREVIEW_EDGE = 1024

internal fun previewSample(width: Int, height: Int): Int {
    require(width in 1..MAX_EDGE && height in 1..MAX_EDGE)
    require(width.toLong() * height <= MAX_PIXELS)
    var scale = 1
    while (maxOf(width, height) > PREVIEW_EDGE * scale) scale *= 2
    return scale
}

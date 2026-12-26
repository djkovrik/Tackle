package com.sedsoftware.tackle.compose.platform

import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun ByteArray.profilePreview(): ImageBitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(this, 0, size, options)
    options.inSampleSize = previewSample(options.outWidth, options.outHeight)
    options.inJustDecodeBounds = false
    return requireNotNull(BitmapFactory.decodeByteArray(this, 0, size, options)).asImageBitmap()
}

package com.sedsoftware.tackle.compose.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.brys.compose.blurhash.BlurHashImage
import com.sedsoftware.tackle.compose.custom.shimmerEffectBrush

private const val BASE83 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#\$%*+,-.:;=?@[]^_{|}~"
private const val GRID = 9
private const val HEADER = 6
private const val RGB_MAX = 0xffffff
private const val AC_RANGE = 19 * 19 * 19
// The multiplatform shader packs each coefficient into four of its 128 floats.
private const val MAX_COMPONENTS = 32

internal fun String.supportedBlurHash(): Boolean {
    if (length !in HEADER..(HEADER + (MAX_COMPONENTS - 1) * 2)) return false
    val size = BASE83.indexOf(first())
    if (size !in 0 until GRID * GRID || this[1] !in BASE83) return false
    val count = (size % GRID + 1) * (size / GRID + 1)
    return length == HEADER + (count - 1) * 2 &&
        coefficient(2, HEADER) in 0..RGB_MAX &&
        (HEADER until length step 2).all { coefficient(it, it + 2) in 0 until AC_RANGE }
}

private fun String.coefficient(start: Int, end: Int): Int {
    var value = 0
    for (index in start until end) {
        val digit = BASE83.indexOf(this[index])
        if (digit < 0) return -1
        value = value * BASE83.length + digit
    }
    return value
}

@Composable
internal fun MediaPlaceholder(hash: String, modifier: Modifier = Modifier, shimmer: Boolean = false) {
    val decorative = modifier.clearAndSetSemantics {}
    if (hash.supportedBlurHash()) {
        key(hash) { BlurHashImage(hash = hash, contentDescription = "", modifier = decorative) }
    } else {
        Box(if (shimmer) decorative.background(shimmerEffectBrush()) else decorative)
    }
}

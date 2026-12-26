package com.sedsoftware.tackle.editor.domain

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSString
import platform.Foundation.rangeOfComposedCharacterSequenceAtIndex

@OptIn(ExperimentalForeignApi::class)
@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun graphemes(text: String): Int {
    val native = text as NSString
    var count = 0
    var index = 0uL
    while (index < native.length) {
        index += native.rangeOfComposedCharacterSequenceAtIndex(index).useContents { length }
        count++
    }
    return count
}

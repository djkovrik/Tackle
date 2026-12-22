package com.sedsoftware.tackle.editor.domain

private val cluster = java.util.regex.Pattern.compile("\\X")

internal actual fun graphemes(text: String): Int {
    val matcher = cluster.matcher(text)
    var count = 0
    while (matcher.find()) count++
    return count
}

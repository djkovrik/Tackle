package com.sedsoftware.tackle.compose.ui.instance

import com.sedsoftware.tackle.utils.StringUtils

// The shared status decoder already separates paragraphs and line breaks.
private val endBlock = Regex("""</(?:h[1-6]|li|div|blockquote|tr|dt|dd)\s*>""", RegexOption.IGNORE_CASE)
private val listItem = Regex("""<li(?:\s[^>]*)?>""", RegexOption.IGNORE_CASE)

internal fun instanceText(html: String): String =
    StringUtils.decodeHtml(html.replace(endBlock, "<br>").replace(listItem, "• ")).trim()

private val documentUrl = Regex("""https://([a-zA-Z0-9.-]+)(?::([0-9]{1,5}))?(?:[/?#][^\s\\\x00-\x1F\x7F]*)?""")
private const val MAX_PORT = 65_535

internal fun documentHost(url: String): String? {
    val (host, port) = documentUrl.matchEntire(url)?.destructured ?: return null
    if (host.split('.').any { it.isEmpty() || it.startsWith('-') || it.endsWith('-') }) return null
    return when {
        port.isEmpty() -> host
        port.toInt() in 1..MAX_PORT -> "$host:$port"
        else -> null
    }
}

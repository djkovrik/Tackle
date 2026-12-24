package com.sedsoftware.tackle.compose.ui.instance

import com.sedsoftware.tackle.utils.StringUtils

// The shared status decoder already separates paragraphs and line breaks.
private val endBlock = Regex("""</(?:h[1-6]|li|div|blockquote|tr|dt|dd)\s*>""", RegexOption.IGNORE_CASE)
private val listItem = Regex("""<li(?:\s[^>]*)?>""", RegexOption.IGNORE_CASE)

internal fun instanceText(html: String): String =
    StringUtils.decodeHtml(html.replace(endBlock, "<br>").replace(listItem, "• ")).trim()

// Only a literal authority is shown to the reader. Never decode, trim or reconstruct the target.
private val documentUrl = Regex(
    """[Hh][Tt][Tt][Pp][Ss]?://([a-zA-Z0-9.-]+)(?::([0-9]{1,5}))?(?:[/?#][^\s\\\x00-\x1F\x7F<>"\x60]*)?""",
)
private val malformedEscape = Regex("""%(?![0-9A-Fa-f]{2})""")
private val numericSuffix = Regex("""(?:[0-9]+|0[xX][0-9a-fA-F]*)""")
private const val MAX_PORT = 65_535
private const val MAX_HOST = 253
private const val MAX_LABEL = 63
private const val IPV4_PARTS = 4
private const val MAX_OCTET = 255

internal fun documentHost(url: String): String? {
    val (host, port) = documentUrl.matchEntire(url)?.destructured ?: return null
    val unsafe = url.any { it.isWhitespace() || it.category == CharCategory.FORMAT || it.isISOControl() }
    if (unsafe || malformedEscape.containsMatchIn(url) || !validHost(host)) return null
    return when {
        port.isEmpty() -> host
        port.toInt() in 1..MAX_PORT -> "$host:$port"
        else -> null
    }
}

private fun validHost(host: String): Boolean {
    val labels = host.split('.')
    if (host.length > MAX_HOST) return false
    if (labels.any { it.length !in 1..MAX_LABEL || it.startsWith('-') || it.endsWith('-') }) return false
    // Browsers can reinterpret shorthand, hexadecimal or octal hosts as a different address.
    return !numericSuffix.matches(labels.last()) || labels.isCanonicalAddress()
}

private fun List<String>.isCanonicalAddress(): Boolean =
    size == IPV4_PARTS && all { part ->
        val number = part.toIntOrNull()
        number != null && number in 0..MAX_OCTET && number.toString() == part
    }

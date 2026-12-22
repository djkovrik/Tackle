package com.sedsoftware.tackle.main.model

data class PreviewDestination(val host: String, val path: String, val url: String)

// Only the original web address is an opening target. Never derive it from card metadata.
private val webAddress = Regex(
    """(?:https?://)?([\p{L}\p{Nd}\p{Mn}\p{Mc}._。．｡-]+|\[[0-9a-fA-F:.]+\])(?::([0-9]+))?(/[^?#]*)?(?:[?#].*)?""",
    RegexOption.IGNORE_CASE,
)

private val malformedEscape = Regex("%(?![0-9a-fA-F]{2})")

fun previewDestination(url: String): PreviewDestination? {
    val unsafe = url.any { it.isWhitespace() || it.isISOControl() || it == '\\' } ||
        malformedEscape.containsMatchIn(url) || url.any { it in "<>\"{}|^`" }
    val match = if (unsafe || url.count { it == '#' } > 1) null else webAddress.matchEntire(url)
    if (match == null) return null
    val (host, port, path) = match.destructured
    if ('[' in path || ']' in path) return null
    val validPort = port.isEmpty() || port.toUShortOrNull() != null
    val absolute = url.startsWith("https://", true) || url.startsWith("http://", true)
    return if (validPort && validHost(host, absolute)) {
        PreviewDestination(host.lowercase(), path.ifEmpty { "/" }, if (absolute) url else "https://$url")
    } else {
        null
    }
}

private fun validHost(host: String, absolute: Boolean): Boolean {
    if (host.startsWith('[')) return validIpv6(host.removeSurrounding("[", "]"))
    val labels = host.removeSuffix(".").split('.', '。', '．', '｡')
    if (labels.size == IPV4_OCTETS && labels.all { it.all(Char::isDigit) }) return validIpv4(host.removeSuffix("."))
    val qualified = labels.size > 1 || absolute
    return qualified && labels.all { it.isNotEmpty() && !it.startsWith('-') && !it.endsWith('-') }
}

private const val IPV4_OCTETS = 4
private const val IPV6_GROUPS = 8
private const val HEX_DIGITS_PER_GROUP = 4

private fun validIpv4(address: String): Boolean {
    val octets = address.split('.')
    return octets.size == IPV4_OCTETS && octets.all { it.toUByteOrNull()?.toString() == it }
}

private fun validIpv6(address: String): Boolean {
    val canonical = if ('.' in address) {
        if (':' !in address || !validIpv4(address.substringAfterLast(':'))) return false
        address.substringBeforeLast(':') + ":0:0"
    } else {
        address
    }
    val sides = canonical.split("::")
    val groups = sides.filter { it.isNotEmpty() }.flatMap { it.split(':') }
    return groups.all { it.length in 1..HEX_DIGITS_PER_GROUP } && when (sides.size) {
        1 -> groups.size == IPV6_GROUPS
        2 -> groups.size < IPV6_GROUPS
        else -> false
    }
}

package com.sedsoftware.tackle.editor.domain

import com.sedsoftware.tackle.editor.extension.recipient
import com.sedsoftware.tackle.editor.store.EditorStore.State

// Mastodon StatusLengthValidator counts grapheme clusters after rewriting entities in the body only.
// Selection endpoints stay in the original UTF-16 coordinate space used by Compose.
internal fun State.remaining(text: String = statusText, warning: String = spoilerText): Int {
    if (statusCharactersLimit < 0) return -1
    return remainingCharacters(text, warning, statusCharactersLimit, instanceInfo.config.statuses.charactersReservedPerUrl)
}

internal fun remainingCharacters(text: String, warning: String, limit: Int, reservedPerUrl: Int): Int {
    val reserved = reservedPerUrl.takeIf { it > 0 } ?: URL_WEIGHT
    var links = 0
    val stripped = text.serverStrip()
    val body = if ("://" in stripped) {
        link.replace(stripped) {
            val tail = it.value.trailingPunctuation()
            if (it.value.length - tail.length > MAX_URL_LENGTH) return@replace it.value
            links++
            "x" + tail
        }
    } else {
        stripped
    }
    val counted = if ('@' in body) {
        recipient.replace(body) {
            val handle = it.value.drop(1)
            if (handle.substringAfter('@', "").length > MAX_DOMAIN_LENGTH) it.value else "@" + handle.substringBefore('@')
        }
    } else {
        body
    }
    val total = graphemes(warning.serverStrip() + counted).toLong() + links.toLong() * (reserved - 1)
    return limit - total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

// A closing parenthesis belongs to a balanced path, but not to prose wrapped around the link.
private fun String.trailingPunctuation(): String {
    var extra = count { it == ')' } - count { it == '(' }
    return takeLastWhile {
        when {
            it == ')' && extra > 0 -> {
                extra--
                true
            }
            else -> it in ".,!?;:]}»”"
        }
    }
}

// Status#prepare_contents, Extractor::MAX_DOMAIN_LENGTH and twitter-text 3 URL bound.
// Keep the original UTF-16 text intact for the field, draft and submission.
private fun String.serverStrip(): String = trim { it == ' ' || it == '\u0000' || it in '\t'..'\r' }

private const val MAX_DOMAIN_LENGTH = 253
private const val MAX_URL_LENGTH = 4096
private const val URL_WEIGHT = 23
private val link = Regex("""(?<![A-Za-z0-9@＠$#＃])https?://[\p{L}\d_-]+(?:\.[\p{L}\d_-]+)+(?:[/:?#][^\s<>"']*)?""", RegexOption.IGNORE_CASE)

internal expect fun graphemes(text: String): Int

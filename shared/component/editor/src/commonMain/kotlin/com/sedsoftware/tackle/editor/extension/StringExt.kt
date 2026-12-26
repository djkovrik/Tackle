package com.sedsoftware.tackle.editor.extension

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.domain.remaining
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.store.EditorStore
import com.sedsoftware.tackle.utils.TackleRegex.NUMBERS

// Keep the domain when selecting an account, including when editing the part after the second @.
internal val EditorInputHintItem.insertion: String
    get() = when (this) {
        is EditorInputHintItem.Account -> "@${acct.ifBlank { username }.removePrefix("@")}"
        is EditorInputHintItem.Emoji -> ":${shortcode}:"
        is EditorInputHintItem.HashTag -> "#${text}"
    }

private const val ACCOUNT_NAME = "[a-zA-Z0-9_]+(?:[.-]+[a-zA-Z0-9_]+)*"

// Exclude email addresses and profile links. The server resolves the typed mentions.
internal val recipient = Regex(
    """(?<![=/@\p{L}${NUMBERS}_])@$ACCOUNT_NAME(?:@[\p{L}\d_]+(?:[.-]+[\p{L}\d_]+)*)?(?![@\p{L}${NUMBERS}_]|[.-]+[@\p{L}${NUMBERS}_])"""
)

// Keep M04's length rewrite independent. For delivery, skip entire URLs (including
// fragments and query parameters) and reject partial words at Unicode boundaries.
private const val WORD = """\p{L}\p{M}${NUMBERS}\p{Pc}"""
private val address = Regex(
    """(?<![=/@$WORD])@$ACCOUNT_NAME(?:@[$WORD]+(?:[.-]+[$WORD]+)*)?(?![@$WORD]|[.-]+[@$WORD])"""
)
private val link = Regex(
    """(?<![@$WORD.-])(?:(?:https?|ftp)://|www\.|mailto:|[$WORD.-]+\.[$WORD-]+(?::\d+)?[/?#])[^\s<>"']+""",
    RegexOption.IGNORE_CASE,
)

// A dot-atom may end in several punctuation characters. The server can
// still scan its domain as a mention, so eligibility checks the raw text too.
private fun String.mailBefore(index: Int): Boolean {
    if (index == 0) return false
    if (this[index - 1] == '"') return true
    var start = index
    while (start > 0 && this[start - 1] in "!#$%&'*+./=?^_`{|}~-") start--
    return start < index && start > 0 && this[start - 1].isLetterOrDigit()
}

internal fun String.recipients(localDomain: String = ""): List<String> {
    if ('@' !in this) return emptyList()
    val plain = link.replace(this, " ")
    return address.findAll(plain)
        .filterNot { plain.mailBefore(it.range.first) }
        .map { it.value }
        .distinctBy { handle ->
            // Only the instance's public domain can identify an explicit local alias.
            val explicit = handle.indexOf('@', 1) >= 0
            if (explicit || localDomain.isBlank()) handle.lowercase() else "$handle@$localDomain".lowercase()
        }
        .toList()
}

// Mastodon 4.5 ProcessMentionsService scans the original text, including URL queries.
// Never submit if it could extract an extra handle missing from the displayed list.
private val serverMention = Regex(
    """(?<![=/$WORD])@$ACCOUNT_NAME(?:@[$WORD]+(?:[.-]+[$WORD]+)*)?"""
)

internal fun String.hasRecipient(): Boolean {
    val handles = recipients().map { it.lowercase() }.toSet()
    return handles.isNotEmpty() && serverMention.findAll(this).all { it.value.lowercase() in handles }
}

// Query only the prefix before the caret, but replace the entire token. A closing
// colon belongs to an emoji, while punctuation following the token belongs to the draft.
private val token = Regex(
    """(?<![=/@#:\p{L}${NUMBERS}_])(?:@[\w.-]+(?:@[\p{L}\d_.-]*)?|#[\p{L}\p{M}${NUMBERS}_]+|:[a-zA-Z0-9_+-]+:?)"""
)
private const val MIN_QUERY_LENGTH = 2

internal fun String.hintRange(cursor: Int): IntRange? {
    if (cursor !in 1..length || this[cursor - 1].isWhitespace()) return null
    val start = lastIndexOfAny(charArrayOf(' ', '\n', '\t', '\r'), cursor - 1) + 1
    for (match in token.findAll(this, start)) {
        val from = match.range.first
        if (from >= cursor) break
        val end = from + match.value.trimEnd('.', '-').length
        if (cursor > end || cursor <= from + MIN_QUERY_LENGTH) continue
        val prefix = substring(from + 1, cursor)
        return (from until end).takeUnless { prefix.endsWith(':') || prefix.count { !it.isLowSurrogate() } < MIN_QUERY_LENGTH }
    }
    return null
}

internal fun EditorStore.State.insertEmoji(emoji: CustomEmoji): EditorStore.State {
    val (start, end) = statusTextSelection
    return insert(minOf(start, end) until maxOf(start, end), ":${emoji.shortcode}:")
}

internal fun EditorStore.State.insertHint(hint: EditorInputHintItem): EditorStore.State {
    val (start, end) = statusTextSelection
    if (start != end) return this
    val range = statusText.hintRange(end) ?: return this
    return if (statusText[range.first] == hint.insertion.firstOrNull()) insert(range, hint.insertion) else this
}

private fun EditorStore.State.insert(range: IntRange, replacement: String): EditorStore.State {
    val end = range.last + 1
    if (!statusText.isBoundary(range.first) || !statusText.isBoundary(end)) return this
    val candidate = statusText.replaceRange(range, replacement)
    val left = remaining(candidate)
    if (statusCharactersLimit >= 0 && left < 0) return copy(insertionOverflow = -left)
    val caret = range.first + replacement.length
    return copy(
        statusText = candidate,
        textRevision = if (candidate == statusText) textRevision else textRevision + 1,
        statusTextSelection = caret to caret,
        statusCharactersLeft = left,
        insertionOverflow = 0,
        suggestions = emptyList(),
        currentSuggestionRequest = EditorInputHintRequest.None,
    )
}

private fun String.isBoundary(offset: Int): Boolean =
    offset in 0..length && (offset == length || !this[offset].isLowSurrogate())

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

internal fun String.hasRecipient(): Boolean = recipient.containsMatchIn(this)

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
        statusTextSelection = caret to caret,
        statusCharactersLeft = left,
        insertionOverflow = 0,
        suggestions = emptyList(),
        currentSuggestionRequest = EditorInputHintRequest.None,
    )
}

private fun String.isBoundary(offset: Int): Boolean =
    offset in 0..length && (offset == length || !this[offset].isLowSurrogate())

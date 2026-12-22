package com.sedsoftware.tackle.editor.extension

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.store.EditorStore
import com.sedsoftware.tackle.utils.TackleRegex.NUMBERS

internal fun String.insertEmoji(emoji: CustomEmoji, state: EditorStore.State): String {
    val code = ":${emoji.shortcode}:"
    val insertPosition = state.statusTextSelection.second
    val limit = state.statusCharactersLimit
    val split = substring(0, insertPosition) to substring(insertPosition)
    val textWithEmojis = split.first + code + split.second
    return textWithEmojis.take(limit)
}

internal fun String.getNewPosition(emoji: CustomEmoji, state: EditorStore.State): Pair<Int, Int> {
    val code = ":${emoji.shortcode}:"
    val limit = state.statusCharactersLimit
    val currentSelection = state.statusTextSelection
    var newSelectionEnd = currentSelection.second + code.length
    if (newSelectionEnd > limit) newSelectionEnd = limit
    return newSelectionEnd to newSelectionEnd
}

internal fun String.getNewLength(emoji: CustomEmoji, state: EditorStore.State): Int {
    val code = ":${emoji.shortcode}:"
    val limit = state.statusCharactersLimit
    var newLength = length + code.length
    if (newLength > limit) newLength = limit
    return newLength
}

// Keep the domain when selecting an account, including when editing the part after the second @.
private val EditorInputHintItem.insertion: String
    get() = when (this) {
        is EditorInputHintItem.Account -> "@${acct.ifBlank { username }.removePrefix("@")}"
        is EditorInputHintItem.Emoji -> ":${shortcode}:"
        is EditorInputHintItem.HashTag -> "#${text}"
    }

private const val ACCOUNT_NAME = "[a-zA-Z0-9_]+(?:[.-]+[a-zA-Z0-9_]+)*"
private val accountName = Regex(ACCOUNT_NAME)

// Exclude email addresses and profile links. The server resolves the typed mentions.
internal val recipient = Regex(
    """(?<![=/@\p{L}${NUMBERS}_])@$ACCOUNT_NAME(?:@[\p{L}\d_]+(?:[.-]+[\p{L}\d_]+)*)?(?![@\p{L}${NUMBERS}_]|[.-]+[@\p{L}${NUMBERS}_])"""
)

internal fun String.hasRecipient(): Boolean = recipient.containsMatchIn(this)

internal fun String.hintRange(cursor: Int): IntRange? {
    val prefix = take(cursor)
    val start = prefix.indexOfLast { it.isWhitespace() } + 1
    val token = prefix.substring(start)
    val marker = token.lastIndexOfAny(charArrayOf('@', ':', '#'))
    if (marker < 0) return null
    val offset = if (token[marker] == '@') {
        val previous = token.lastIndexOf('@', marker - 1)
        if (previous >= 0 && token.substring(previous + 1, marker).matches(accountName)) previous else marker
    } else {
        marker
    }
    val end = cursor + drop(cursor).takeWhile { !it.isWhitespace() }.length
    return (start + offset) until end
}

internal fun String.insertHint(hint: EditorInputHintItem, state: EditorStore.State): String {
    val range = hintRange(state.statusTextSelection.second) ?: return this
    return replaceRange(range, hint.insertion).take(state.statusCharactersLimit)
}

internal fun String.getNewPosition(hint: EditorInputHintItem, state: EditorStore.State): Pair<Int, Int> {
    val range = hintRange(state.statusTextSelection.second) ?: return state.statusTextSelection
    val position = (range.first + hint.insertion.length).coerceAtMost(state.statusCharactersLimit)
    return position to position
}

internal fun String.getNewLength(hint: EditorInputHintItem, state: EditorStore.State): Int {
    val currentRequest = when (val request = state.currentSuggestionRequest) {
        is EditorInputHintRequest.Accounts -> request.query
        is EditorInputHintRequest.Emojis -> request.query
        is EditorInputHintRequest.HashTags -> request.query
        else -> ""
    }
    val textToInsert = hint.insertion
    val limit = state.statusCharactersLimit
    var newLength = length + textToInsert.length - currentRequest.length
    if (newLength > limit) newLength = limit
    return newLength
}

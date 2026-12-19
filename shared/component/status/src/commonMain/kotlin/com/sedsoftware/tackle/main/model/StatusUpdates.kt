package com.sedsoftware.tackle.main.model

import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusQuote

fun List<Status>.withoutDeletedStatuses(ids: Set<String>): List<Status> =
    if (ids.isEmpty()) this else mapNotNull { row ->
        val post = row.reblog ?: row
        val quote = post.quote
        when {
            row.id in ids || post.id in ids -> null
            quote?.state == QuoteState.ACCEPTED && (quote.quotedStatus?.id ?: quote.quotedStatusId) in ids ->
                row.withPost(post.copy(quote = StatusQuote(QuoteState.DELETED)))
            else -> row
        }
    }

private fun Status.withPost(post: Status): Status = if (reblog == null) post else copy(reblog = post)

fun List<Status>.withUpdatedStatus(updated: Status): List<Status> =
    map { row ->
        val post = row.reblog ?: row
        val quote = post.quote
        val quoted = quote?.quotedStatus
        when {
            updated.id == row.id -> updated.withExistingFilters(row)
            updated.id == post.id -> row.withPost(updated.withExistingFilters(post))
            quote?.state == QuoteState.ACCEPTED && (quoted?.id ?: quote.quotedStatusId) == updated.id -> {
                val snapshot = if (quoted == null) updated else updated.withExistingFilters(quoted)
                row.withPost(post.copy(quote = quote.copy(quotedStatus = snapshot)))
            }
            else -> row
        }
    }

// A saved collection may omit matches present in the original timeline for the same revision.
private fun Status.withExistingFilters(previous: Status): Status {
    val lastEdit = previous.editedAt
    val incomingEdit = editedAt
    // An action may originate in a retained copy which predates an edit on another screen.
    if (lastEdit != null && (incomingEdit == null || incomingEdit < lastEdit)) {
        return previous.copy(
            favourited = favourited,
            favouritesCount = favouritesCount,
            bookmarked = bookmarked,
            reblogged = reblogged,
            reblogsCount = reblogsCount,
            pinned = pinned,
            muted = muted,
        )
    }
    val currentQuote = quote
    val quoted = currentQuote?.quotedStatus
    val oldQuote = previous.quote?.quotedStatus
    val sameRevision = previous.editedAt == editedAt && previous.content == content
    val merged = when {
        sameRevision && previous.quote?.state == QuoteState.DELETED -> previous.quote
        currentQuote?.state == QuoteState.ACCEPTED && oldQuote != null &&
            oldQuote.id == (quoted?.id ?: currentQuote.quotedStatusId) ->
            currentQuote.copy(quotedStatus = quoted?.withExistingFilters(oldQuote) ?: oldQuote)
        else -> currentQuote
    }
    val matches = if (sameRevision) (filtered + previous.filtered).distinctBy { it.filter.id } else filtered
    return copy(filtered = matches, quote = merged)
}

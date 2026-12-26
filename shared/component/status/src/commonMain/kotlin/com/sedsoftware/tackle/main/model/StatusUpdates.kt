package com.sedsoftware.tackle.main.model

import com.sedsoftware.tackle.main.domain.hasSameChoices
import com.sedsoftware.tackle.domain.model.Poll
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
            updated.id == row.id -> {
                val incoming = updated.reblog
                if (incoming != null && incoming.id == row.reblog?.id) {
                    updated.withExistingFilters(row).withPost(incoming.withExistingFilters(post))
                } else {
                    updated.withExistingFilters(row)
                }
            }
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
    val wasRestricted = previous.quote?.let { it.state != QuoteState.ACCEPTED } == true
    val merged = when {
        // Local copies only carry action changes. A fresh server page can authorize the quote again.
        sameRevision && previous.quote?.state == QuoteState.DELETED -> previous.quote
        sameRevision && wasRestricted && (currentQuote == null || currentQuote.state == QuoteState.ACCEPTED) -> previous.quote
        currentQuote?.state == QuoteState.ACCEPTED && oldQuote != null &&
            oldQuote.id == (quoted?.id ?: currentQuote.quotedStatusId) ->
            currentQuote.copy(quotedStatus = quoted?.withExistingFilters(oldQuote) ?: oldQuote)
        else -> currentQuote
    }
    val matches = if (sameRevision) (filtered + previous.filtered).distinctBy { it.filter.id } else filtered
    return copy(filtered = matches, quote = merged, poll = if (sameRevision) poll.retainVote(previous.poll) else poll)
}

private fun Poll?.retainVote(previous: Poll?): Poll? {
    if (previous?.voted != true || this?.voted == true) return this
    return if (this == null || previous.hasSameChoices(this)) previous else this
}

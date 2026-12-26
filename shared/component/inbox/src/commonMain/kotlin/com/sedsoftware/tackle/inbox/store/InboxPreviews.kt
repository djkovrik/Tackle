package com.sedsoftware.tackle.inbox.store

import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Status
import kotlinx.datetime.LocalDateTime

/** Receipts and overlapping pages may omit protection on a previously seen revision. */
internal class InboxPreviews {
    private data class Revision(val id: String, val editedAt: LocalDateTime?, val content: String)
    private data class Protection(val filters: List<FilterResult>, val sensitive: Boolean, val warning: String)

    private val protections = mutableMapOf<Revision, Protection>()

    fun clear() = protections.clear()

    fun remember(status: Status?) {
        if (status == null) return
        val revision = status.revision()
        val known = protections[revision]
        val filters = generateSequence(status) { it.reblog }.flatMap { it.filtered }.toList()
        val warning = status.spoilerText.ifBlank { known?.warning.orEmpty() }
        val sensitive = status.sensitive || known?.sensitive == true
        if (filters.isNotEmpty() || warning.isNotBlank() || sensitive) {
            val matches = (known?.filters.orEmpty() + filters).distinctBy { it.filter.id to it.filter.filterAction }
            protections[revision] = Protection(matches, sensitive, warning)
        }
    }

    fun merge(previous: Conversation?, incoming: Conversation, overlap: Boolean): Conversation {
        val post = incoming.lastStatus
        val prior = previous?.lastStatus
        remember(prior)
        remember(post)
        if (prior != null && post != null && post.isStale(prior, overlap)) {
            return previous.copy(lastStatus = prior.protectedCopy())
        }
        // A read receipt for a missing or deleted post has a null key on both sides.
        val acknowledged = overlap && previous?.unread == false && prior?.id == post?.id
        return incoming.copy(lastStatus = post?.protectedCopy(), unread = incoming.unread && !acknowledged)
    }

    private fun Status.isStale(prior: Status, overlap: Boolean): Boolean =
        // A fresh first page can point back to the original after the latest reply was deleted.
        if (id == prior.id) compareValues(editedAt, prior.editedAt) < 0 else overlap && createdAt < prior.createdAt

    private fun Status.revision() = Revision(id, editedAt, content)

    private fun Status.protectedCopy(): Status {
        val protection = protections[revision()] ?: return this
        return copy(filtered = protection.filters, sensitive = protection.sensitive, spoilerText = protection.warning)
    }
}

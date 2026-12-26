package com.sedsoftware.tackle.discover.discovery.domain

import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext

// A later page or an action response can omit a warning received on another surface.
// Keep only the restrictions until the discovery results are invalidated.
internal class DiscoveryPrivacy {
    private data class Restrictions(val filters: List<FilterResult>, val warning: String, val sensitive: Boolean)

    private val restrictions = mutableMapOf<String, Restrictions>()
    private val removed = mutableSetOf<String>()

    fun clear() {
        restrictions.clear()
        removed.clear()
    }

    fun remove(id: String) {
        removed += id
    }

    fun observe(status: Status) {
        remember(status.id, status)
        status.reblog?.let { original ->
            // A boost can be the only copy carrying a public filter, warning or sensitive flag.
            remember(original.id, status)
            observe(original)
        }
    }

    private fun remember(id: String, status: Status) {
        if (status.filtered.isEmpty() && status.spoilerText.isEmpty() && !status.sensitive) return
        val previous = restrictions[id]
        restrictions[id] = Restrictions(
            (previous?.filters.orEmpty() + status.filtered).distinct(),
            status.spoilerText.ifEmpty { previous?.warning.orEmpty() },
            status.sensitive || previous?.sensitive == true,
        )
    }

    fun visible(rows: List<Status>): List<Status> = rows.mapNotNull { row ->
        val post = row.reblog ?: row
        if (row.id in removed || post.id in removed) return@mapNotNull null
        val guarded = protect(row)
        guarded.takeUnless { it.isHiddenIn(FilterContext.PUBLIC) }
    }

    private fun protect(status: Status): Status {
        val original = status.reblog?.let(::protect)
        val saved = restrictions[status.id]
        if (saved == null && original === status.reblog) return status
        return status.copy(
            reblog = original,
            filtered = saved?.filters ?: status.filtered,
            spoilerText = status.spoilerText.ifEmpty { saved?.warning.orEmpty() },
            sensitive = status.sensitive || saved?.sensitive == true,
        )
    }
}

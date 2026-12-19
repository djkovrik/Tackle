package com.sedsoftware.tackle.main.model

import com.sedsoftware.tackle.domain.model.Status

fun List<Status>.withoutDeletedStatuses(ids: Set<String>): List<Status> =
    if (ids.isEmpty()) this else filterNot { it.id in ids || it.reblog?.id in ids }

fun List<Status>.withUpdatedStatus(updated: Status): List<Status> =
    map { row ->
        val original = row.reblog
        when {
            updated.id == row.id -> updated.withExistingFilters(row)
            original != null && updated.id == original.id -> row.copy(reblog = updated.withExistingFilters(original))
            else -> row
        }
    }

// A saved collection may omit matches present in the original timeline for the same revision.
private fun Status.withExistingFilters(previous: Status): Status =
    if (previous.filtered.isEmpty() || previous.editedAt != editedAt || previous.content != content) this
    else copy(filtered = (filtered + previous.filtered).distinctBy { it.filter.id })

package com.sedsoftware.tackle.main.model

import com.sedsoftware.tackle.domain.model.Status

fun List<Status>.withUpdatedStatus(updated: Status): List<Status> =
    map { row ->
        when (updated.id) {
            row.id -> updated
            row.reblog?.id -> row.copy(reblog = updated)
            else -> row
        }
    }

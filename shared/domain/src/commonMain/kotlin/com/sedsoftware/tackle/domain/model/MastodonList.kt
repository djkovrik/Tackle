package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy

/** A missing or unrecognized setting is unavailable for editing. */
data class MastodonList(
    val id: String,
    val title: String,
    val repliesPolicy: ListRepliesPolicy?,
    val exclusive: Boolean?,
)

package com.sedsoftware.tackle.domain.model.params

import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy

/** Null omits the setting, preserving the server default or existing value. */
data class ParamsList(
    val title: String,
    val repliesPolicy: ListRepliesPolicy? = null,
    val exclusive: Boolean? = null,
)

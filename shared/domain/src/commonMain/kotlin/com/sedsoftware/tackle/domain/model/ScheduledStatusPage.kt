package com.sedsoftware.tackle.domain.model

data class ScheduledStatusPage(
    val items: List<ScheduledStatus>,
    val nextMaxId: String?,
)

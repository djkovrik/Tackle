package com.sedsoftware.tackle.domain.model

data class StatusContext(
    val ancestors: List<Status>,
    val descendants: List<Status>,
)

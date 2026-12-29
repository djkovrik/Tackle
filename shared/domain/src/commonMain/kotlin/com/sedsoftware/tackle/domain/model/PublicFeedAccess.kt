package com.sedsoftware.tackle.domain.model

/** For each signed-in live feed, true means allowed, false means confirmed disabled, null means unknown. */
data class PublicFeedAccess(
    val local: Boolean?,
    val remote: Boolean?,
)

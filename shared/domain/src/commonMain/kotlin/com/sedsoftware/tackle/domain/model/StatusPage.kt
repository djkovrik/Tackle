package com.sedsoftware.tackle.domain.model

data class StatusPage(
    val items: List<Status>,
    val nextMaxId: String?,
    val prevMinId: String? = null,
    val publicFeedAccess: PublicFeedAccess? = null,
)

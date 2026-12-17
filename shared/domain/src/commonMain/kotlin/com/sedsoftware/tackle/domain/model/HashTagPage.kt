package com.sedsoftware.tackle.domain.model

data class HashTagPage(
    val items: List<HashTag>,
    val nextMaxId: String?,
)

package com.sedsoftware.tackle.network.request

import kotlinx.serialization.Serializable

@Serializable
internal class FollowRequest(
    val reblogs: Boolean,
    val notify: Boolean,
    val languages: List<String>,
)

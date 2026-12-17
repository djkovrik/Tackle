package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class MastodonListResponse(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("replies_policy") val repliesPolicy: String? = null,
    @SerialName("exclusive") val exclusive: Boolean? = null,
)

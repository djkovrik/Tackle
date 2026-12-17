package com.sedsoftware.tackle.network.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class ListRequest(
    @SerialName("title") val title: String,
    @SerialName("replies_policy") val repliesPolicy: String? = null,
    @SerialName("exclusive") val exclusive: Boolean? = null,
)

@Serializable
internal class ListAccountsRequest(
    @SerialName("account_ids") val accountIds: List<String>,
)

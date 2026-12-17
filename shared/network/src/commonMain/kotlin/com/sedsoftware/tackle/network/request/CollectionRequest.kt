package com.sedsoftware.tackle.network.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class CollectionRequest(
    @SerialName("name") val name: String,
    @SerialName("description") val description: String,
    @SerialName("discoverable") val discoverable: Boolean,
    @SerialName("sensitive") val sensitive: Boolean,
)

@Serializable
internal class CollectionItemRequest(
    @SerialName("account_id") val accountId: String,
)

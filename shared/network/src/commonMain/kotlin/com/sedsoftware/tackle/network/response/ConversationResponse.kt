package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class ConversationResponse(
    @SerialName("id") val id: String,
    @SerialName("unread") val unread: Boolean,
    @SerialName("accounts") val accounts: List<AccountResponse>,
    @SerialName("last_status") val lastStatus: StatusResponse? = null,
)

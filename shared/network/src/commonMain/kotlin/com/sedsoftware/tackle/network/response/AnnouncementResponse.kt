package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class AnnouncementResponse(
    @SerialName("id") val id: String,
    @SerialName("content") val content: String,
    @SerialName("read") val read: Boolean = false,
    @SerialName("reactions") val reactions: List<AnnouncementReactionResponse> = emptyList(),
    @SerialName("reactions_allowed") val reactionsAllowed: Boolean = true,
)

@Serializable
internal class AnnouncementReactionResponse(
    @SerialName("name") val name: String,
    @SerialName("count") val count: Int,
    @SerialName("me") val me: Boolean = false,
)

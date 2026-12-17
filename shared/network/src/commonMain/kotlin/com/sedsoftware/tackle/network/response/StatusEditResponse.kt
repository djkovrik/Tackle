package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class StatusEditResponse(
    @SerialName("created_at") val createdAt: String,
    @SerialName("content") val content: String,
    @SerialName("sensitive") val sensitive: Boolean,
    @SerialName("spoiler_text") val spoilerText: String,
    @SerialName("media_attachments") val mediaAttachments: List<MediaAttachmentResponse> = emptyList(),
    @SerialName("poll") val poll: PollResponse? = null,
    @SerialName("emojis") val emojis: List<CustomEmojiResponse> = emptyList(),
)

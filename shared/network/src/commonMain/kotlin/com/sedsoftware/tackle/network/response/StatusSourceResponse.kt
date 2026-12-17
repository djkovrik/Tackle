package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class StatusSourceResponse(
    @SerialName("id") val id: String,
    @SerialName("text") val text: String,
    @SerialName("spoiler_text") val spoilerText: String,
)

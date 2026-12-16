package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class StatusContextResponse(
    @SerialName("ancestors") val ancestors: List<StatusResponse>,
    @SerialName("descendants") val descendants: List<StatusResponse>,
)

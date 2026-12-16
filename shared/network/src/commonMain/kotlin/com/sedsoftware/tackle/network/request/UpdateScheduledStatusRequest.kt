package com.sedsoftware.tackle.network.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class UpdateScheduledStatusRequest(
    @SerialName("scheduled_at") val scheduledAt: String,
)

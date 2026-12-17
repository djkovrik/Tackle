package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class SafetyRelationshipResponse(
    @SerialName("id") val id: String,
    @SerialName("blocking") val blocking: Boolean,
    @SerialName("muting") val muting: Boolean,
    @SerialName("muting_notifications") val mutingNotifications: Boolean,
    @SerialName("domain_blocking") val domainBlocking: Boolean,
)

package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ProfileLockResponse(
    @SerialName("locked") val locked: Boolean,
)

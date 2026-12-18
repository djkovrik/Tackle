package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class MarkerResponse(
    @Serializable(with = IdSerializer::class) @SerialName("last_read_id") val lastReadId: String,
    @SerialName("version") val version: Int,
)

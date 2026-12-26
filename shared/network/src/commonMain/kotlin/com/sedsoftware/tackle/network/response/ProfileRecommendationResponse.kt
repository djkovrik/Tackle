package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class FeaturedTagResponse(
    @Serializable(with = IdSerializer::class) @SerialName("id") val id: String,
    @SerialName("name") val name: String,
)

@Serializable
internal class EndorsementResponse(
    @Serializable(with = IdSerializer::class) @SerialName("id") val id: String,
    @SerialName("endorsed") val endorsed: Boolean,
)

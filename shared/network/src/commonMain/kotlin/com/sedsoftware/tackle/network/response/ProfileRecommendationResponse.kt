package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class FeaturedTagResponse(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
)

@Serializable
internal class EndorsementResponse(
    @SerialName("endorsed") val endorsed: Boolean,
)

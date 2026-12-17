package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class SuggestionResponse(
    @SerialName("account") val account: AccountResponse,
)

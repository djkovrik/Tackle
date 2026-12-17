package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class UserPreferencesResponse(
    @SerialName("posting:default:visibility") val visibility: String? = null,
    @SerialName("posting:default:language") val language: String? = null,
    @SerialName("posting:default:sensitive") val sensitive: Boolean = false,
    @SerialName("reading:expand:media") val expandMedia: String = "default",
    @SerialName("reading:expand:spoilers") val expandSpoilers: Boolean = false,
    @SerialName("posting:default:quote_policy") val quoteApprovalPolicy: String? = null,
)

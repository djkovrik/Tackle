package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import kotlinx.serialization.Serializable

@Serializable
data class UserPreferences(
    val visibility: StatusVisibility? = null,
    val language: String? = null,
    val sensitive: Boolean = false,
    val expandMedia: String = "default",
    val expandSpoilers: Boolean = false,
    val quoteApprovalPolicy: String? = null,
)

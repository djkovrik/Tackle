package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import kotlinx.serialization.Serializable

@Serializable
data class QuoteTarget(
    val id: String,
    val acct: String,
    val visibility: StatusVisibility,
    val manual: Boolean,
)

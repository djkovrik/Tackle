package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import kotlinx.serialization.Serializable

@Serializable
data class ReplyTarget(
    val statusId: String,
    val author: String,
    val recipients: List<String>,
    val visibility: StatusVisibility,
)

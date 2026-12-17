package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext

/** Null preserves the current expiry. Zero clears it. Positive values are seconds from now. */
data class FilterUpdate(
    val title: String,
    val context: List<FilterContext>,
    val filterAction: FilterAction,
    val expiresIn: Int? = null,
)

data class SafetyRelationship(
    val id: String,
    val blocking: Boolean,
    val muting: Boolean,
    val mutingNotifications: Boolean,
    val domainBlocking: Boolean,
)

data class DomainPage(
    val items: List<String>,
    val nextMaxId: String?,
)

data class AccountReport(
    val accountId: String,
    val category: String,
    val comment: String,
    val ruleIds: List<String>,
    val statusIds: List<String>,
)

package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.UserPreferencesResponse

internal object UserPreferencesMapper {
    fun map(from: UserPreferencesResponse): UserPreferences = UserPreferences(
        visibility = StatusVisibility.entries.firstOrNull { it != StatusVisibility.UNKNOWN && it.name.lowercase() == from.visibility },
        language = from.language?.takeIf { it.isNotBlank() },
        sensitive = from.sensitive,
        expandMedia = when (from.expandMedia) {
            "show_all", "hide_all" -> from.expandMedia
            else -> "default"
        },
        expandSpoilers = from.expandSpoilers,
        quoteApprovalPolicy = from.quoteApprovalPolicy?.takeIf { it in setOf("public", "followers", "nobody") },
    )
}

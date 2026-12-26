package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class RelationshipResponse(
    @SerialName("id") val id: String,
    @SerialName("following") val following: Boolean,
    @SerialName("requested") val requested: Boolean,
    @SerialName("followed_by") val followedBy: Boolean,
    @SerialName("blocking") val blocking: Boolean,
    @SerialName("requested_by") val requestedBy: Boolean? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("showing_reblogs") val showingReblogs: Boolean = true,
    @SerialName("notifying") val notifying: Boolean = false,
    @SerialName("languages") val languages: List<String>? = null,
)

@Serializable
internal class FamiliarFollowersResponse(
    @SerialName("id") val id: String,
    @SerialName("accounts") val accounts: List<AccountResponse>,
)

@Serializable
internal class FollowNotificationResponse(
    @SerialName("type") val type: String,
    @SerialName("account") val account: AccountResponse? = null,
)

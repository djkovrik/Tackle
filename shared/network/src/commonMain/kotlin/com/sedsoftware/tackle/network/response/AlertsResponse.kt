package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
internal class GroupedAlertsResponse(
    @SerialName("accounts") val accounts: List<AccountResponse>,
    @SerialName("statuses") val statuses: List<StatusResponse>,
    @SerialName("notification_groups") val groups: List<AlertGroupResponse>,
)

@Serializable
internal class AlertGroupResponse(
    @SerialName("group_key") val key: String,
    @SerialName("type") val type: String,
    @SerialName("notifications_count") val count: Int,
    @SerialName("most_recent_notification_id") val notificationId: JsonPrimitive,
    @SerialName("sample_account_ids") val accountIds: List<JsonPrimitive>,
    @SerialName("status_id") val statusId: JsonPrimitive? = null,
    @SerialName("latest_page_notification_at") val createdAt: String? = null,
)

@Serializable
internal class AlertResponse(
    @SerialName("id") val id: JsonPrimitive,
    @SerialName("type") val type: String,
    @SerialName("account") val account: AccountResponse? = null,
    @SerialName("status") val status: StatusResponse? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal class UnreadResponse(@SerialName("count") val count: Int)

@Serializable
internal class AlertRequestResponse(
    @SerialName("id") val id: JsonPrimitive,
    @SerialName("account") val account: AccountResponse,
    @SerialName("notifications_count") val count: Int,
    @SerialName("last_status") val lastStatus: StatusResponse? = null,
)

@Serializable
internal class AlertPolicyResponse(
    @SerialName("for_not_following") val notFollowing: String,
    @SerialName("for_not_followers") val notFollowers: String,
    @SerialName("for_new_accounts") val newAccounts: String,
    @SerialName("for_private_mentions") val privateMentions: String,
    @SerialName("for_limited_accounts") val limitedAccounts: String,
)

@Serializable
internal class MergedResponse(@SerialName("merged") val merged: Boolean)

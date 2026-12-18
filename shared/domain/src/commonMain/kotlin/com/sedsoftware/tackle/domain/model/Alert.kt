package com.sedsoftware.tackle.domain.model

/** Key is opaque on v2. Only notificationId is a marker candidate. */
data class Alert(
    val key: String,
    val notificationId: String,
    val type: String,
    val accounts: List<Account>,
    val status: Status? = null,
    val count: Int = 1,
    val grouped: Boolean = true,
    val createdAt: String? = null,
)

data class AlertPage(
    val items: List<Alert>,
    val nextMaxId: String?,
    val grouped: Boolean = true,
)

data class AlertRequest(
    val id: String,
    val account: Account,
    val count: Int,
    val lastStatus: Status? = null,
)

data class AlertRequestPage(val items: List<AlertRequest>, val nextMaxId: String?)

enum class AlertRule { ACCEPT, FILTER, DROP }

data class AlertPolicy(
    val notFollowing: AlertRule,
    val notFollowers: AlertRule,
    val newAccounts: AlertRule,
    val privateMentions: AlertRule,
    val limitedAccounts: AlertRule,
)

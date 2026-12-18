package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.network.response.AlertPolicyResponse
import com.sedsoftware.tackle.network.response.AlertRequestResponse
import com.sedsoftware.tackle.network.response.AlertResponse
import com.sedsoftware.tackle.network.response.GroupedAlertsResponse
import com.sedsoftware.tackle.network.response.exactId
import kotlinx.serialization.SerializationException

internal object AlertMapper {
    fun groups(from: GroupedAlertsResponse): List<Alert> {
        val accounts = from.accounts.associate { it.id to AccountMapper.map(it) }
        val statuses = from.statuses.associate { it.id to StatusMapper.map(it) }
        return from.groups.map { group ->
            Alert(
                key = group.key,
                notificationId = group.notificationId.exactId(),
                type = group.type,
                accounts = group.accountIds.mapNotNull { accounts[it.exactId()] },
                status = statuses[group.statusId?.exactId()],
                count = group.count,
                createdAt = group.createdAt,
            )
        }
    }

    fun individual(from: AlertResponse): Alert =
        Alert(
            key = from.id.exactId(),
            notificationId = from.id.exactId(),
            type = from.type,
            accounts = listOfNotNull(from.account?.let(AccountMapper::map)),
            status = from.status?.let(StatusMapper::map),
            grouped = false,
            createdAt = from.createdAt,
        )

    fun request(from: AlertRequestResponse): AlertRequest =
        AlertRequest(
            id = from.id.exactId(),
            account = AccountMapper.map(from.account),
            count = from.count,
            lastStatus = from.lastStatus?.let(StatusMapper::map),
        )

    fun policy(from: AlertPolicyResponse): AlertPolicy =
        AlertPolicy(
            notFollowing = rule(from.notFollowing),
            notFollowers = rule(from.notFollowers),
            newAccounts = rule(from.newAccounts),
            privateMentions = rule(from.privateMentions),
            limitedAccounts = rule(from.limitedAccounts),
        )

    private fun rule(value: String): AlertRule =
        AlertRule.entries.firstOrNull { it.name.lowercase() == value }
            ?: throw SerializationException("Unknown notification policy rule")
}

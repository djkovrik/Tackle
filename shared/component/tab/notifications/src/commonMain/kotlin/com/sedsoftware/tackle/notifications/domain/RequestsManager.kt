package com.sedsoftware.tackle.notifications.domain

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.notifications.NotificationsApi

internal class RequestsManager(private val api: NotificationsApi) {
    data class Page(
        val accounts: AccountPage,
        val accepted: Set<String> = emptySet(),
        val inactive: Set<String> = emptySet(),
        val unverified: Set<String> = emptySet(),
    )

    suspend fun load(notifications: Boolean, maxId: String?): Result<Page> = runCatching {
        if (!notifications) return@runCatching Page(api.getFollowRequests(maxId))

        // A notification can outlive a request. Never offer actions based on its presence alone.
        val page = api.getFollowRequestNotifications(maxId)
        val ids = page.items.map { it.id }.distinct()
        if (ids.isEmpty()) return@runCatching Page(page)
        val relationships = api.getRelationships(ids).associateBy { it.id }
        val resolved = ids.filter { relationships[it]?.requestedBy == false }
        val accepted = resolved.filter { relationships[it]?.followedBy == true }.toSet()
        Page(
            accounts = page,
            accepted = accepted,
            inactive = resolved.toSet() - accepted,
            unverified = ids.filter { relationships[it]?.requestedBy == null }.toSet(),
        )
    }

    suspend fun respond(id: String, accept: Boolean): Result<Unit> = runCatching {
        val result = api.respondToFollowRequest(id, accept)
        check(result.id == id && result.requestedBy != true && result.followedBy == accept)
    }
}

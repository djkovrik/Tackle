package com.sedsoftware.tackle.notifications.domain

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.notifications.NotificationsApi

internal class RequestsManager(
    private val api: NotificationsApi,
    private val owner: StatusSession? = null,
    private val session: () -> String = { "" },
) {
    private val identity by lazy(session)
    val request = owner?.requestContext("follow_requests") ?: kotlin.coroutines.EmptyCoroutineContext
    fun isCurrent(): Boolean = owner?.isCurrent() != false && identity == session()

    data class Page(
        val accounts: AccountPage,
        val accepted: Set<String> = emptySet(),
        val inactive: Set<String> = emptySet(),
        val unverified: Set<String> = emptySet(),
    )

    suspend fun load(notifications: Boolean, maxId: String?): Result<Page> = runCatching {
        check(isCurrent())
        if (!notifications) return@runCatching Page(api.getFollowRequests(maxId))

        // A notification can outlive a request. Never offer actions based on its presence alone.
        val page = api.getFollowRequestNotifications(maxId)
        val ids = page.items.map { it.id }.distinct()
        if (ids.isEmpty()) return@runCatching Page(page)
        check(isCurrent())
        val statuses = api.getRelationships(ids).groupBy { it.id }.mapValues { it.value.singleOrNull()?.status() }
        Page(
            accounts = page,
            accepted = ids.filter { statuses[it] == Status.ACCEPTED }.toSet(),
            inactive = ids.filter { statuses[it] == Status.INACTIVE }.toSet(),
            unverified = ids.filter { statuses[it] == null }.toSet(),
        )
    }

    enum class Status { ACCEPTED, REJECTED, PENDING, INACTIVE }

    suspend fun respond(id: String, accept: Boolean): Result<Status> = runCatching {
        check(isCurrent())
        val result = api.respondToFollowRequest(id, accept)
        check(result.id == id && result.requestedBy != true && result.followedBy == accept)
        if (!accept) check(result.requestedBy == false)
        if (accept) Status.ACCEPTED else Status.REJECTED
    }

    // A lost receipt or 404 says nothing about the current request. Never infer a rejection
    // from the absence of a follower, nor permission to retry from a missing requested_by.
    suspend fun reconcile(id: String): Result<Status> = runCatching {
        check(isCurrent())
        val row = api.getRelationships(listOf(id)).single()
        check(row.id == id)
        checkNotNull(row.status())
    }

    private fun Relationship.status(): Status? = when {
        requestedBy == null || (requestedBy == true && followedBy) -> null
        requestedBy == true -> Status.PENDING
        followedBy -> Status.ACCEPTED
        else -> Status.INACTIVE
    }
}

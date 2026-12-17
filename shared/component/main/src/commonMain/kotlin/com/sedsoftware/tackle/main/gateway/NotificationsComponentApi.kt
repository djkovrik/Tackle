package com.sedsoftware.tackle.main.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.notifications.NotificationsApi

internal class NotificationsComponentApi(private val api: AuthorizedApi) : NotificationsApi {
    override suspend fun getRelationships(ids: List<String>) = api.getRelationships(ids)

    override suspend fun getFollowRequests(maxId: String?) = api.getFollowRequests(maxId)

    override suspend fun getFollowRequestNotifications(maxId: String?) = api.getFollowRequestNotifications(maxId)

    override suspend fun respondToFollowRequest(id: String, accept: Boolean) = api.respondToFollowRequest(id, accept)
}

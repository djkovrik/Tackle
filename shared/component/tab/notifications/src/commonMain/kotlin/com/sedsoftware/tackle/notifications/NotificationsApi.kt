package com.sedsoftware.tackle.notifications

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Relationship

interface NotificationsApi {
    suspend fun getFollowRequests(maxId: String? = null): AccountPage
    suspend fun getFollowRequestNotifications(maxId: String? = null): AccountPage
    suspend fun getRelationships(ids: List<String>): List<Relationship>
    suspend fun respondToFollowRequest(id: String, accept: Boolean): Relationship
}

package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.RelationshipMapper
import com.sedsoftware.tackle.network.request.FollowRequest
import com.sedsoftware.tackle.network.response.FamiliarFollowersResponse
import com.sedsoftware.tackle.network.response.FollowNotificationResponse
import com.sedsoftware.tackle.network.response.RelationshipResponse
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.parametersOf
import kotlinx.serialization.SerializationException

internal abstract class TackleSocialApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleProfileApi(domainProvider, tokenProvider) {

    override suspend fun getRelationships(ids: List<String>): List<Relationship> =
        doRequest<List<RelationshipResponse>, List<Relationship>>(
            requestUrl = "${requestHost()}/api/v1/accounts/relationships",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { relationships -> relationships.map(RelationshipMapper::map) },
        ) {
            url { ids.forEach { parameters.append("id[]", it) } }
        }

    override suspend fun getFamiliarFollowers(id: String): List<Account> =
        doRequest<List<FamiliarFollowersResponse>, List<Account>>(
            requestUrl = "${requestHost()}/api/v1/accounts/familiar_followers",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { result ->
                result.firstOrNull { it.id == id }?.accounts.orEmpty().map(AccountMapper::map)
            },
        ) {
            url { parameters.append("id[]", id) }
        }

    override suspend fun follow(id: String, options: FollowOptions?): Relationship =
        changeRelationship(id, "follow") {
            if (options != null) {
                // An explicit empty array resets a language filter when editing an existing follow.
                contentType(ContentType.Application.Json)
                setBody(FollowRequest(options.reblogs, options.notify, options.languages))
            }
        }

    override suspend fun unfollow(id: String): Relationship = changeRelationship(id, "unfollow")

    override suspend fun removeFollower(id: String): Relationship = changeRelationship(id, "remove_from_followers")

    override suspend fun setAccountNote(id: String, note: String): Relationship =
        changeRelationship(id, "note") {
            setBody(FormDataContent(parametersOf("comment", note)))
        }

    override suspend fun respondToFollowRequest(id: String, accept: Boolean): Relationship =
        changeRelationship(id, if (accept) "authorize" else "reject", resource = "follow_requests")

    private suspend fun changeRelationship(
        id: String,
        action: String,
        resource: String = "accounts",
        configure: HttpRequestBuilder.() -> Unit = {},
    ): Relationship =
        doRequest<RelationshipResponse, Relationship>(
            requestUrl = "${requestHost()}/api/v1/$resource",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { result ->
                if (result.id != id) throw SerializationException("Unexpected relationship ID")
                RelationshipMapper.map(result)
            },
        ) {
            url { appendPathSegments(id, action) }
            configure()
        }

    override suspend fun getFollowRequestNotifications(maxId: String?): AccountPage =
        doRequestWithHeaders<List<FollowNotificationResponse>, AccountPage>(
            requestUrl = "${requestHost()}/api/v1/notifications",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { notifications, headers ->
                // Servers predating types[] can return unrelated notifications.
                val accounts = notifications.filter { it.type == "follow_request" }.mapNotNull { it.account }
                AccountPage(accounts.map(AccountMapper::map), headers.nextMaxId())
            },
        ) {
            url {
                parameters.append("types[]", "follow_request")
                maxId?.let { parameters.append("max_id", it) }
            }
        }
}

package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.network.mapper.AlertMapper
import com.sedsoftware.tackle.network.response.AlertPolicyResponse
import com.sedsoftware.tackle.network.response.AlertRequestResponse
import com.sedsoftware.tackle.network.response.MergedResponse
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.appendPathSegments
import kotlinx.serialization.SerializationException

internal abstract class TackleAlertRequestsApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleConversationsApi(domainProvider, tokenProvider) {

    private suspend fun requestsUrl() = "${requestHost()}/api/v1/notifications/requests"

    override suspend fun alertPolicy(): AlertPolicy =
        doRequest<AlertPolicyResponse, AlertPolicy>(
            requestUrl = "${requestHost()}/api/v2/notifications/policy",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = AlertMapper::policy,
        )

    override suspend fun updateAlertPolicy(policy: AlertPolicy): AlertPolicy =
        doRequest<AlertPolicyResponse, AlertPolicy>(
            requestUrl = "${requestHost()}/api/v2/notifications/policy",
            requestMethod = HttpMethod.Patch,
            authenticated = true,
            responseMapper = AlertMapper::policy,
        ) {
            val fields = Parameters.build {
                append("for_not_following", policy.notFollowing.name.lowercase())
                append("for_not_followers", policy.notFollowers.name.lowercase())
                append("for_new_accounts", policy.newAccounts.name.lowercase())
                append("for_private_mentions", policy.privateMentions.name.lowercase())
                append("for_limited_accounts", policy.limitedAccounts.name.lowercase())
            }
            setBody(FormDataContent(fields))
        }

    override suspend fun alertRequests(maxId: String?): AlertRequestPage =
        doRequestWithHeaders<List<AlertRequestResponse>, AlertRequestPage>(
            requestUrl = requestsUrl(),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { rows, headers -> AlertRequestPage(rows.map(AlertMapper::request), headers.nextMaxId()) },
        ) {
            url { maxId?.let { parameters.append("max_id", it) } }
        }

    override suspend fun alertRequest(id: String): AlertRequest =
        doRequest<AlertRequestResponse, AlertRequest>(
            requestUrl = requestsUrl(),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { row ->
                AlertMapper.request(row).takeIf { it.id == id } ?: throw SerializationException("Unexpected notification request ID")
            },
        ) { url { appendPathSegments(id, encodeSlash = true) } }

    override suspend fun respondToAlertRequest(id: String, accept: Boolean) =
        executeRequest(requestsUrl(), HttpMethod.Post, authenticated = true, responseMapper = { Unit }) {
            url { appendPathSegments(id, if (accept) "accept" else "dismiss", encodeSlash = true) }
        }

    override suspend fun respondToAlertRequests(ids: List<String>, accept: Boolean) =
        executeRequest(requestsUrl(), HttpMethod.Post, authenticated = true, responseMapper = { Unit }) {
            url { appendPathSegments(if (accept) "accept" else "dismiss") }
            setBody(FormDataContent(Parameters.build { appendAll("id[]", ids) }))
        }

    override suspend fun alertRequestsMerged(): Boolean =
        doRequest<MergedResponse, Boolean>(
            requestUrl = "${requestsUrl()}/merged",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { it.merged },
        )
}

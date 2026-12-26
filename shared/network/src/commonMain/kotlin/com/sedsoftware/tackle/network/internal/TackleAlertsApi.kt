package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.AlertMapper
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.AlertResponse
import com.sedsoftware.tackle.network.response.GroupedAlertsResponse
import com.sedsoftware.tackle.network.response.UnreadResponse
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import kotlinx.serialization.SerializationException

internal abstract class TackleAlertsApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleAlertRequestsApi(domainProvider, tokenProvider) {

    override suspend fun alerts(type: String?, maxId: String?, grouped: Boolean): AlertPage {
        if (!grouped) return individualAlerts(type, maxId)
        return try {
            doRequestWithHeaders<GroupedAlertsResponse, AlertPage>(
                requestUrl = notificationsUrl(true),
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { page, headers -> AlertPage(AlertMapper.groups(page), headers.nextMaxId()) },
            ) { alertParameters(type, maxId) }
        } catch (error: RemoteServerException) {
            // Never switch APIs underneath a cursor or mask auth, rate-limit or server errors.
            if (maxId != null || !error.unsupported()) throw error
            individualAlerts(type, null)
        }
    }

    private suspend fun individualAlerts(type: String?, maxId: String?): AlertPage =
        doRequestWithHeaders<List<AlertResponse>, AlertPage>(
            requestUrl = notificationsUrl(false),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { page, headers ->
                AlertPage(page.map(AlertMapper::individual), headers.nextMaxId(), grouped = false)
            },
        ) { alertParameters(type, maxId) }

    private fun HttpRequestBuilder.alertParameters(type: String?, maxId: String?) {
        url {
            type?.let { parameters.append("types[]", it) }
            maxId?.let { parameters.append("max_id", it) }
        }
    }

    override suspend fun alert(key: String, grouped: Boolean): Alert =
        if (grouped) {
            doRequest<GroupedAlertsResponse, Alert>(
                requestUrl = notificationsUrl(true),
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { page ->
                    AlertMapper.groups(page).singleOrNull { it.key == key } ?: throw SerializationException("Missing group")
                },
            ) { url { appendPathSegments(key, encodeSlash = true) } }
        } else {
            doRequest<AlertResponse, Alert>(
                requestUrl = notificationsUrl(false),
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { row ->
                    AlertMapper.individual(row).takeIf { it.key == key } ?: throw SerializationException("Unexpected notification ID")
                },
            ) { url { appendPathSegments(key, encodeSlash = true) } }
        }

    override suspend fun alertAccounts(key: String, maxId: String?): AccountPage =
        doRequestWithHeaders<List<AccountResponse>, AccountPage>(
            requestUrl = notificationsUrl(true),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { rows, headers -> AccountPage(rows.map(AccountMapper::map), headers.nextMaxId()) },
        ) {
            url {
                appendPathSegments(key, "accounts", encodeSlash = true)
                maxId?.let { parameters.append("max_id", it) }
            }
        }

    override suspend fun unreadAlerts(grouped: Boolean): Int? =
        try {
            doRequest<UnreadResponse, Int>(
                requestUrl = "${notificationsUrl(grouped)}/unread_count",
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { it.count },
            ) { url { parameters.append("exclude_types[]", "follow_request") } }
        } catch (error: RemoteServerException) {
            if (!error.unsupported()) throw error
            null
        }

    override suspend fun dismissAlert(key: String, grouped: Boolean) =
        executeRequest(notificationsUrl(grouped), HttpMethod.Post, authenticated = true, responseMapper = { Unit }) {
            url { appendPathSegments(key, "dismiss", encodeSlash = true) }
        }

    override suspend fun clearAlerts() =
        executeRequest("${notificationsUrl(false)}/clear", HttpMethod.Post, authenticated = true, responseMapper = { Unit })

    private suspend fun notificationsUrl(grouped: Boolean): String =
        if (grouped) "${requestHost()}/api/v2/notifications" else "${requestHost()}/api/v1/notifications"

    private fun RemoteServerException.unsupported(): Boolean =
        code == HttpStatusCode.NotFound.value || code == HttpStatusCode.MethodNotAllowed.value
}

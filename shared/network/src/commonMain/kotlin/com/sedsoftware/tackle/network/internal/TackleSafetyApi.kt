package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.api.SafetyApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.DomainPage
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.RuleMapper
import com.sedsoftware.tackle.network.mapper.StatusListMapper
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.RuleItemResponse
import com.sedsoftware.tackle.network.response.SafetyRelationshipResponse
import com.sedsoftware.tackle.network.response.StatusResponse
import io.ktor.client.call.body
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.appendPathSegments
import io.ktor.http.parametersOf
import kotlinx.serialization.SerializationException

@kotlinx.serialization.Serializable
private data class ReportReceipt(val id: String)

internal open class TackleSafetyApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleSafetyFiltersApi(domainProvider, tokenProvider), SafetyApi {

    override suspend fun getSafetyRelationship(id: String): SafetyRelationship =
        doRequest<List<SafetyRelationshipResponse>, SafetyRelationship>(
            requestUrl = "${requestHost()}/api/v1/accounts/relationships",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { rows -> rows.singleOrNull().relationship(id) },
        ) {
            url { parameters.append("id[]", id) }
        }

    override suspend fun muteAccount(id: String, notifications: Boolean): SafetyRelationship =
        changeRelationship(id, "mute", parametersOf("notifications", notifications.toString()))

    override suspend fun unmuteAccount(id: String): SafetyRelationship = changeRelationship(id, "unmute")

    override suspend fun setAccountBlocked(id: String, blocked: Boolean): SafetyRelationship =
        changeRelationship(id, if (blocked) "block" else "unblock")

    private suspend fun changeRelationship(id: String, action: String, form: Parameters? = null): SafetyRelationship =
        doRequest<SafetyRelationshipResponse, SafetyRelationship>(
            requestUrl = "${requestHost()}/api/v1/accounts",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { it.relationship(id) },
        ) {
            url { appendPathSegments(id, action, encodeSlash = true) }
            if (form != null) setBody(FormDataContent(form))
        }

    private fun SafetyRelationshipResponse?.relationship(accountId: String): SafetyRelationship {
        if (this == null || id != accountId) throw SerializationException("Expected relationship for requested account")
        return SafetyRelationship(id, blocking, muting, mutingNotifications, domainBlocking)
    }

    override suspend fun setDomainBlocked(domain: String, blocked: Boolean) =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/domain_blocks",
            requestMethod = if (blocked) HttpMethod.Post else HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            setBody(FormDataContent(parametersOf("domain", domain)))
        }

    override suspend fun getMutes(maxId: String?): AccountPage = accountPage("mutes", maxId)

    override suspend fun getBlocks(maxId: String?): AccountPage = accountPage("blocks", maxId)

    private suspend fun accountPage(path: String, maxId: String?): AccountPage =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/$path",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK) throw SerializationException("Incomplete account page")
                val rows = json.decodeFromString<List<AccountResponse>>(response.body())
                if (rows.any { it.id.isBlank() || it.acct.isBlank() }) throw SerializationException("Invalid account")
                AccountPage(rows.map(AccountMapper::map), response.headers.verifiedNextMaxId())
            },
        ) {
            url { maxId?.let { parameters.append("max_id", it) } }
        }

    override suspend fun getDomainBlocks(maxId: String?): DomainPage =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/domain_blocks",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK) throw SerializationException("Incomplete domain page")
                val rows = json.decodeFromString<List<String>>(response.body())
                if (rows.any { it.isBlank() }) throw SerializationException("Invalid domain")
                DomainPage(rows, response.headers.verifiedNextMaxId())
            },
        ) {
            url { maxId?.let { parameters.append("max_id", it) } }
        }

    override suspend fun getRules(): List<Rule> =
        doRequest<List<RuleItemResponse>, List<Rule>>(
            requestUrl = "${requestHost()}/api/v1/instance/rules",
            requestMethod = HttpMethod.Get,
            authenticated = false,
            responseMapper = { rules -> rules.map(RuleMapper::map) },
        )

    override suspend fun reportStatuses(id: String, maxId: String?): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "${requestHost()}/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { rows, headers -> StatusPage(StatusListMapper.map(rows), headers.nextMaxId()) },
        ) {
            url {
                appendPathSegments(id, "statuses", encodeSlash = true)
                parameters.append("exclude_reblogs", "true")
                maxId?.let { parameters.append("max_id", it) }
            }
        }

    override suspend fun reportAccount(report: AccountReport) =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/reports",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.Created) {
                    throw SerializationException("Unconfirmed report response")
                }
                val receipt = json.decodeFromString<ReportReceipt>(response.body<String>())
                if (receipt.id.isBlank() || receipt.id != receipt.id.trim()) {
                    throw SerializationException("Missing report ID")
                }
            },
        ) {
            val body = Parameters.build {
                append("account_id", report.accountId)
                append("category", report.category)
                append("comment", report.comment)
                report.ruleIds.forEach { append("rule_ids[]", it) }
                report.statusIds.forEach { append("status_ids[]", it) }
            }
            setBody(FormDataContent(body))
        }
}

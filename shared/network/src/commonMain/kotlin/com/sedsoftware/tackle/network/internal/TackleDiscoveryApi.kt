package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.PreviewCardMapper
import com.sedsoftware.tackle.network.mapper.StatusListMapper
import com.sedsoftware.tackle.network.mapper.TagMapper
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.HashTagResponse
import com.sedsoftware.tackle.network.response.PreviewCardResponse
import com.sedsoftware.tackle.network.response.StatusResponse
import com.sedsoftware.tackle.network.response.SuggestionResponse
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments

internal class TackleDiscoveryApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : BaseApi(domainProvider, tokenProvider), DiscoveryApi {

    override suspend fun getTrendingTags(offset: Int, limit: Int): List<HashTag> =
        trends<HashTagResponse, HashTag>("tags", offset, limit) { it.map(TagMapper::map) }

    override suspend fun getTrendingStatuses(offset: Int, limit: Int): List<Status> =
        trends("statuses", offset, limit, StatusListMapper::map)

    override suspend fun getTrendingLinks(offset: Int, limit: Int): List<PreviewCard> =
        trends<PreviewCardResponse, PreviewCard>("links", offset, limit) { it.map(PreviewCardMapper::map) }

    private suspend inline fun <reified From, To> trends(
        category: String,
        offset: Int,
        limit: Int,
        mapper: (List<From>) -> List<To>,
    ): List<To> =
        doRequest(
            requestUrl = "$instanceUrl/api/v1/trends/$category",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = mapper,
        ) {
            parameter("offset", offset)
            parameter("limit", limit)
        }

    override suspend fun getLinkTimeline(url: String, maxId: String?, limit: Int): StatusPage {
        val articleUrl = url
        return doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/timelines/link",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { statuses, headers -> StatusPage(StatusListMapper.map(statuses), headers.nextMaxId()) },
        ) {
            parameter("url", articleUrl)
            parameter("max_id", maxId)
            parameter("limit", limit)
        }
    }

    override suspend fun getDirectory(offset: Int, limit: Int, local: Boolean, active: Boolean): List<Account> =
        doRequest<List<AccountResponse>, List<Account>>(
            requestUrl = "$instanceUrl/api/v1/directory",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { it.map(AccountMapper::map) },
        ) {
            parameter("offset", offset)
            parameter("limit", limit)
            parameter("local", local)
            parameter("order", if (active) "active" else "new")
        }

    override suspend fun getSuggestions(limit: Int): List<Account> =
        doRequest<List<SuggestionResponse>, List<Account>>(
            requestUrl = "$instanceUrl/api/v2/suggestions",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { suggestions -> suggestions.map { AccountMapper.map(it.account) } },
        ) {
            parameter("limit", limit)
        }

    override suspend fun dismissSuggestion(accountId: String) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/suggestions",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(accountId, encodeSlash = true) }
        }

    override suspend fun getTag(name: String): HashTag = tagRequest(name)

    override suspend fun followTag(name: String): HashTag = tagRequest(name, "follow")

    override suspend fun unfollowTag(name: String): HashTag = tagRequest(name, "unfollow")

    private suspend fun tagRequest(name: String, action: String? = null): HashTag =
        doRequest(
            requestUrl = "$instanceUrl/api/v1/tags",
            requestMethod = if (action == null) HttpMethod.Get else HttpMethod.Post,
            authenticated = true,
            responseMapper = TagMapper::map,
        ) {
            url {
                appendPathSegments(name.trimStart('#'), encodeSlash = true)
                action?.let { appendPathSegments(it) }
            }
        }

    override suspend fun getFollowedTags(maxId: String?, limit: Int): HashTagPage =
        doRequestWithHeaders<List<HashTagResponse>, HashTagPage>(
            requestUrl = "$instanceUrl/api/v1/followed_tags",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { tags, headers -> HashTagPage(tags.map(TagMapper::map), headers.nextMaxId()) },
        ) {
            parameter("max_id", maxId)
            parameter("limit", limit)
        }
}

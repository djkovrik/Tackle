package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.api.SafetyFiltersApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.network.mapper.FilterResultMapper
import com.sedsoftware.tackle.network.response.FilterKeywordResponse
import com.sedsoftware.tackle.network.response.FilterResponse
import com.sedsoftware.tackle.network.response.FilterStatusResponse
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.appendPathSegments
import io.ktor.http.parametersOf

internal abstract class TackleSafetyFiltersApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : BaseApi(domainProvider, tokenProvider), SafetyFiltersApi {
    private suspend fun filtersUrl() = "${requestHost()}/api/v2/filters"

    override suspend fun getFilters(): List<Filter> =
        doRequest<List<FilterResponse>, List<Filter>>(
            requestUrl = filtersUrl(),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { filters -> filters.map(FilterResultMapper::mapResponse) },
        )

    override suspend fun getFilter(id: String): Filter =
        doRequest<FilterResponse, Filter>(
            requestUrl = filtersUrl(),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = FilterResultMapper::mapResponse,
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }

    override suspend fun createFilter(update: FilterUpdate): Filter = saveFilter(null, update)

    override suspend fun updateFilter(id: String, update: FilterUpdate): Filter = saveFilter(id, update)

    private suspend fun saveFilter(id: String?, update: FilterUpdate): Filter =
        doRequest<FilterResponse, Filter>(
            requestUrl = filtersUrl(),
            requestMethod = if (id == null) HttpMethod.Post else HttpMethod.Put,
            authenticated = true,
            responseMapper = FilterResultMapper::mapResponse,
        ) {
            if (id != null) url { appendPathSegments(id, encodeSlash = true) }
            val body = Parameters.build {
                append("title", update.title)
                update.context.forEach { append("context[]", it.name.lowercase()) }
                append("filter_action", update.filterAction.name.lowercase())
                // Mastodon treats a literal 0 as "expire now". A blank interval clears the deadline.
                update.expiresIn?.let { append("expires_in", if (it == 0) "" else it.toString()) }
            }
            setBody(FormDataContent(body))
        }

    override suspend fun deleteFilter(id: String) = remove(id)

    override suspend fun addFilterKeyword(filterId: String, keyword: String, wholeWord: Boolean): FilterKeyword =
        saveKeyword(HttpMethod.Post, keyword, wholeWord, filterId, "keywords")

    override suspend fun updateFilterKeyword(id: String, keyword: String, wholeWord: Boolean): FilterKeyword =
        saveKeyword(HttpMethod.Put, keyword, wholeWord, "keywords", id)

    private suspend fun saveKeyword(method: HttpMethod, keyword: String, wholeWord: Boolean, vararg path: String): FilterKeyword =
        doRequest<FilterKeywordResponse, FilterKeyword>(
            requestUrl = filtersUrl(),
            requestMethod = method,
            authenticated = true,
            responseMapper = FilterResultMapper::mapKeyword,
        ) {
            url { appendPathSegments(path.toList(), encodeSlash = true) }
            val body = Parameters.build {
                append("keyword", keyword)
                append("whole_word", wholeWord.toString())
            }
            setBody(FormDataContent(body))
        }

    override suspend fun deleteFilterKeyword(id: String) = remove("keywords", id)

    override suspend fun addFilterStatus(filterId: String, statusId: String): FilterStatus =
        doRequest<FilterStatusResponse, FilterStatus>(
            requestUrl = filtersUrl(),
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = FilterResultMapper::mapStatus,
        ) {
            url { appendPathSegments(filterId, "statuses", encodeSlash = true) }
            setBody(FormDataContent(parametersOf("status_id", statusId)))
        }

    override suspend fun deleteFilterStatus(id: String) = remove("statuses", id)

    private suspend fun remove(vararg path: String) =
        executeRequest(
            requestUrl = filtersUrl(),
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(path.toList(), encodeSlash = true) }
        }
}

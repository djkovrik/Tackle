package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.network.mapper.MastodonListMapper
import com.sedsoftware.tackle.network.request.ListAccountsRequest
import com.sedsoftware.tackle.network.request.ListRequest
import com.sedsoftware.tackle.network.response.MastodonListResponse
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType

internal abstract class TackleListsApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleLibraryApi(domainProvider, tokenProvider) {

    override suspend fun getLists(): List<MastodonList> =
        doRequest<List<MastodonListResponse>, List<MastodonList>>(
            requestUrl = "${mediaHost()}/api/v1/lists",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { lists -> lists.map(MastodonListMapper::map) },
        )

    override suspend fun getAccountLists(accountId: String): List<MastodonList> =
        doRequest<List<MastodonListResponse>, List<MastodonList>>(
            requestUrl = "${mediaHost()}/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { lists -> lists.map(MastodonListMapper::map) },
        ) {
            url { appendPathSegments(accountId, "lists", encodeSlash = true) }
        }

    override suspend fun getList(id: String): MastodonList =
        doRequest<MastodonListResponse, MastodonList>(
            requestUrl = "${mediaHost()}/api/v1/lists",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = MastodonListMapper::map,
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }

    override suspend fun createList(params: ParamsList): MastodonList = saveList(null, params)

    override suspend fun updateList(id: String, params: ParamsList): MastodonList = saveList(id, params)

    private suspend fun saveList(id: String?, params: ParamsList): MastodonList =
        doRequest<MastodonListResponse, MastodonList>(
            requestUrl = "${mediaHost()}/api/v1/lists",
            requestMethod = if (id == null) HttpMethod.Post else HttpMethod.Put,
            authenticated = true,
            responseMapper = MastodonListMapper::map,
        ) {
            if (id != null) url { appendPathSegments(id, encodeSlash = true) }
            contentType(ContentType.Application.Json)
            setBody(ListRequest(params.title, params.repliesPolicy?.name?.lowercase(), params.exclusive))
        }

    override suspend fun deleteList(id: String) =
        executeRequest(
            requestUrl = "${mediaHost()}/api/v1/lists",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }

    override suspend fun addListAccounts(id: String, accountIds: List<String>) =
        changeMembers(id, accountIds, HttpMethod.Post)

    override suspend fun removeListAccounts(id: String, accountIds: List<String>) =
        changeMembers(id, accountIds, HttpMethod.Delete)

    private suspend fun changeMembers(id: String, accountIds: List<String>, method: HttpMethod) =
        executeRequest(
            requestUrl = "${mediaHost()}/api/v1/lists",
            requestMethod = method,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(id, "accounts", encodeSlash = true) }
            contentType(ContentType.Application.Json)
            setBody(ListAccountsRequest(accountIds))
        }
}

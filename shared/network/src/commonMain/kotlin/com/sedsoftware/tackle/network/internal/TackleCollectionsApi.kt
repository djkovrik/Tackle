package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import com.sedsoftware.tackle.network.mapper.CollectionMapper
import com.sedsoftware.tackle.network.request.CollectionItemRequest
import com.sedsoftware.tackle.network.request.CollectionRequest
import com.sedsoftware.tackle.network.response.CollectionsResponse
import com.sedsoftware.tackle.network.response.WrappedCollectionItemResponse
import com.sedsoftware.tackle.network.response.WrappedCollectionResponse
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import kotlinx.serialization.SerializationException

internal class TackleCollectionsApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : BaseApi(domainProvider, tokenProvider), CollectionsApi {

    override suspend fun getCollections(accountId: String, offset: Int): CollectionsPage =
        page(accountId, "collections", offset)

    override suspend fun getInCollections(accountId: String, offset: Int): CollectionsPage =
        page(accountId, "in_collections", offset)

    private suspend fun page(accountId: String, resource: String, offset: Int): CollectionsPage =
        doRequestWithHeaders<CollectionsResponse, CollectionsPage>(
            requestUrl = "$instanceUrl/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response, headers ->
                CollectionsPage(
                    collections = response.collections.map(CollectionMapper::map),
                    nextOffset = headers.nextOffset()?.takeIf { it > offset },
                )
            },
        ) {
            url {
                appendPathSegments(accountId, resource, encodeSlash = true)
                parameters.append("offset", offset.toString())
            }
        }

    override suspend fun getCollection(id: String): AccountCollection =
        doRequest<WrappedCollectionResponse, AccountCollection>(
            requestUrl = "$instanceUrl/api/v1/collections",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { CollectionMapper.map(it, id) },
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }

    override suspend fun createCollection(draft: CollectionDraft): AccountCollection =
        saveCollection(null, draft)

    override suspend fun updateCollection(id: String, draft: CollectionDraft): AccountCollection =
        saveCollection(id, draft)

    private suspend fun saveCollection(id: String?, draft: CollectionDraft): AccountCollection =
        doRequest<WrappedCollectionResponse, AccountCollection>(
            requestUrl = "$instanceUrl/api/v1/collections",
            requestMethod = if (id == null) HttpMethod.Post else HttpMethod.Patch,
            authenticated = true,
            responseMapper = { CollectionMapper.map(it, id) },
        ) {
            if (id != null) url { appendPathSegments(id, encodeSlash = true) }
            contentType(ContentType.Application.Json)
            setBody(CollectionRequest(draft.name, draft.description, draft.discoverable, draft.sensitive))
        }

    override suspend fun addCollectionItem(collectionId: String, accountId: String): CollectionItem =
        doRequest<WrappedCollectionItemResponse, CollectionItem>(
            requestUrl = "$instanceUrl/api/v1/collections",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { response ->
                val item = response.item
                if (item.accountId != null && item.accountId != accountId) throw SerializationException("Unexpected account ID")
                CollectionMapper.mapItem(item)
            },
        ) {
            url { appendPathSegments(collectionId, "items", encodeSlash = true) }
            contentType(ContentType.Application.Json)
            setBody(CollectionItemRequest(accountId))
        }

    override suspend fun deleteCollection(id: String) =
        emptyResponse(HttpMethod.Delete, id)

    override suspend fun removeCollectionItem(collectionId: String, itemId: String) =
        emptyResponse(HttpMethod.Delete, collectionId, "items", itemId)

    override suspend fun revokeCollectionItem(collectionId: String, itemId: String) =
        emptyResponse(HttpMethod.Post, collectionId, "items", itemId, "revoke")

    private suspend fun emptyResponse(method: HttpMethod, vararg path: String) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/collections",
            requestMethod = method,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(path.toList(), encodeSlash = true) }
        }
}

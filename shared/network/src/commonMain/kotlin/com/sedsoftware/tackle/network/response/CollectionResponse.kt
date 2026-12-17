package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class CollectionsResponse(
    @SerialName("collections") val collections: List<CollectionResponse>,
)

@Serializable
internal class WrappedCollectionResponse(
    @SerialName("collection") val collection: CollectionResponse,
    @SerialName("accounts") val accounts: List<AccountResponse> = emptyList(),
)

@Serializable
internal class CollectionResponse(
    @SerialName("id") val id: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("name") val name: String,
    @SerialName("description") val description: String? = null,
    @SerialName("url") val url: String? = null,
    @SerialName("discoverable") val discoverable: Boolean,
    @SerialName("sensitive") val sensitive: Boolean,
    @SerialName("items") val items: List<CollectionItemResponse>,
)

@Serializable
internal class WrappedCollectionItemResponse(
    @SerialName("collection_item") val item: CollectionItemResponse,
)

@Serializable
internal class CollectionItemResponse(
    @SerialName("id") val id: String,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("state") val state: String,
)

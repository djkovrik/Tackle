package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage

/** Mastodon API 10+. Reads require read:collections, changes require write:collections. */
interface CollectionsApi {
    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#get_collections">Collections by account</a> */
    suspend fun getCollections(accountId: String, offset: Int = 0): CollectionsPage

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#in_collections">Where I am featured</a> */
    suspend fun getInCollections(accountId: String, offset: Int = 0): CollectionsPage

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#get_collection">Collection with accounts</a> */
    suspend fun getCollection(id: String): AccountCollection

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#create">Create a collection</a> */
    suspend fun createCollection(draft: CollectionDraft): AccountCollection

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#update_collection">Edit metadata</a> */
    suspend fun updateCollection(id: String, draft: CollectionDraft): AccountCollection

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#delete_collection">Delete a collection</a> */
    suspend fun deleteCollection(id: String)

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#add_account">Add a consenting account</a> */
    suspend fun addCollectionItem(collectionId: String, accountId: String): CollectionItem

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#remove_account">Remove an item</a> */
    suspend fun removeCollectionItem(collectionId: String, itemId: String)

    /** @see <a href="https://docs.joinmastodon.org/methods/collections/#revoke_item">Revoke my consent</a> */
    suspend fun revokeCollectionItem(collectionId: String, itemId: String)
}

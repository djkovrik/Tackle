package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.network.response.CollectionItemResponse
import com.sedsoftware.tackle.network.response.CollectionResponse
import com.sedsoftware.tackle.network.response.WrappedCollectionResponse
import kotlinx.serialization.SerializationException

internal object CollectionMapper {

    fun map(from: WrappedCollectionResponse, expectedId: String?): AccountCollection {
        if (expectedId != null && from.collection.id != expectedId) throw SerializationException("Unexpected collection ID")
        return map(from.collection).copy(accounts = from.accounts.map(AccountMapper::map))
    }

    fun map(from: CollectionResponse): AccountCollection =
        AccountCollection(
            id = from.id,
            accountId = from.accountId,
            name = from.name,
            description = from.description.orEmpty(),
            discoverable = from.discoverable,
            sensitive = from.sensitive,
            items = from.items.map(::mapItem),
            url = from.url.orEmpty(),
        )

    fun mapItem(from: CollectionItemResponse): CollectionItem =
        CollectionItem(id = from.id, accountId = from.accountId, state = from.state)
}

package com.sedsoftware.tackle.discover.collections.domain

import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft

internal class CollectionsManager(
    private val api: CollectionsApi,
    private val profileId: String,
    private val lookupAccount: suspend (String) -> Account,
) {
    suspend fun load(model: Model): Model {
        val offset = model.nextOffset ?: 0
        val page = when (model.section) {
            Section.PROFILE -> api.getCollections(profileId, offset)
            Section.FEATURED -> api.getInCollections(model.viewerId, offset)
        }
        // in_collections can still include a relationship after consent was revoked.
        val visible = if (model.section == Section.FEATURED) {
            page.collections.filter { collection ->
                collection.items.any { it.accountId == model.viewerId && it.state == "accepted" }
            }
        } else {
            page.collections
        }
        return model.copy(
            collections = (model.collections + visible).distinctBy { it.id },
            nextOffset = page.nextOffset?.takeIf { it > offset },
        )
    }

    suspend fun detail(id: String): AccountCollection = api.getCollection(id).also { check(it.id == id) }

    fun valid(draft: CollectionDraft): Boolean =
        draft.name.isNotBlank() && draft.name.characterCount() <= CollectionsComponent.MAX_NAME &&
            draft.description.characterCount() <= CollectionsComponent.MAX_DESCRIPTION

    private fun String.characterCount(): Int = count { !it.isLowSurrogate() }

    suspend fun create(draft: CollectionDraft): AccountCollection =
        api.createCollection(draft).also { check(it.id.isNotBlank() && it.accountId == profileId) }

    suspend fun update(selected: AccountCollection, draft: CollectionDraft): AccountCollection {
        val updated = api.updateCollection(selected.id, draft)
        check(updated.id == selected.id && updated.accountId == selected.accountId)
        // PATCH returns a wrapped collection without the account objects supplied by GET.
        return updated.copy(accounts = selected.accounts)
    }

    suspend fun delete(id: String) = api.deleteCollection(id)

    suspend fun lookup(address: String): Account = lookupAccount(address).also { check(it.id.isNotBlank()) }

    suspend fun add(selected: AccountCollection, account: Account): AccountCollection {
        val item = api.addCollectionItem(selected.id, account.id)
        check(item.id.isNotBlank() && item.accountId == account.id && selected.items.none { it.id == item.id })
        return selected.copy(
            items = selected.items + item,
            accounts = (selected.accounts + account).distinctBy { it.id },
        )
    }

    suspend fun remove(selected: AccountCollection, itemId: String, revoke: Boolean): AccountCollection {
        if (revoke) api.revokeCollectionItem(selected.id, itemId) else api.removeCollectionItem(selected.id, itemId)
        val remaining = selected.items.filterNot { it.id == itemId }
        return selected.copy(
            items = remaining,
            accounts = selected.accounts.filter { account ->
                account.id == selected.accountId || remaining.any { it.accountId == account.id }
            },
        )
    }
}

package com.sedsoftware.tackle.discover.collections.domain

import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.utils.extension.webDestination
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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

    // A name match cannot identify the result of a lost POST. Never adopt it as a successful write.
    suspend fun reconcileCreation(model: Model, sent: CollectionDraft): Model {
        var page = model.copy(nextOffset = null, collections = emptyList())
        var duplicate: Boolean
        var remaining = MAX_RECONCILIATION_PAGES
        do {
            currentCoroutineContext().ensureActive()
            check(remaining-- > 0)
            page = load(page)
            duplicate = page.collections.any { it.name.trim().equals(sent.name.trim(), ignoreCase = true) }
        } while (!duplicate && page.nextOffset != null)
        return page.copy(
            collections = (page.collections + model.collections).distinctBy { it.id },
            possibleDuplicate = duplicate,
            unconfirmed = if (duplicate) sent else null,
        )
    }

    suspend fun detail(id: String): AccountCollection = api.getCollection(id).also { check(it.id == id) }

    suspend fun create(draft: CollectionDraft): AccountCollection =
        api.createCollection(draft).also { check(it.id.isNotBlank() && it.accountId == profileId) }

    suspend fun update(selected: AccountCollection, draft: CollectionDraft): AccountCollection {
        val updated = api.updateCollection(selected.id, draft)
        check(updated.id == selected.id && updated.accountId == selected.accountId)
        // PATCH returns a wrapped collection without the account objects supplied by GET.
        return updated.copy(accounts = selected.accounts)
    }

    suspend fun delete(id: String) = api.deleteCollection(id)

    suspend fun lookup(address: String): Account {
        val account = lookupAccount(address)
        check(account.id.isNotBlank() && account.acct.isNotBlank())
        val host = webDestination(account.url)?.host
        val full = if ('@' in account.acct) account.acct else "${account.acct}@${checkNotNull(host)}"
        check(full.substringBefore('@').isNotBlank() && full.substringAfter('@').isNotBlank())
        check(address.equals(account.acct, ignoreCase = true) || address.equals(full, ignoreCase = true))
        return account.copy(acct = full)
    }

    suspend fun add(selected: AccountCollection, account: Account): AccountCollection {
        val item = api.addCollectionItem(selected.id, account.id)
        check(item.id.isNotBlank() && item.accountId == account.id && selected.items.none { it.id == item.id })
        check(item.state == "accepted" || item.state == "pending")
        return selected.copy(
            items = listOf(item) + selected.items,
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

    companion object {
        private const val MAX_RECONCILIATION_PAGES = 50

        fun valid(model: Model): Boolean = !model.draft?.name.isNullOrBlank() &&
            model.nameLength <= CollectionsComponent.MAX_NAME && model.descriptionLength <= CollectionsComponent.MAX_DESCRIPTION

        // Count a surrogate pair once. Combining marks and joiners are separate code points.
        fun codePoints(text: String): Int = text.indices.count { index ->
            index == 0 || !text[index].isLowSurrogate() || !text[index - 1].isHighSurrogate()
        }
    }
}

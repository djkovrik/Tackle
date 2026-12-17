package com.sedsoftware.tackle.discover.collections

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval

interface CollectionsComponent {
    enum class Section { PROFILE, FEATURED }
    enum class Feedback { LOAD_FAILED, LOOKUP_FAILED, SAVE_FAILED, INVALID_DRAFT, SAVED }

    data class Model(
        val available: Boolean,
        val viewerId: String,
        val ownProfile: Boolean,
        val section: Section = Section.PROFILE,
        val collections: List<AccountCollection> = emptyList(),
        val nextOffset: Int? = null,
        val detailId: String? = null,
        val selected: AccountCollection? = null,
        val candidate: Account? = null,
        val busy: Boolean = false,
        val feedback: Feedback? = null,
    ) {
        val hasMore: Boolean get() = nextOffset != null && detailId == null
        val ownCollection: Boolean get() = selected?.accountId == viewerId
        val membership: CollectionItem?
            get() = selected?.items?.singleOrNull { it.accountId == viewerId && it.state == "accepted" }
        val canRevoke: Boolean get() = membership != null
        val canAdd: Boolean
            get() = ownCollection && candidate != null && candidate.allowed() &&
                selected != null && selected.items.count { it.state == "pending" || it.state == "accepted" } < MAX_MEMBERS &&
                selected.items.none { it.accountId == candidate.id }

        private fun Account.allowed(): Boolean =
            featureApproval == FeatureApproval.AUTOMATIC || featureApproval == FeatureApproval.MANUAL
    }

    val model: Value<Model>
    fun onSection(section: Section)
    fun onLoadMore()
    fun onOpen(id: String)
    fun onClose()
    fun onRetry()
    fun onCreate(draft: CollectionDraft)
    fun onUpdate(draft: CollectionDraft)
    fun onDelete()
    fun onLookup(handle: String)
    fun onAdd()
    fun onRemove(itemId: String)
    fun onRevoke()

    companion object {
        const val MAX_MEMBERS = 25
        const val MAX_NAME = 40
        const val MAX_DESCRIPTION = 100
        private const val MIN_API = 10

        fun supported(mastodonApiVersion: Int?): Boolean = mastodonApiVersion != null && mastodonApiVersion >= MIN_API
    }
}

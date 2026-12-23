package com.sedsoftware.tackle.discover.collections

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval

interface CollectionEditor {
    fun onEdit(draft: CollectionDraft)
    fun onAddressChange(address: String)
    fun onCreate(draft: CollectionDraft)
    fun onUpdate(draft: CollectionDraft)
}

interface CollectionsComponent : CollectionEditor {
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
        val draft: CollectionDraft? = null,
        val address: String = "",
        val candidate: Account? = null,
        val busy: Boolean = false,
        val feedback: Feedback? = null,
        val managing: Boolean = false,
        val revealed: Boolean = false,
    ) {
        val inputPaused: Boolean get() = !available && (draft != null || selected != null)
        val hasMore: Boolean get() = nextOffset != null && detailId == null
        val ownCollection: Boolean get() = viewerId.isNotBlank() && selected?.accountId == viewerId
        val membership: CollectionItem?
            get() = selected?.items?.singleOrNull { it.accountId == viewerId && it.state == "accepted" }
                ?.takeIf { it.id.isNotBlank() }
        val canRevoke: Boolean get() = available && !ownCollection && viewerId.isNotBlank() && membership != null
        val canAdd: Boolean
            get() = available && ownCollection && candidate != null && candidate.allowed() &&
                selected != null && selected.items.count { it.state == "pending" || it.state == "accepted" } < MAX_MEMBERS &&
                selected.items.none { it.accountId == candidate.id }

        private fun Account.allowed(): Boolean =
            featureApproval == FeatureApproval.AUTOMATIC || featureApproval == FeatureApproval.MANUAL
    }

    val model: Value<Model>
    fun onAccountBlocked(accountId: String)
    fun onSection(section: Section)
    fun onLoadMore()
    fun onOpen(id: String)
    fun onToggleManage()
    fun onReveal()
    fun onClose()
    fun onRetry()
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

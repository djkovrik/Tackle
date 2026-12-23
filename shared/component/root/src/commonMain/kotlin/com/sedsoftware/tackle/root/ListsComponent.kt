package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList

interface ListEditorActions {
    fun onEdit(id: String?)
    fun onDraft(editor: ListsComponent.Editor, params: ParamsList)
    fun onEditorClose(editor: ListsComponent.Editor)
    fun onEditorCancel(editor: ListsComponent.Editor)
    fun onDiscard(editor: ListsComponent.Editor)
    fun onConfirmDelete(editor: ListsComponent.Editor)
    fun onDeleteRequest(editor: ListsComponent.Editor)
    fun onSubmit(editor: ListsComponent.Editor)
}

interface ListsComponent : ListEditorActions {
    val model: Value<Model>
    fun onBack()
    fun onInvalidate()
    fun onToggleManage()
    fun onRetryRead(failureId: Long)
    fun onRetry()
    fun onRetryChange(failureId: Long)
    fun onRequestRemoval(listId: String, accountId: String)
    fun onCancelRemoval(removal: Removal)
    fun onConfirmRemoval(removal: Removal)
    fun onOpen(id: String)
    fun onMembers(id: String)
    fun onLoadMore()
    fun onSetMembership(id: String, member: Boolean)

    data class Editor(
        val original: MastodonList?,
        val initial: ParamsList,
        val draft: ParamsList = initial,
        val discard: Boolean = false,
        val deleting: Boolean = false,
        val instance: Any = Any(),
    ) {
        val dirty: Boolean get() = initial != draft
    }

    // Consent belongs to one presentation, even when a later dialog shows the same IDs.
    class Removal(val listId: String, val accountId: String)

    data class Model(
        val loading: Boolean = true,
        val failed: Boolean = false,
        val busy: Boolean = false,
        val changeFailed: Boolean = false,
        val revision: Int = 0,
        val capabilities: ListCapabilities? = null,
        val lists: List<MastodonList> = emptyList(),
        val accountHandle: String? = null,
        val following: Boolean = false,
        val memberships: Set<String> = emptySet(),
        val selected: MastodonList? = null,
        val members: List<Account> = emptyList(),
        val hasMore: Boolean = false,
        val managing: Boolean = false,
        val localDomain: String = "",
        val editor: Editor? = null,
        val removal: Removal? = null,
        val deletionFailed: Boolean = false,
        val uncertain: Boolean = false,
        val failureId: Long = 0,
    )
}

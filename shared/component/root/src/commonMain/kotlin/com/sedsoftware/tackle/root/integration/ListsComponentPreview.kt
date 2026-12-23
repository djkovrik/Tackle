package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.root.ListsComponent

class ListsComponentPreview(model: ListsComponent.Model) : ListsComponent {
    override val model: Value<ListsComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onFollowingChanged(following: Boolean) = Unit
    override fun onInvalidate() = Unit
    override fun onToggleManage() = Unit
    override fun onRetryRead(failureId: Long) = Unit
    override fun onRetry() = Unit
    override fun onEdit(id: String?) = Unit
    override fun onDraft(editor: ListsComponent.Editor, params: ParamsList) = Unit
    override fun onEditorClose(editor: ListsComponent.Editor) = Unit
    override fun onEditorCancel(editor: ListsComponent.Editor) = Unit
    override fun onDiscard(editor: ListsComponent.Editor) = Unit
    override fun onConfirmDelete(editor: ListsComponent.Editor) = Unit
    override fun onDeleteRequest(editor: ListsComponent.Editor) = Unit
    override fun onSubmit(editor: ListsComponent.Editor) = Unit
    override fun onRetryChange(failureId: Long) = Unit
    override fun onRequestRemoval(listId: String, accountId: String) = Unit
    override fun onCancelRemoval(removal: ListsComponent.Removal) = Unit
    override fun onConfirmRemoval(removal: ListsComponent.Removal) = Unit
    override fun onOpen(id: String) = Unit
    override fun onMembers(id: String) = Unit
    override fun onLoadMore() = Unit
    override fun onSetMembership(id: String, member: Boolean, source: ListsComponent.Model) = Unit
    override fun onRetryMembership(id: String, source: ListsComponent.Model) = Unit
}

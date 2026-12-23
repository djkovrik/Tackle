package com.sedsoftware.tackle.discover.collections.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.model.CollectionDraft

class CollectionsComponentPreview(initial: Model) : CollectionsComponent {
    override val model: Value<Model> = MutableValue(initial)
    override fun onAccountBlocked(accountId: String) = Unit
    override fun onSection(section: Section) = Unit
    override fun onLoadMore() = Unit
    override fun onOpen(id: String) = Unit
    override fun onToggleManage() = Unit
    override fun onReveal() = Unit
    override fun onClose() = Unit
    override fun onDiscard() = Unit
    override fun onKeepEditing() = Unit
    override fun onRetry() = Unit
    override fun onEdit(draft: CollectionDraft) = Unit
    override fun onAddressChange(address: String) = Unit
    override fun onCreate(draft: CollectionDraft) = Unit
    override fun onUpdate(draft: CollectionDraft) = Unit
    override fun onDelete() = Unit
    override fun onOpenPicker() = Unit
    override fun onLookup(handle: String) = Unit
    override fun onAdd() = Unit
    override fun onRemove(itemId: String) = Unit
    override fun onRevoke() = Unit
}

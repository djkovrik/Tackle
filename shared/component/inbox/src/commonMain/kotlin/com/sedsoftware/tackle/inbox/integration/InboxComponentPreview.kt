package com.sedsoftware.tackle.inbox.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.InboxComponent.Model

class InboxComponentPreview(initial: Model = Model()) : InboxComponent {
    override val model: Value<Model> = MutableValue(initial)

    override fun onAccountBlocked(accountId: String) = Unit
    override fun onBackClick() = Unit
    override fun onNewMessageClick() = Unit
    override fun onConversationClick(id: String) = Unit
    override fun onReadClick(id: String) = Unit
    override fun onRemoveClick(id: String) = Unit
    override fun onRemoveConfirm() = Unit
    override fun onRemoveDismiss() = Unit
    override fun onLoadMore() = Unit
    override fun onRetryClick() = Unit
    override fun refresh() = Unit
    override fun refreshAfterSafetyChange() = Unit
    override fun removeStatus(id: String) = Unit
    override fun updateStatus(status: Status) = Unit
}

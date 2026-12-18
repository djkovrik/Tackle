package com.sedsoftware.tackle.inbox

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.Status

interface InboxComponent {
    val model: Value<Model>

    fun onBackClick()
    fun onNewMessageClick()
    fun onConversationClick(id: String)
    fun onReadClick(id: String)
    fun onRemoveClick(id: String)
    fun onRemoveConfirm()
    fun onRemoveDismiss()
    fun onLoadMore()
    fun onRetryClick()
    fun refresh()
    fun refreshAfterSafetyChange()
    fun removeStatus(id: String)
    fun updateStatus(status: Status)

    data class Model(
        val conversations: List<Conversation> = emptyList(),
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val busyId: String? = null,
        val removing: Conversation? = null,
    )
}

package com.sedsoftware.tackle.inbox

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.FilterAction

val Conversation.canOpenThread: Boolean
    get() = !lastStatus?.id.isNullOrBlank() && generateSequence(lastStatus) { it.reblog }
        .none { post -> post.filtered.any { it.filter.filterAction == FilterAction.HIDE } }

val Conversation.filteredPreview: Boolean
    get() = generateSequence(lastStatus) { it.reblog }.any { it.filtered.isNotEmpty() }

interface InboxUpdates {
    fun onAccountBlocked(accountId: String)
    fun refreshAfterSafetyChange()
    fun removeStatus(id: String)
    fun updateStatus(status: Status)
}

interface InboxComponent : InboxUpdates {
    val model: Value<Model>

    // Callbacks from a detached row or an earlier page must never target its replacement.
    fun ifCurrent(snapshot: Model, action: InboxComponent.() -> Unit) {
        if (snapshot.available && snapshot === model.value) action()
    }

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

    data class Model(
        val conversations: List<Conversation> = emptyList(),
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val busyId: String? = null,
        val removing: Conversation? = null,
        val available: Boolean = true,
        val revision: Long = 0L,
    )
}

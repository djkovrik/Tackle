package com.sedsoftware.tackle.inbox.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.store.InboxStore.Intent
import com.sedsoftware.tackle.inbox.store.InboxStore.Label
import com.sedsoftware.tackle.inbox.store.InboxStore.State

internal interface InboxStore : Store<Intent, State, Label> {

    fun isCurrent(): Boolean

    sealed interface Intent {
        data object Expire : Intent
        data object BlocksChanged : Intent
        data class Refresh(val clear: Boolean = false) : Intent
        data object Retry : Intent
        data object LoadMore : Intent
        data class Read(val id: String) : Intent
        data class Remove(val id: String) : Intent
        data object Confirm : Intent
        data object Dismiss : Intent
        data class StatusChanged(val id: String, val status: Status?) : Intent
    }

    data class State(
        val conversations: List<Conversation> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val nextMaxId: String? = null,
        val busyId: String? = null,
        val removingId: String? = null,
        val available: Boolean = true,
    ) {
        val idle: Boolean get() = !loading && busyId == null && removingId == null
    }

    data class Label(val exception: Throwable)
}

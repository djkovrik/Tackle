package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.State

internal interface ScheduledStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data object LoadMore : Intent
        data object Refresh : Intent
        data object Invalidate : Intent
        data class Reconcile(val id: String, val updated: ScheduledStatus?) : Intent
        data object Retry : Intent
    }

    data class State(
        val items: List<ScheduledStatus> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val nextMaxId: String? = null,
        val pageRevision: Int = 0,
    )

    sealed interface Label {
        data class ErrorCaught(val exception: Throwable) : Label
    }
}

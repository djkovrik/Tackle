package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State

internal interface ScheduledDetailsStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data object Retry : Intent
        data object Delete : Intent
        data class Reschedule(val dateMillis: Long, val hour: Int, val minute: Int) : Intent
    }

    data class State(
        val status: ScheduledStatus? = null,
        val loading: Boolean = true,
        val failed: Boolean = false,
        val gone: Boolean = false,
        val saving: Boolean = false,
        val invalidTime: Boolean = false,
    )

    sealed interface Label {
        data class Saved(val updated: ScheduledStatus?) : Label
        data class ErrorCaught(val exception: Throwable) : Label
    }
}

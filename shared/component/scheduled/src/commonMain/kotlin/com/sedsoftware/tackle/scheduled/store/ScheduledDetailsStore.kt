package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Draft
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State
import kotlinx.datetime.LocalDateTime

internal interface ScheduledDetailsStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data class Reveal(val post: ScheduledStatus, val reveal: Boolean) : Intent
        data object Retry : Intent
        data object Edit : Intent
        data object Menu : Intent
        data class CancelPost(val menu: Panel.Menu) : Intent
        data class Dismiss(val panel: Panel) : Intent
        data class Delete(val confirmation: Panel.Confirm) : Intent
        data class Reschedule(val picker: Panel.Picker, val local: LocalDateTime) : Intent
    }

    data class State(
        val status: ScheduledStatus? = null,
        val loading: Boolean = true,
        val failed: Boolean = false,
        val gone: Boolean = false,
        val saving: Boolean = false,
        val invalidTime: Boolean = false,
        val panel: Panel? = null,
        val draft: Draft? = null,
        val deleting: Boolean = false,
        val revealed: Boolean = false,
    ) {
        val available: Boolean get() = status != null && !saving && panel == null
    }

    sealed interface Label {
        data class Saved(val updated: ScheduledStatus?) : Label
        data class ErrorCaught(val exception: Throwable) : Label
    }
}

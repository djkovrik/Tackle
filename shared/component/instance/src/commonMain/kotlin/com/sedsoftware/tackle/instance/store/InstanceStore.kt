package com.sedsoftware.tackle.instance.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.instance.InstanceComponent.Section.ANNOUNCEMENTS
import com.sedsoftware.tackle.instance.domain.InstanceManager.Change
import com.sedsoftware.tackle.instance.store.InstanceStore.Intent
import com.sedsoftware.tackle.instance.store.InstanceStore.State

internal interface InstanceStore : Store<Intent, State, Nothing> {
    fun isCurrent(): Boolean

    sealed interface Intent {
        data object Refresh : Intent
        data class Retry(val section: Section) : Intent
        data class Read(val id: String) : Intent
        data class React(val id: String, val name: String) : Intent
        data object RetryWrite : Intent
    }

    data class State(
        val model: Model = Model(),
        val freshInfo: Boolean = false,
        val failedWrite: Change? = null,
    ) {
        fun idle(section: Section): Boolean =
            section !in model.loading && (section != ANNOUNCEMENTS || model.busyId == null)

        fun row(id: String): Announcement? =
            if (idle(ANNOUNCEMENTS) && ANNOUNCEMENTS !in model.errors) {
                model.announcements.firstOrNull { it.id == id }
            } else {
                null
            }
    }
}

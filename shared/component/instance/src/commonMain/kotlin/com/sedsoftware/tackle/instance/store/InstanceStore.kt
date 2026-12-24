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
        val awaitingEcho: Set<Change> = emptySet(),
    ) {
        // A newer, explicit toggle supersedes the previous acknowledgement even if its receipt is lost.
        fun writing(change: Change): State = when (change) {
            is Change.Read -> this
            is Change.Reaction -> copy(awaitingEcho = awaitingEcho - change.copy(add = !change.add))
        }

        fun acknowledged(change: Change): State = copy(
            awaitingEcho = awaitingEcho + change,
            model = model.copy(announcements = model.announcements.map { it.withChange(change) }),
        )

        fun reconcile(rows: List<Announcement>): State {
            val byId = rows.associateBy { it.id }
            val remaining = awaitingEcho.filterNot { change ->
                val row = byId[change.id] ?: return@filterNot false
                when (change) {
                    is Change.Read -> row.read
                    is Change.Reaction -> row.reactions.any { it.name == change.name && it.me } == change.add
                }
            }.toSet()
            return copy(
                awaitingEcho = remaining,
                model = model.copy(announcements = rows.map { row ->
                    remaining.fold(row) { current, change -> current.withChange(change) }
                }),
            )
        }

        private fun Announcement.withChange(change: Change): Announcement {
            if (id != change.id) return this
            return when (change) {
                is Change.Read -> copy(read = true)
                is Change.Reaction -> copy(
                    reactions = reactions.map { if (it.name == change.name) it.copy(me = change.add) else it },
                    confirmedAdditions = if (change.add && reactions.none { it.name == change.name }) {
                        confirmedAdditions + change.name
                    } else {
                        confirmedAdditions - change.name
                    },
                )
            }
        }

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

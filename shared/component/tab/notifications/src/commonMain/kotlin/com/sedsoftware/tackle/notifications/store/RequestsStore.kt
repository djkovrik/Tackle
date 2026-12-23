package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Confirmation
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStore.Label
import com.sedsoftware.tackle.notifications.store.RequestsStore.State

internal interface RequestsStore : Store<Intent, State, Label> {
    fun isCurrent(): Boolean

    sealed interface Label {
        data class Error(val cause: Throwable, val revision: Long) : Label
    }

    sealed interface Intent {
        data class Load(val notifications: Boolean, val append: Boolean = false) : Intent
        data class AccountBlocked(val id: String) : Intent
        data class Respond(val id: String, val accept: Boolean) : Intent
        data class Confirm(val prompt: Confirmation) : Intent
        data class Cancel(val prompt: Confirmation) : Intent
        data object Expire : Intent
        data object Leave : Intent
        data object Retry : Intent
    }

    data class Decision(val account: Account, val accepted: Boolean)

    data class State(
        val model: Model = Model(),
        val nextMaxId: String? = null,
        val failedLoad: Intent.Load? = null,
        val notified: Set<String> = emptySet(),
        val blockedSinceRefresh: Set<String> = emptySet(),
        val settled: Set<String> = emptySet(),
        val handled: Map<String, Decision> = emptyMap(),
    ) {
        val busy: Boolean get() = model.loading || model.busyId != null || model.confirmation != null

        fun actionable(id: String): Boolean = with(model) {
            uncertainId == null && id.isNotBlank() && items.any { it.id == id } && id !in outcomes && id !in inactive && id !in unverified
        }
    }
}

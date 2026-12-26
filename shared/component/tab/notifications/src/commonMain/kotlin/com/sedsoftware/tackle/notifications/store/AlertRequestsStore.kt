package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.State

internal interface AlertRequestsStore : Store<Intent, State, Label> {
    fun isCurrent(): Boolean

    sealed interface Intent {
        data class Load(val append: Boolean = false) : Intent
        data object Retry : Intent
        data object Leave : Intent
        data class Policy(val version: Long, val action: PolicyAction) : Intent
        data class Details(val id: String) : Intent
        data object Dismiss : Intent
        data class SelectMode(val enabled: Boolean) : Intent
        data class Confirm(val prompt: Confirmation) : Intent
        data class Cancel(val prompt: Confirmation) : Intent
        data class Toggle(val id: String) : Intent
        data class Respond(val id: String?, val accept: Boolean) : Intent
        data class Blocked(val accountId: String) : Intent
    }

    data class State(
        val model: Model = Model(),
        val opened: Boolean = false,
        val nextMaxId: String? = null,
        val consumed: Set<String> = emptySet(),
        val uncertain: Confirmation? = null,
        val handled: Set<String> = emptySet(),
        val blocked: Set<String> = emptySet(),
        val suppressed: Set<String> = emptySet(),
    ) {
        val interactive: Boolean get() = !model.loading && !model.reconcile && model.confirmation == null

        fun actionable(id: String): Boolean = interactive && model.items.any { it.id == id }

        fun decision(intent: Intent.Respond): Confirmation? {
            if (!interactive || model.selecting != (intent.id == null)) return null
            val ids = intent.id?.let { listOf(it) } ?: model.selected.toList()
            if (ids.isEmpty() || !model.items.map { it.id }.toSet().containsAll(ids)) return null
            return Confirmation(ids, intent.accept, intent.id == null)
        }
    }

    sealed interface Label {
        data class Error(val cause: Throwable) : Label
        data object RefreshFeed : Label
    }
}

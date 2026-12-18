package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.State

internal interface AlertRequestsStore : Store<Intent, State, Label> {
    fun isCurrent(): Boolean

    sealed interface Intent {
        data class Load(val append: Boolean = false) : Intent
        data object Retry : Intent
        data class Policy(val change: AlertPolicy? = null) : Intent
        data class Details(val id: String) : Intent
        data object Dismiss : Intent
        data class Toggle(val id: String) : Intent
        data class Respond(val id: String?, val accept: Boolean) : Intent
        data class Blocked(val accountId: String) : Intent
    }

    data class State(
        val model: Model = Model(),
        val opened: Boolean = false,
        val nextMaxId: String? = null,
        val consumed: Set<String> = emptySet(),
        val handled: Set<String> = emptySet(),
        val blocked: Set<String> = emptySet(),
        val suppressed: Set<String> = emptySet(),
    ) {
        fun actionable(id: String): Boolean = !model.loading && model.items.any { it.id == id }
    }

    sealed interface Label {
        data class Error(val cause: Throwable) : Label
        data object RefreshFeed : Label
    }
}

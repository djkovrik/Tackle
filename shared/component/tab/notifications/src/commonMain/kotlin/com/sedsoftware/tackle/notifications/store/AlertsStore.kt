package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.notifications.AlertsComponent.ParticipantPage
import com.sedsoftware.tackle.notifications.store.AlertsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertsStore.State

internal interface AlertsStore : Store<Intent, State, Label> {
    sealed interface Intent {
        data class Refresh(val clear: Boolean = false) : Intent
        data object Retry : Intent
        data object LoadMore : Intent
        data class Filter(val type: String?) : Intent
        data class Details(val key: String) : Intent
        data object MoreAccounts : Intent
        data class Dismiss(val key: String) : Intent
        data object Clear : Intent
        data object Restored : Intent
        data class PositionChanged(val key: String) : Intent
        data object MarkRead : Intent
        data class StatusChanged(val id: String, val status: Status?) : Intent
    }

    data class State(
        val items: List<Alert> = emptyList(),
        val type: String? = null,
        val grouped: Boolean = true,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val nextMaxId: String? = null,
        val unread: Int? = null,
        val detailsKey: String? = null,
        val participants: List<Account> = emptyList(),
        val participantPage: ParticipantPage? = null,
        val restoreKey: String? = null,
        val restoreFailed: Boolean = false,
        val failedPosition: String? = null,
    ) {
        val markTarget: String?
            get() = items.firstOrNull()?.notificationId?.takeIf { id ->
                canSave && !failed && unread != 0 && id.isMarkerId()
            }

        val canSave: Boolean
            get() = type == null && restoreKey == null && !restoreFailed && !loading
    }

    data class Label(val exception: Throwable)
}

internal fun String.isMarkerId(): Boolean = any { it in '1'..'9' } && all { it in '0'..'9' }

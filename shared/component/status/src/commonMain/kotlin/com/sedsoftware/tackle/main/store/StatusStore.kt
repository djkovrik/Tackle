package com.sedsoftware.tackle.main.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.StatusComponent.DeleteConfirmation
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.store.StatusStore.Intent
import com.sedsoftware.tackle.main.store.StatusStore.Label
import com.sedsoftware.tackle.main.store.StatusStore.State

internal interface StatusStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data object OnDeleteClicked : Intent
        data class DeleteDecision(val confirmation: DeleteConfirmation, val confirmed: Boolean) : Intent
        data object OnTranslateClicked : Intent
        data object OnShowOriginalClicked : Intent
        data object OnFavouriteClicked : Intent
        data object OnReblogClicked : Intent
        data object OnBookmarkClicked : Intent
        data object OnPinClicked : Intent
        data object OnMuteClicked : Intent
        data object OnShareClicked : Intent
        data class OnMenuVisibilityChanged(val visible: Boolean) : Intent
        data class OnPollOptionSelected(val index: Int, val multiselect: Boolean) : Intent
        data object OnVoteClicked : Intent
        data object OnRefreshPollClicked : Intent
        data class OnUrlClicked(val url: String) : Intent
        data class SetMediaHidden(val hidden: Boolean) : Intent
        data class SetSpoilerExpanded(val expanded: Boolean) : Intent
        data class ToggleFilter(val action: FilterAction) : Intent
    }

    data class State(
        val baseStatus: Status,
        val extendedInfo: Boolean,
        val isOwn: Boolean,
        val menuVisible: Boolean = false,
        val deleteConfirmation: DeleteConfirmation? = null,
        val deleting: Boolean = false,
        val deleteFailed: Boolean = false,
        val menuActions: List<StatusContextAction> = emptyList(),
        val translation: Translation? = null,
        val translationInProgress: Boolean = false,
        val translationDisplayed: Boolean = false,
        val mediaHiddenOverride: Boolean? = null,
        val spoilerExpandedOverride: Boolean? = null,
        val pollInProgress: Boolean = false,
        val pollSubmitting: Boolean = false,
        val pollFailed: Boolean = false,
        val pollRevision: Long = 0,
        val expandedFilters: Set<FilterAction> = emptySet(),
    )

    sealed class Label {
        data class VoteConfirmed(val poll: Poll) : Label()
        data class StatusDeleted(val statusId: String) : Label()
        data class SavedStatusChanged(val status: Status) : Label()
        data class ErrorCaught(val exception: Throwable) : Label()
    }
}

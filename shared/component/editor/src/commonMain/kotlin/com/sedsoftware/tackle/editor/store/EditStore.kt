package com.sedsoftware.tackle.editor.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.domain.EditManager.Draft
import com.sedsoftware.tackle.editor.store.EditStore.Intent
import com.sedsoftware.tackle.editor.store.EditStore.Label
import com.sedsoftware.tackle.editor.store.EditStore.State

internal interface EditStore : Store<Intent, State, Label> {
    sealed interface Intent {
        data class Text(val value: String) : Intent
        data class Spoiler(val value: String) : Intent
        data class Sensitive(val value: Boolean) : Intent
        data class SourceChanged(val status: Status?) : Intent
        data object ConfirmExit : Intent
        data object Stay : Intent
        data object ConsumeSaved : Intent
        data object Save : Intent
        data object Retry : Intent
    }

    data class State(
        val draft: Draft? = null,
        val original: StatusUpdate? = null,
        val loading: Boolean = true,
        val saving: Boolean = false,
        val pendingSaved: Status? = null,
        val failed: Boolean = false,
        val pollLocked: Boolean = false,
        val unavailable: Boolean = false,
        val discardRequest: Any? = null,
    ) {
        val dirty: Boolean get() = draft != null && draft.update != original
        val editable: Boolean get() = !saving && !pollLocked && !unavailable && discardRequest == null
        val canSave: Boolean
            get() = editable && dirty && draft != null && (draft.remaining ?: -1) >= 0 && with(draft.update) {
                text.isNotBlank() || mediaIds.isNotEmpty() || poll != null
            }
    }

    sealed interface Label {
        data class Saved(val status: Status) : Label
        data class ErrorCaught(val error: Throwable) : Label
    }
}

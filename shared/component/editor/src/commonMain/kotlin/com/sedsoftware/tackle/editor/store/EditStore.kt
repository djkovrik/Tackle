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
        data object Save : Intent
        data object Retry : Intent
    }

    data class State(
        val draft: Draft? = null,
        val original: StatusUpdate? = null,
        val loading: Boolean = true,
        val saving: Boolean = false,
        val failed: Boolean = false,
        val pollLocked: Boolean = false,
    ) {
        val canSave: Boolean
            get() = !saving && !pollLocked && draft != null && draft.update != original && with(draft.update) {
                text.isNotBlank() || mediaIds.isNotEmpty() || poll != null
            }
    }

    sealed interface Label {
        data class Saved(val status: Status) : Label
        data class ErrorCaught(val error: Throwable) : Label
    }
}

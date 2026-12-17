package com.sedsoftware.tackle.profile.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.domain.ProfileEditorManager.Change
import com.sedsoftware.tackle.profile.store.ProfileEditorStore.Intent
import com.sedsoftware.tackle.profile.store.ProfileEditorStore.State

internal interface ProfileEditorStore : Store<Intent, State, Throwable> {
    sealed interface Intent {
        data object Open : Intent
        data object Close : Intent
        data object Discard : Intent
        data object KeepEditing : Intent
        data object Save : Intent
        data object Retry : Intent
        data class Edit(val draft: EditableProfile) : Intent
        data class Upload(val change: Change.Upload) : Intent
        data class Delete(val image: ProfileImage) : Intent
    }

    data class State(
        val model: Model = Model(),
        val original: EditableProfile? = null,
        val retry: Change? = null,
    ) {
        val editable: Boolean get() = model.profile != null && !model.busy && !model.confirmDiscard
        val canUpload: Boolean get() = editable && !model.dirty

        fun canDelete(image: ProfileImage): Boolean = canUpload && model.canDelete && when (image) {
            ProfileImage.AVATAR -> !original?.avatar.isNullOrBlank()
            ProfileImage.HEADER -> !original?.header.isNullOrBlank()
        }

        fun edited(draft: EditableProfile): State {
            val baseline = original ?: return this
            if (draft.fields.size > maxOf(model.maxFields, baseline.fields.size)) return this
            val updated = draft.copy(
                avatar = baseline.avatar,
                avatarStatic = baseline.avatarStatic,
                header = baseline.header,
                discoverable = draft.discoverable ?: baseline.discoverable,
            )
            return copy(
                model = model.copy(profile = updated, dirty = updated != baseline, saved = false, failed = false),
                retry = null,
            )
        }

        fun loaded(snapshot: ProfileApi.Snapshot, saved: Boolean): State = State(
            model = Model(
                open = true,
                profile = snapshot.profile,
                canDelete = snapshot.canDelete,
                supportsCollections = snapshot.supportsCollections,
                maxFields = snapshot.maxFields ?: ProfileEditorComponent.DEFAULT_MAX_FIELDS,
                saved = saved,
            ),
            original = snapshot.profile,
        )
    }
}

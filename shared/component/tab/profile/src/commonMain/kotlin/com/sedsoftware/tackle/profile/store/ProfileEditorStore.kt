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
        data object Invalidate : Intent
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
        val editable: Boolean get() = model.profile != null && !model.readOnly && !model.confirmDiscard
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
                discoverable = when {
                    model.supportsDiscovery == true -> draft.discoverable ?: baseline.discoverable
                    draft.discoverable == baseline.discoverable -> baseline.discoverable
                    else -> model.profile?.discoverable
                },
            )
            return if (updated == model.profile) this else copy(
                model = model.copy(
                    profile = updated, dirty = updated != baseline, saved = false, failed = false,
                    reviewCollections = model.reviewCollections && updated.discoverable == true,
                    discoveryRevision = model.discoveryRevision + if (updated.discoverable == model.profile?.discoverable) 0 else 1,
                    fieldRevision = model.fieldRevision + if (updated.fields.size == model.profile?.fields?.size) 0 else 1,
                ),
                retry = null,
            )
        }

        fun reading(checking: Boolean, attempt: Long): State = copy(
            model = model.copy(
                busy = true, saving = true, refreshing = true, failed = false, refreshFailed = false,
                checkingReceipt = checking, dirty = checking && model.dirty, attempt = attempt,
            ),
            retry = null,
        )

        // A lost reply does not prove a write failed. Rebase only the user's edits
        // on a fresh snapshot, without replaying the request.
        fun reconcile(snapshot: ProfileApi.Snapshot): State {
            val before = checkNotNull(original)
            val draft = checkNotNull(model.profile)
            val server = snapshot.profile
            val merged = server.copy(
                displayName = draft.displayName.takeIf { it != before.displayName } ?: server.displayName,
                note = draft.note.takeIf { it != before.note } ?: server.note,
                fields = draft.fields.takeIf { it != before.fields } ?: server.fields,
                discoverable = draft.discoverable.takeIf { it != before.discoverable } ?: server.discoverable,
            )
            val confirmed = loaded(snapshot, saved = merged == server)
            return if (merged == server) confirmed else confirmed.copy(
                model = confirmed.model.copy(profile = merged, dirty = true, failed = true),
            )
        }

        fun loaded(snapshot: ProfileApi.Snapshot, saved: Boolean): State = State(
            model = Model(
                open = true,
                profile = snapshot.profile,
                snapshotId = model.attempt,
                canDelete = snapshot.canDelete,
                supportsCollections = snapshot.supportsCollections,
                supportsDiscovery = snapshot.supportsDiscovery,
                maxFields = snapshot.maxFields ?: ProfileEditorComponent.DEFAULT_MAX_FIELDS,
                saved = saved, attempt = model.attempt,
            ),
            original = snapshot.profile,
        )
    }
}

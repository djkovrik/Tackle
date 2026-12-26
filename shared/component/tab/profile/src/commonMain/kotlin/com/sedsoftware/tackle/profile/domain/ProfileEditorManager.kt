package com.sedsoftware.tackle.profile.domain

import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.utils.extension.isImage
import kotlinx.coroutines.CancellationException

internal class ProfileEditorManager(private val api: ProfileApi) {
    suspend fun load(): Result<ProfileApi.Snapshot> = request { api.loadEditor() }

    suspend fun apply(change: Change): Result<Unit> = request {
        when (change) {
            is Change.Save -> api.update(change.update, change.collectionsShown)
            is Change.Delete -> api.delete(change.image)
            is Change.Upload -> {
                val file = change.file()
                require(file.isImage)
                api.upload(change.image, file)
            }
        }
    }

    fun changes(original: EditableProfile, draft: EditableProfile): ProfileUpdate =
        ProfileUpdate(
            displayName = draft.displayName.takeIf { it != original.displayName },
            note = draft.note.takeIf { it != original.note },
            fields = draft.fields.takeIf { it != original.fields },
            discoverable = draft.discoverable?.takeIf { it != original.discoverable },
        )

    private inline fun <T> request(block: () -> T): Result<T> =
        runCatching(block).onFailure { if (it is CancellationException) throw it }

    sealed interface Change {
        data class Save(val update: ProfileUpdate, val collectionsShown: Boolean) : Change
        data class Delete(val image: ProfileImage) : Change
        data class Upload(val image: ProfileImage, val file: () -> PlatformFileWrapper) : Change
    }
}

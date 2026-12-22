package com.sedsoftware.tackle.profile

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import io.github.vinceglb.filekit.PlatformFile

interface ProfileEditorComponent {
    val model: Value<Model>

    fun onOpen()
    fun onClose()
    fun onDiscard()
    fun onKeepEditing()
    fun onChange(profile: EditableProfile)
    fun onSave()
    fun onRetry()
    fun onUpload(image: ProfileImage, file: PlatformFile)
    fun onUploadWrapped(image: ProfileImage, file: PlatformFileWrapper)
    fun onDelete(image: ProfileImage)

    data class Model(
        val open: Boolean = false,
        val profile: EditableProfile? = null,
        val busy: Boolean = false,
        val failed: Boolean = false,
        val canDelete: Boolean = false,
        val supportsCollections: Boolean = false,
        val dirty: Boolean = false,
        val saved: Boolean = false,
        val refreshFailed: Boolean = false,
        val confirmDiscard: Boolean = false,
        val maxFields: Int = DEFAULT_MAX_FIELDS,
        // Includes the authoritative refresh following a write, unlike an initial read.
        val saving: Boolean = false,
    )

    companion object {
        const val DEFAULT_MAX_FIELDS = 4
    }
}

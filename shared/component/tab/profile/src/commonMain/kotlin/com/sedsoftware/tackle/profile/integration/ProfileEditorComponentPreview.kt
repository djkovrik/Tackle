package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import io.github.vinceglb.filekit.PlatformFile

class ProfileEditorComponentPreview(state: Model = Model()) : ProfileEditorComponent {
    override val model = MutableValue(state)
    override fun onOpen() = Unit
    override fun onClose() = Unit
    override fun onDiscard() = Unit
    override fun onKeepEditing() = Unit
    override fun onChange(profile: EditableProfile) = Unit
    override fun onSave() = Unit
    override fun onRetry() = Unit
    override fun onUpload(image: ProfileImage, file: PlatformFile) = Unit
    override fun onUploadWrapped(image: ProfileImage, file: PlatformFileWrapper) = Unit
    override fun onDelete(image: ProfileImage) = Unit
}

package com.sedsoftware.tackle.main.viewmedia.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent.Model
import io.github.vinceglb.filekit.PlatformFile

class ViewMediaComponentPreview(
    attachment: MediaAttachment,
    progress: Float,
    downloading: Boolean = progress > 0f && progress < 1f,
    gallery: List<MediaAttachment> = listOf(attachment),
    index: Int = 0,
) : ViewMediaComponent {
    override val model: Value<Model> = MutableValue(
        Model(
            attachments = gallery,
            selectedIndex = index,
            downloadInProgress = List(gallery.size) { it == index && downloading },
            downloadProgress = List(gallery.size) { if (it == index) progress else 0f },
            downloadCompleted = List(gallery.size) { it == index && progress == 1f },
        )
    )

    override fun onPickerFailure(error: Exception) = Unit

    override fun beginPhotoSave(id: String): ((PlatformFile?) -> Unit)? = null
    override fun beginVideoSave(video: MediaAttachment): ((PlatformFile?) -> Unit)? = null
    override fun onVideoDescription(video: MediaAttachment) = Unit
    override fun onPhotoDescription(id: String) = Unit
    override fun onBack() = Unit
    override fun onDownload(destination: PlatformFile) = Unit
    override fun onSelectNewItem(index: Int) = Unit
}

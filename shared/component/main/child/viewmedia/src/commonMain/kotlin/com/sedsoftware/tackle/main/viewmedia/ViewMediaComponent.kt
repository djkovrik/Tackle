package com.sedsoftware.tackle.main.viewmedia

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.MediaAttachment
import io.github.vinceglb.filekit.PlatformFile

interface ViewMediaComponent {
    val model: Value<Model>

    fun onBack()
    fun onDownload(destination: PlatformFile)
    fun onPickerFailure(error: Exception)

    /** A one-shot result handler bound to the photo that opened the file picker. */
    fun beginPhotoSave(id: String): ((PlatformFile?) -> Unit)?
    fun beginVideoSave(video: MediaAttachment): ((PlatformFile?) -> Unit)?
    fun onVideoDescription(video: MediaAttachment)
    fun onPhotoDescription(id: String)
    fun onSelectNewItem(index: Int)

    data class Model(
        val attachments: List<MediaAttachment>,
        val downloadInProgress: List<Boolean>,
        val downloadProgress: List<Float>,
        val downloadCompleted: List<Boolean>,
        val selectedIndex: Int,
    )
}

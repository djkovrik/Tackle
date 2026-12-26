package com.sedsoftware.tackle.main.viewmedia.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent.Model
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import com.sedsoftware.tackle.main.viewmedia.domain.FileDownloadManager
import com.sedsoftware.tackle.main.viewmedia.store.ViewMediaStore
import com.sedsoftware.tackle.main.viewmedia.store.ViewMediaStore.Label
import com.sedsoftware.tackle.main.viewmedia.store.ViewMediaStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class ViewMediaComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: ViewMediaComponentGateways.Api,
    private val attachments: List<MediaAttachment>,
    private val selectedIndex: Int,
    private val onBackClicked: () -> Unit,
    private val dispatchers: TackleDispatchers,
    private val viewMediaOutput: (ComponentOutput) -> Unit,
) : ViewMediaComponent, ComponentContext by componentContext {

    private val store: ViewMediaStore =
        instanceKeeper.getStore {
            ViewMediaStoreProvider(
                storeFactory = storeFactory,
                manager = FileDownloadManager(api),
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
            ).create(attachments = attachments, selectedIndex = selectedIndex)
        }

    private var closed = false
    private var picker: Any? = null
    private var descriptionActive: MutableStateFlow<Boolean>? = null

    init {
        val scope = CoroutineScope(dispatchers.main)

        scope.launch {
            store.labels.collect { label ->
                when (label) {
                    is Label.ErrorCaught -> if (!closed) viewMediaOutput(ComponentOutput.Common.ErrorCaught(label.exception))
                }
            }
        }

        lifecycle.doOnDestroy {
            closeViewer()
            scope.cancel()
        }
    }

    override val model: Value<Model> = store.asValue().map(stateToModel)

    override fun onBack() {
        if (closed) return
        closeViewer()
        onBackClicked()
    }

    private fun closeViewer() {
        closed = true
        picker = null
        descriptionActive?.value = false
    }

    private fun currentPhoto(id: String): MediaAttachment? =
        if (closed) null else attachments.getOrNull(store.state.selectedIndex)?.takeIf {
            it.id == id && (it.type == MediaAttachmentType.IMAGE || it.type == MediaAttachmentType.GIF)
        }

    private fun currentVideo(video: MediaAttachment): MediaAttachment? =
        if (closed) null else store.state.attachments.getOrNull(store.state.selectedIndex)?.takeIf {
            it == video && (it.type == MediaAttachmentType.VIDEO || it.type == MediaAttachmentType.GIFV)
        }

    override fun onVideoDescription(video: MediaAttachment) = describe(currentVideo(video))
    override fun onPhotoDescription(id: String) = describe(currentPhoto(id))

    private fun describe(item: MediaAttachment?) {
        val text = item?.description?.takeIf { it.isNotBlank() } ?: return
        descriptionActive?.value = false
        val active = MutableStateFlow(true)
        descriptionActive = active
        viewMediaOutput(ComponentOutput.SingleStatus.AlternateTextClicked(AlternateText(text), active = active, mediaType = item.type))
    }

    override fun onPickerFailure(error: Exception) {
        if (!closed) viewMediaOutput(ComponentOutput.Common.ErrorCaught(error))
    }

    override fun beginVideoSave(video: MediaAttachment) = beginSave(currentVideo(video))
    override fun beginPhotoSave(id: String) = beginSave(currentPhoto(id))

    private fun beginSave(item: MediaAttachment?): ((PlatformFile?) -> Unit)? {
        if (picker != null || item?.url.isNullOrBlank()) return null
        // The store owns an immutable gallery. Capture its slot before the picker suspends.
        val index = store.state.selectedIndex
        if (store.state.downloadInProgress[index] || store.state.downloadCompleted[index]) return null
        val operation = Any()
        picker = operation
        return { file ->
            if (picker === operation) {
                picker = null
                if (file != null) store.accept(ViewMediaStore.Intent.OnDownloadClicked(file, index))
            }
        }
    }

    override fun onDownload(destination: PlatformFile) {
        if (!closed) store.accept(ViewMediaStore.Intent.OnDownloadClicked(destination))
    }

    override fun onSelectNewItem(index: Int) {
        if (closed || index !in attachments.indices || index == store.state.selectedIndex) return
        descriptionActive?.value = false
        store.accept(ViewMediaStore.Intent.OnSelectionChanged(index))
    }
}

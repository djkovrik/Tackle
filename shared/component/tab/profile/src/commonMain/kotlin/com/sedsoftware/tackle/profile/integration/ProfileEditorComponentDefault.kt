package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.domain.ProfileEditorManager
import com.sedsoftware.tackle.profile.domain.ProfileEditorManager.Change
import com.sedsoftware.tackle.profile.store.ProfileEditorStore
import com.sedsoftware.tackle.profile.store.ProfileEditorStore.Intent
import com.sedsoftware.tackle.profile.store.ProfileEditorStoreProvider
import com.sedsoftware.tackle.utils.FileUtils
import com.sedsoftware.tackle.utils.extension.asValue
import com.sedsoftware.tackle.utils.extension.orZero
import com.sedsoftware.tackle.utils.extension.toHumanReadableSize
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal class ProfileEditorComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: ProfileApi,
    dispatchers: TackleDispatchers,
    output: (ComponentOutput) -> Unit,
) : ProfileEditorComponent, ComponentContext by componentContext {
    private val store: ProfileEditorStore = instanceKeeper.getStore {
        ProfileEditorStoreProvider(storeFactory, ProfileEditorManager(api), dispatchers).create()
    }

    override val model: Value<Model> = store.asValue().map { it.model }

    init {
        val back = BackCallback { onClose() }
        val subscription = model.subscribe { back.isEnabled = it.open }
        backHandler.register(back)
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) output(ComponentOutput.Common.ErrorCaught(error))
        }
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
        }
    }

    override fun onOpen() = store.accept(Intent.Open)
    override fun onClose() = store.accept(Intent.Close)
    override fun onDiscard() = store.accept(Intent.Discard)
    override fun onKeepEditing() = store.accept(Intent.KeepEditing)
    override fun onChange(profile: EditableProfile) = store.accept(Intent.Edit(profile))
    override fun onSave() = store.accept(Intent.Save)
    override fun onRetry() = store.accept(Intent.Retry)
    override fun onDelete(image: ProfileImage) = store.accept(Intent.Delete(image))

    override fun onUploadWrapped(image: ProfileImage, file: PlatformFileWrapper) =
        store.accept(Intent.Upload(Change.Upload(image) { file }))

    override fun onUpload(image: ProfileImage, file: PlatformFile) =
        store.accept(Intent.Upload(Change.Upload(image) { file.wrapProfileImage() }))
}

internal fun PlatformFile.wrapProfileImage(): PlatformFileWrapper {
    val bytes = size()
    return PlatformFileWrapper(
        name = name,
        extension = extension,
        path = path.orEmpty(),
        mimeType = FileUtils.getMimeTypeByExtension(extension.lowercase()),
        size = bytes.orZero(),
        sizeLabel = bytes.toHumanReadableSize(),
        readBytes = this::readBytes,
    )
}

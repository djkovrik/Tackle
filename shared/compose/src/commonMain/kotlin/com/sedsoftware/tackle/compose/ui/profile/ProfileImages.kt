package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.platform.profilePreview
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.integration.PROFILE_IMAGE_BYTES
import com.sedsoftware.tackle.profile.integration.wrapProfileImage
import com.sedsoftware.tackle.utils.extension.isImage
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.profile_avatar
import tackle.shared.compose.generated.resources.profile_change
import tackle.shared.compose.generated.resources.profile_cover
import tackle.shared.compose.generated.resources.profile_first
import tackle.shared.compose.generated.resources.profile_immediate
import tackle.shared.compose.generated.resources.profile_photo_choose
import tackle.shared.compose.generated.resources.profile_unsupported

@Suppress("CompositionLocalAllowlist") // Replace the native file dialog in isolated editor tests.
internal val LocalProfileImagePicker = staticCompositionLocalOf<(suspend () -> PlatformFileWrapper?)?> { null }

internal enum class PhotoStage { Menu, Picking, Preview, Delete, Error, Closed, Confirm }

private class Selection(val file: PlatformFileWrapper, val bitmap: ImageBitmap)

// A fresh visit even for the same camera. Never retain bytes in a captured button callback.
private class PhotoFlow(private val editor: ProfileEditorComponent, private val model: Model) {
    class Visit(val image: ProfileImage, val stage: PhotoStage)

    var visit by mutableStateOf<Visit?>(null)
        private set
    var selection: Selection? = null
        private set
    private var active = true

    fun dispose() {
        active = false
        selection = null
    }

    val editable = !model.readOnly && !model.dirty && !model.confirmDiscard
    private fun current(source: Visit?) = active && visit === source && editor.model.value == model && editable

    fun open(source: Visit?, image: ProfileImage) {
        if (current(source) && (source == null || source.stage == PhotoStage.Closed)) {
            visit = Visit(image, PhotoStage.Menu)
        }
    }

    fun move(source: Visit, next: PhotoStage) {
        if (!current(source)) return
        val file = selection?.file
        selection = null
        visit = Visit(source.image, if (next == PhotoStage.Confirm) PhotoStage.Closed else next)
        if (next == PhotoStage.Confirm) {
            when (source.stage) {
                PhotoStage.Preview -> if (file != null) editor.onUploadWrapped(source.image, file)
                PhotoStage.Delete -> editor.onDelete(source.image)
                else -> Unit
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Native file access and bitmap decoders throw platform-specific exceptions.
    suspend fun pick(source: Visit, picker: suspend () -> PlatformFileWrapper?) {
        if (!current(source)) return
        val result = try {
            val file = picker()
            currentCoroutineContext().ensureActive()
            if (!current(source)) return
            file?.let { prepare(it) }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } catch (_: Exception) {
            move(source, PhotoStage.Error)
            return
        }
        if (current(source)) {
            selection = result
            visit = Visit(source.image, if (result == null) PhotoStage.Closed else PhotoStage.Preview)
        }
    }

    private suspend fun prepare(file: PlatformFileWrapper): Selection = withContext(Dispatchers.Default) {
        require(file.isImage && file.size <= PROFILE_IMAGE_BYTES)
        val bytes = file.readBytes().also { require(it.size <= PROFILE_IMAGE_BYTES) }.copyOf()
        require(bytes.isNotEmpty())
        val bitmap = bytes.profilePreview()
        // An external file may change or disappear before confirmation or a write retry.
        Selection(file.copy(readBytes = { bytes.copyOf() }), bitmap)
    }
}

@Composable
internal fun ProfileImages(editor: ProfileEditorComponent, model: Model, profile: EditableProfile) {
    val flow = remember(editor, model) { PhotoFlow(editor, model) }
    DisposableEffect(flow) { onDispose { flow.dispose() } }
    val source = flow.visit
    val enabled = flow.editable && (source == null || source.stage == PhotoStage.Closed)
    Column {
        Box(Modifier.fillMaxWidth().height(154.dp)) {
            ProfilePicture(ProfileImage.HEADER, profile.header, flow, enabled, model.canDelete)
            ProfilePicture(ProfileImage.AVATAR, profile.avatar, flow, enabled, model.canDelete)
        }
        val hint = when {
            model.dirty -> Res.string.profile_first
            !model.canDelete -> Res.string.profile_unsupported
            else -> Res.string.profile_immediate
        }
        Text(
            stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = 6.dp),
        )
    }
    if (source?.stage == PhotoStage.Picking) {
        val picker = LocalProfileImagePicker.current
        val settings = LocalFileKitDialogSettings.current
        LaunchedEffect(source) {
            flow.pick(source, picker ?: {
                val file = FileKit.openFilePicker(type = FileKitType.Image, dialogSettings = checkNotNull(settings))
                withContext(Dispatchers.Default) { file?.wrapProfileImage() }
            })
        }
    }
}

@Composable
private fun ProfilePicture(image: ProfileImage, url: String, flow: PhotoFlow, enabled: Boolean, canDelete: Boolean) {
    val avatar = image == ProfileImage.AVATAR
    val title = stringResource(if (avatar) Res.string.profile_avatar else Res.string.profile_cover)
    val change = stringResource(Res.string.profile_change)
    val source = flow.visit
    val camera = remember { FocusRequester() }
    Box(Modifier.fillMaxSize(), contentAlignment = if (avatar) Alignment.BottomStart else Alignment.TopStart) {
        val photo = if (avatar) {
            Modifier.padding(start = 16.dp).size(80.dp)
                .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape).clip(CircleShape)
        } else Modifier.fillMaxWidth().height(110.dp)
        Box(photo.background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (url.isNotBlank()) {
                TackleImage(
                    imageUrl = url, imageParams = null, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                )
            }
            Box(Modifier.align(if (avatar) Alignment.Center else Alignment.TopEnd)) {
                IconButton(
                    enabled = enabled, modifier = Modifier.focusRequester(camera).testTag("editor.$image")
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), CircleShape),
                    onClick = { if (enabled) flow.open(source, image) },
                ) { Icon(Icons.Outlined.PhotoCamera, "$title, $change") }
                if (source?.image == image) PhotoActions(flow, source, camera, title, canDelete, url.isNotBlank())
            }
        }
    }
}

@Composable
private fun PhotoActions(
    flow: PhotoFlow,
    source: PhotoFlow.Visit,
    camera: FocusRequester,
    title: String,
    canDelete: Boolean,
    replacing: Boolean,
) {
    when (source.stage) {
        PhotoStage.Menu -> PhotoMenu(title, canDelete && replacing) { flow.move(source, it) }
        PhotoStage.Closed -> LaunchedEffect(source) { camera.requestFocus() }
        PhotoStage.Picking, PhotoStage.Confirm -> Unit
        else -> PhotoWindow(source.image, source.stage, canDelete, replacing, flow.selection?.bitmap) { flow.move(source, it) }
    }
}

@Composable
private fun PhotoMenu(title: String, canDelete: Boolean, action: (PhotoStage) -> Unit) {
    val choose = MenuCommand(stringResource(Res.string.profile_photo_choose), AtlasIcon.EDITOR_FILE_IMAGE) { action(PhotoStage.Picking) }
    val remove = MenuCommand(stringResource(Res.string.common_delete), AtlasIcon.EDITOR_DELETE, destructive = true) {
        action(PhotoStage.Delete)
    }
    val cancel = MenuCommand(stringResource(Res.string.common_cancel), AtlasIcon.ATTACHMENT_CANCEL) { action(PhotoStage.Closed) }
    val groups = listOfNotNull(listOf(choose), listOf(remove).takeIf { canDelete }, listOf(cancel))
    MenuPopup(title, groups, LocalPostMenuPresentation.current, cancel.onClick, { it.onClick() })
}

package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.ProfileImage
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.profile_avatar
import tackle.shared.compose.generated.resources.profile_avatar_add
import tackle.shared.compose.generated.resources.profile_avatar_delete
import tackle.shared.compose.generated.resources.profile_avatar_replace
import tackle.shared.compose.generated.resources.profile_cover
import tackle.shared.compose.generated.resources.profile_cover_add
import tackle.shared.compose.generated.resources.profile_cover_delete
import tackle.shared.compose.generated.resources.profile_cover_replace
import tackle.shared.compose.generated.resources.profile_photo_add
import tackle.shared.compose.generated.resources.profile_photo_choose
import tackle.shared.compose.generated.resources.profile_photo_invalid
import tackle.shared.compose.generated.resources.profile_photo_removal
import tackle.shared.compose.generated.resources.profile_photo_replace
import tackle.shared.compose.generated.resources.profile_photo_upload

@Composable
internal fun PhotoWindow(
    image: ProfileImage,
    stage: PhotoStage,
    canDelete: Boolean,
    replacing: Boolean,
    bitmap: ImageBitmap?,
    action: (PhotoStage) -> Unit,
) {
    val dismiss = { action(PhotoStage.Closed) }
    if (stage != PhotoStage.Delete && LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = TackleShapes.sheet,
            dragHandle = { MenuHandle() },
        ) {
            PhotoPanel(image, stage, canDelete, replacing, bitmap, action)
        }
    } else {
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.widthIn(max = 440.dp).padding(16.dp), shape = MaterialTheme.shapes.extraLarge) {
                PhotoPanel(image, stage, canDelete, replacing, bitmap, action)
            }
        }
    }
}

@Composable
internal fun PhotoPanel(
    image: ProfileImage,
    stage: PhotoStage,
    canDelete: Boolean,
    replacing: Boolean,
    bitmap: ImageBitmap? = null,
    action: (PhotoStage) -> Unit = {},
) {
    val cancel = remember { FocusRequester() }
    val avatar = image == ProfileImage.AVATAR
    val deleting = stage == PhotoStage.Delete
    val error = stage == PhotoStage.Error
    val title = stringResource(when {
        error -> if (avatar) Res.string.profile_avatar else Res.string.profile_cover
        deleting -> if (avatar) Res.string.profile_avatar_delete else Res.string.profile_cover_delete
        replacing -> if (avatar) Res.string.profile_avatar_replace else Res.string.profile_cover_replace
        else -> if (avatar) Res.string.profile_avatar_add else Res.string.profile_cover_add
    })
    Column(
        Modifier.fillMaxWidth().semantics { paneTitle = title }.onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) {
                action(PhotoStage.Closed)
                true
            } else false
        }.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
        if (bitmap != null) {
            val shape = if (avatar) Modifier.size(112.dp).clip(TackleShapes.avatar)
            else Modifier.fillMaxWidth().aspectRatio(HEADER_RATIO).clip(TackleShapes.media)
            Image(bitmap, title, shape.testTag("editor.photo.preview"), contentScale = ContentScale.Crop)
        }
        if (error) {
            Text(
                stringResource(Res.string.profile_photo_invalid), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("editor.photo.error"),
            )
            MulberryButton(
                stringResource(Res.string.profile_photo_choose), { action(PhotoStage.Picking) },
                Modifier.fillMaxWidth().testTag("editor.photo.choose"),
            )
        } else {
            val label = when {
                deleting -> Res.string.common_delete
                replacing -> Res.string.profile_photo_replace
                else -> Res.string.profile_photo_add
            }
            Text(stringResource(if (deleting) Res.string.profile_photo_removal else Res.string.profile_photo_upload))
            MulberryButton(
                stringResource(label), { action(PhotoStage.Confirm) }, Modifier.fillMaxWidth().testTag("editor.photo.confirm"),
                priority = if (deleting) ButtonPriority.DestructiveText else ButtonPriority.Primary,
                enabled = if (deleting) canDelete && replacing else bitmap != null,
            )
        }
        MulberryButton(
            stringResource(Res.string.common_cancel), { action(PhotoStage.Closed) },
            Modifier.fillMaxWidth().focusRequester(cancel).testTag("editor.photo.cancel"),
            priority = ButtonPriority.Text,
        )
        if (!LocalInspectionMode.current || LocalProfileImagePicker.current != null) {
            LaunchedEffect(stage) { cancel.requestFocus() }
        }
    }
}

private const val HEADER_RATIO = 3f

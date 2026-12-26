package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryColorScheme
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryTypography
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalVideoBack
import com.sedsoftware.tackle.compose.ui.status.content.media.mediaTransition
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.photo_close
import tackle.shared.compose.generated.resources.photo_downloading
import tackle.shared.compose.generated.resources.preview_sample
import tackle.shared.compose.generated.resources.status_content_description_download
import tackle.shared.compose.generated.resources.status_content_downloaded
import tackle.shared.compose.generated.resources.status_image_gif
import tackle.shared.compose.generated.resources.status_video_alt

// Inject just the rendering surface for post-to-viewer tests. The real host owns the session.
@Suppress("CompositionLocalAllowlist")
internal val LocalVideoSurface = staticCompositionLocalOf<(@Composable (VideoPlayback) -> Unit)?> { null }

@Composable
internal fun VideoViewerContent(
    component: ViewMediaComponent,
    modifier: Modifier = Modifier,
    descriptionOpen: Boolean = false,
    chooseFile: (suspend (String, String) -> PlatformFile?)? = null,
    preview: VideoState = VideoState(ready = true, playing = true, hasAudio = true, positionMs = 12_000, durationMs = 42_000),
) = key(component) {
    val model by component.model.subscribeAsState()
    val item = model.attachments.getOrNull(model.selectedIndex)
    if (item != null) {
        val scope = rememberCoroutineScope()
        var picking by remember { mutableStateOf(false) }
        val picker = chooseFile ?: platformPicker()
        val save: (() -> Unit)? = if (picker == null || picking || descriptionOpen) null else {
            {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    picking = true
                    try {
                        component.saveVideo(item, picker)
                    } finally {
                        picking = false
                    }
                }
                Unit
            }
        }
        key(item.id, item.url, item.type) {
            val binding = remember { VideoBinding() }
            CompositionLocalProvider(
                LocalVideoBinding provides binding,
                LocalVideoBack provides component::onBack,
                LocalContentColor provides mulberryColorScheme(false).background,
            ) {
                MaterialTheme(colorScheme = mulberryColorScheme(true), typography = mulberryTypography(), shapes = TackleShapes.material) {
                    VideoViewer(component, model, descriptionOpen, picking, save, preview, modifier)
                }
            }
        }
    }
}

@Composable
private fun VideoViewer(
    component: ViewMediaComponent,
    model: ViewMediaComponent.Model,
    descriptionOpen: Boolean,
    picking: Boolean,
    save: (() -> Unit)?,
    preview: VideoState,
    modifier: Modifier = Modifier,
) {
    val video = model.attachments[model.selectedIndex]
    val surface = LocalVideoSurface.current
    val inspection = LocalInspectionMode.current && surface == null
    val session = LocalVideoBinding.current?.session
    val visible by remember(session, inspection, preview) {
        derivedStateOf { if (inspection) preview.visible else session?.state?.visible != false }
    }
    val focus = remember { FocusRequester() }
    val alt = remember { FocusRequester() }
    var restoring by remember { mutableStateOf(false) }
    var actionFocused by remember { mutableStateOf(false) }
    val busy = descriptionOpen || picking || actionFocused
    SideEffect { session?.viewerBusy = busy }
    LaunchedEffect(descriptionOpen) {
        if (descriptionOpen) {
            restoring = true
        } else if (!inspection) {
            withFrameNanos { }
            if (restoring && video.description.isNotBlank() && visible) alt.requestFocus() else focus.requestFocus()
            restoring = false
        }
    }
    BoxWithConstraints(
        modifier.fillMaxSize().background(viewerCanvas).safeDrawingPadding()
            .viewerKeys(session, component, descriptionOpen)
            .focusRequester(focus).focusProperties { canFocus = true }.focusable(),
    ) {
        // Swing paints above Compose. In short windows move ALT up to keep the seek bar clear of Play.
        val compact = maxHeight < 320.dp
        val actions = Modifier.onFocusChanged { actionFocused = it.hasFocus }.focusGroup()
        val description: @Composable () -> Unit = {
            if (video.description.isNotBlank()) {
                ViewerAlt(stringResource(Res.string.status_video_alt), alt, !descriptionOpen) {
                    session?.interact()
                    component.onVideoDescription(video)
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
            if (visible) {
                VideoHeader(component, model, save?.let { action ->
                    { session?.interact(); action() }
                }, actions) { if (compact) description() }
            }
            val frame = Modifier.weight(1f).fillMaxWidth().mediaTransition(video.id)
            when {
                surface != null -> MobileVideo(video, frame, surface)
                inspection && preview.failed -> Box(frame, contentAlignment = Alignment.Center) { VideoFailure {} }
                inspection -> PreviewFrame(video, preview, frame)
                else -> AttachmentPlayer(video, frame)
            }
            if (visible && !compact && video.description.isNotBlank()) {
                Box(actions) { description() }
            }
        }
    }
}

private fun Modifier.viewerKeys(
    session: VideoPlayback?,
    component: ViewMediaComponent,
    descriptionOpen: Boolean,
): Modifier = onKeyEvent {
    if (descriptionOpen) return@onKeyEvent false
    if (it.key == Key.Escape) {
        if (it.type == KeyEventType.KeyUp) component.onBack()
        return@onKeyEvent true
    }
    if (it.type != KeyEventType.KeyDown || session == null) return@onKeyEvent false
    when (it.key) {
        Key.DirectionLeft -> session.skip(false)
        Key.DirectionRight -> session.skip(true)
        Key.Tab -> {
            session.interact()
            return@onKeyEvent false
        }
        Key.Spacebar -> session.togglePlay()
        Key.Enter, Key.NumPadEnter -> session.toggleControls()
        else -> return@onKeyEvent false
    }
    true
}

@Composable
private fun VideoHeader(
    component: ViewMediaComponent,
    model: ViewMediaComponent.Model,
    save: (() -> Unit)?,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit,
) {
    val index = model.selectedIndex
    val video = model.attachments[index]
    val busy = model.downloadInProgress[index]
    val done = model.downloadCompleted[index]
    val saved = stringResource(Res.string.status_content_downloaded)
    Box(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        ViewerButton(
            AtlasIcon.ATTACHMENT_CANCEL, stringResource(Res.string.photo_close),
            Modifier.align(Alignment.CenterStart), click = component::onBack,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (video.type == MediaAttachmentType.GIFV) {
                Text(
                    stringResource(Res.string.status_image_gif),
                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer, TackleShapes.control).padding(8.dp, 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            extra()
        }
        ViewerButton(
            icon = if (done) AtlasIcon.ATTACHMENT_DONE else AtlasIcon.ATTACHMENT_DOWNLOAD_ALT,
            label = when {
                done -> saved
                busy -> stringResource(Res.string.photo_downloading)
                else -> stringResource(Res.string.status_content_description_download)
            },
            modifier = Modifier.align(Alignment.CenterEnd),
            enabled = save != null && !busy && !done && video.url.isNotBlank(),
            dim = busy,
            click = { save?.invoke() },
        )
    }
    if (busy || done) MediaDownloadProgress(model.downloadProgress[index], done, saved)
}

@Composable
private fun PreviewFrame(video: MediaAttachment, state: VideoState, modifier: Modifier = Modifier) {
    Box(modifier) {
        Image(painterResource(Res.drawable.preview_sample), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        VideoControls(remember { VideoPlayback(video) }, state, videoLabels())
    }
}

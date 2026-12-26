package com.sedsoftware.tackle.compose.ui.editor.child.details

import com.github.panpf.sketch.request.ImageResult
import com.github.panpf.sketch.rememberAsyncImagePainter
import com.github.panpf.sketch.PainterState
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.editor.child.details.content.AttachedImageFocusSelector
import com.sedsoftware.tackle.compose.ui.editor.child.details.content.AttachmentFrame
import com.sedsoftware.tackle.compose.ui.editor.child.details.content.frameRatio
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent.Model
import org.jetbrains.compose.resources.stringResource
import com.sedsoftware.tackle.compose.widget.MediaPlaceholder
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.details_alt
import tackle.shared.compose.generated.resources.details_audio_hint
import tackle.shared.compose.generated.resources.details_describe
import tackle.shared.compose.generated.resources.details_focus
import tackle.shared.compose.generated.resources.details_focus_hint
import tackle.shared.compose.generated.resources.details_loading
import tackle.shared.compose.generated.resources.details_photo_hint
import tackle.shared.compose.generated.resources.details_reset
import tackle.shared.compose.generated.resources.details_save_error
import tackle.shared.compose.generated.resources.details_title
import tackle.shared.compose.generated.resources.details_video_hint
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.editor_attachment_load_failed
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun EditorAttachmentDetailsContent(
    component: EditorAttachmentDetailsComponent,
    modifier: Modifier = Modifier,
    initialFocusMode: Boolean = false,
    previewImage: @Composable (() -> Unit)? = null,
) = MulberryTheme {
    key(component) {
        val source by component.model.subscribeAsState()
        val simulated = previewImage != null || LocalInspectionMode.current
        // Keep a single decoded painter while switching between description and focus.
        val painter = if (source.hasFrame && !simulated) key(source.url) {
            rememberAsyncImagePainter(uri = source.url, contentScale = ContentScale.Fit)
        } else null
        val ratio = painter?.takeIf { it.state.painterState is PainterState.Success }
            ?.intrinsicSize?.takeIf { it.isSpecified }?.let { it.width / it.height }
            ?.takeIf { it.isFinite() && it > 0f }
        val model = if (ratio != null) source.copy(params = source.params.copy(ratio = ratio)) else source
        val available = simulated || ratio != null
        val broken = painter?.state?.result is ImageResult.Error
        val frame: @Composable (() -> Unit)? = if (painter != null) {
            {
                Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                if (painter.state.painterState is PainterState.Loading) {
                    MediaPlaceholder(source.params.blurhash, Modifier.fillMaxSize(), shimmer = true)
                }
            }
        } else previewImage
        val title = stringResource(Res.string.details_title)
        var focusing by remember { mutableStateOf(initialFocusMode && model.hasFrame) }
        var returnToInput by remember { mutableStateOf(false) }
        val back = {
            if (!model.saving) {
                if (focusing) {
                    focusing = false
                    returnToInput = true
                } else {
                    component.onBackButtonClick()
                }
            }
        }
        BackHandler(component.backHandler, isEnabled = focusing, onBack = back)
        Surface(
            modifier.fillMaxSize().semantics { paneTitle = title }.onPreviewKeyEvent {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                    back()
                    true
                } else false
            },
        ) {
            Column(Modifier.systemBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                DetailsHeader(model, title, back, component::onUpdateButtonClick)
                HorizontalDivider()
                when {
                    model.loadFailed -> MulberryFailure(
                        title, stringResource(Res.string.editor_attachment_load_failed),
                        MessageAction(stringResource(Res.string.common_retry), component::onRetryClick),
                        StatePlacement.Screen,
                    )
                    model.loading && !model.saving -> MulberryLoading(
                        stringResource(Res.string.details_loading), StatePlacement.Embedded,
                    )
                    focusing && available -> FocusEditor(model, component::onAttachmentFocusInput, back, frame)
                    else -> DescriptionEditor(
                        if (broken) model.copy(url = "") else model, component::onAttachmentDescriptionInput,
                        onFocus = if (available) ({ focusing = true }) else null,
                        returnToInput = returnToInput,
                        previewImage = frame,
                    )
                }
            }
        }
    }
}

private val Model.hasFrame: Boolean
    get() = url.isNotBlank() && (type == MediaAttachmentType.IMAGE || type == MediaAttachmentType.VIDEO)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsHeader(model: Model, title: String, back: () -> Unit, save: () -> Unit) {
    val backLabel = stringResource(Res.string.status_content_description_back)
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!model.saving) initialFocus.requestFocus() }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.tackleActionSize()) {
            IconButton(
                onClick = back,
                enabled = !model.saving,
                modifier = Modifier.focusRequester(initialFocus).tackleActionSize()
                    .testTag("details:back").semantics { contentDescription = backLabel },
            ) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
            Text(title, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        MulberryButton(
            text = stringResource(Res.string.edit_save),
            onClick = save,
            size = ButtonSize.Compact,
            enabled = model.dataChanged && !model.loading && !model.saving,
            loading = model.saving,
            modifier = Modifier.testTag("details:save"),
        )
    }
}

@Composable
private fun DescriptionEditor(
    model: Model,
    onInput: (String) -> Unit,
    onFocus: (() -> Unit)?,
    returnToInput: Boolean,
    previewImage: @Composable (() -> Unit)?,
) {
    val requester = remember { FocusRequester() }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val label = stringResource(Res.string.details_alt)
    val scroll = rememberScrollState()
    LaunchedEffect(model.saveFailed) { if (model.saveFailed) scroll.scrollTo(0) }
    Column(
        modifier = Modifier.widthIn(max = 640.dp).verticalScroll(scroll).padding(TackleSpacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SaveError(model)
        if (model.hasFrame) {
            val previewHeight = if (keyboard) 164.dp else 248.dp
            Box(
                Modifier.heightIn(min = 80.dp, max = previewHeight).aspectRatio(model.frameRatio)
                    .clip(TackleShapes.media).testTag("details:preview"),
                contentAlignment = Alignment.Center,
            ) {
                AttachmentFrame(model, previewImage)
                if (onFocus != null) MulberryButton(
                    stringResource(Res.string.details_focus), onFocus,
                    size = ButtonSize.Compact,
                    enabled = !model.saving,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).testTag("details:focus"),
                )
            }
        }
        MulberryAboutField(
            value = model.description,
            onValueChange = onInput,
            label = label,
            enabled = !model.saving,
            modifier = Modifier.focusRequester(requester).semantics { contentDescription = label }.testTag("details:alt"),
        )
        val hint = when (model.type) {
            MediaAttachmentType.AUDIO -> Res.string.details_audio_hint
            MediaAttachmentType.VIDEO, MediaAttachmentType.GIFV -> Res.string.details_video_hint
            else -> Res.string.details_photo_hint
        }
        Text(
            stringResource(hint), Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    LaunchedEffect(returnToInput) { if (returnToInput && !model.saving) requester.requestFocus() }
}

@Composable
private fun FocusEditor(
    model: Model,
    onChange: (Float, Float) -> Unit,
    back: () -> Unit,
    previewImage: @Composable (() -> Unit)?,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(model.saveFailed) { if (model.saveFailed) scroll.scrollTo(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val frameHeight = (maxHeight - 176.dp).coerceAtLeast(160.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(TackleSpacing.screenEdge),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SaveError(model)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.details_focus), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                MulberryButton(
                    stringResource(Res.string.details_reset), { onChange(0f, 0f) },
                    priority = ButtonPriority.Text,
                    enabled = !model.saving && model.focus != (0f to 0f),
                    modifier = Modifier.testTag("details:reset"),
                )
            }
            AttachedImageFocusSelector(model, onChange, Modifier.heightIn(max = frameHeight), previewImage)
            Text(stringResource(Res.string.details_focus_hint), style = MaterialTheme.typography.bodyMedium)
            MulberryButton(
                stringResource(Res.string.details_describe), back,
                priority = ButtonPriority.Secondary,
                enabled = !model.saving,
                modifier = Modifier.testTag("details:describe"),
            )
        }
    }
}

@Composable
private fun SaveError(model: Model) {
    if (model.saveFailed) {
        MulberryMessage(stringResource(Res.string.details_save_error), MessageKind.Error, Modifier.testTag("details:error"))
    }
}

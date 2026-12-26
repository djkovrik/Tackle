package com.sedsoftware.tackle.compose.ui.editor

import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleFields
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleSelector
import tackle.shared.compose.generated.resources.schedule_apply
import com.sedsoftware.tackle.editor.PostSchedule
import kotlinx.datetime.Instant
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.ui.editor.content.MobileInputHints
import com.sedsoftware.tackle.compose.ui.editor.content.DesktopInputHints
import com.sedsoftware.tackle.compose.ui.editor.content.rememberInputHints
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import com.sedsoftware.tackle.compose.designsystem.inlineReveal
import androidx.compose.runtime.key
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import com.sedsoftware.tackle.compose.ui.editor.child.poll.PollSettingsDialog
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.model.EditorToolbarItem
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.EditorAttachmentsContent
import com.sedsoftware.tackle.compose.ui.editor.child.details.EditorAttachmentDetailsContent
import com.sedsoftware.tackle.compose.ui.editor.child.emoji.EditorEmojisContent
import com.sedsoftware.tackle.compose.ui.editor.child.header.EditorHeaderContent
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.VisibilitySelectorDialog
import com.sedsoftware.tackle.compose.ui.editor.child.poll.EditorPollContent
import com.sedsoftware.tackle.compose.ui.editor.child.warning.EditorWarningContent
import com.sedsoftware.tackle.compose.ui.editor.content.EditorToolbar
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduledPostDate
import com.sedsoftware.tackle.compose.ui.editor.content.buildToolbarState
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.emojis.EditorEmojisComponent
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.warning.EditorWarningComponent
import com.sedsoftware.tackle.utils.TackleRegex
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.compose.PickerResultLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_input_hint
import tackle.shared.compose.generated.resources.editor_quote_hint
import tackle.shared.compose.generated.resources.editor_reply_hint
import tackle.shared.compose.generated.resources.editor_remaining
import tackle.shared.compose.generated.resources.editor_remove

@Composable
private fun rememberSendAction(
    component: EditorComponent,
    editorModel: EditorComponent.Model,
    visibility: StatusVisibility,
): () -> Unit {
    val renderedSchedule = editorModel.schedule
    val renderedRevision = editorModel.textRevision
    return remember(component, renderedSchedule, renderedRevision, visibility) {
        {
            if (visibility == component.header.model.value.statusVisibility) {
                component.onSendButtonClick(renderedSchedule, renderedRevision)
            }
        }
    }
}

@Composable
private fun rememberRecipients(
    component: EditorComponent,
    model: EditorComponent.Model,
    initiallyOpen: Boolean,
): androidx.compose.runtime.MutableState<Boolean> {
    val addressed = model.isInboxMessage && model.hasRecipient
    return remember(component, addressed) { mutableStateOf(addressed && initiallyOpen) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorContent(
    component: EditorComponent,
    modifier: Modifier = Modifier,
    addressInitiallyOpen: Boolean = false,
    recipientsInitiallyOpen: Boolean = false,
) = MulberryTheme {
    val editorModel: EditorComponent.Model by component.model.subscribeAsState()
    val attachmentsModel: EditorAttachmentsComponent.Model by component.attachments.model.subscribeAsState()
    val emojisModel: EditorEmojisComponent.Model by component.emojis.model.subscribeAsState()
    val headerModel: EditorHeaderComponent.Model by component.header.model.subscribeAsState()
    val pollModel: EditorPollComponent.Model by component.poll.model.subscribeAsState()
    val warningModel: EditorWarningComponent.Model by component.warning.model.subscribeAsState()

    val attachmentDetailsSlot: ChildSlot<*, EditorAttachmentDetailsComponent> by component.attachmentDetailsDialog.subscribeAsState()

    val launcher = rememberAttachmentPicker(component)

    val visibility = headerModel.statusVisibility
    val contextError = editorContextError(editorModel, visibility)
    val known = editorModel.statusCharactersLimit >= 0
    val limitError = limitMessage(editorModel)

    val list = rememberLazyListState()
    val hasContext = editorModel.hasContext(visibility)
    val warningButton = rememberDraftToolFocus(component, list, hasContext, warningModel, pollModel)

    val details = attachmentDetailsSlot.child?.instance
    val panel = emojisModel.emojisContentVisible && !editorModel.sending
    val query by component.emojiQuery.collectAsState()
    var category by remember(component) { mutableStateOf<String?>(null) }
    val body = remember(component) { BodyFocus() }
    val headerOpen = headerModel.statusVisibilityPickerDisplayed || headerModel.localePickerDisplayed
    val dateOpen = editorModel.scheduleRequest != null
    val send = rememberSendAction(component, editorModel, visibility)
    var recipientsOpen by rememberRecipients(component, editorModel, recipientsInitiallyOpen)
    val toolOpen = warningModel.disableRequest != null || pollModel.durationPickerVisible
    val modal = details != null || headerOpen || dateOpen || toolOpen
    val hints = editorHints(component, panel, modal, editorModel)
    RestoreEditorInput(component, panel, query, body, list, hasContext, !modal && !editorModel.sending)
    val background = if (details == null && !dateOpen) Modifier else {
        Modifier.focusProperties { canFocus = false }.clearAndSetSemantics {}
    }
    val draftFocus = remember(component) { DraftFocus() }
    DraftDiscard(component, draftFocus)
    Scaffold(
        modifier = modifier.imePadding().then(background).onPreviewKeyEvent {
            val back = it.type == KeyEventType.KeyDown && it.key in listOf(Key.Escape, Key.Back)
            if (panel && !modal && back) {
                component.onBackButtonClick()
                true
            } else false
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { scaffoldPadding: PaddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues = scaffoldPadding)
                .consumeWindowInsets(paddingValues = scaffoldPadding)
                .systemBarsPadding(),
        ) {
            // Header
            EditorHeaderContent(
                enabled = !editorModel.sending,
                model = headerModel.copy(
                    domain = editorModel.publicDomain.ifBlank { headerModel.domain },
                    sendButtonAvailable = headerModel.sendButtonAvailable && canSubmit(editorModel, contextError),
                ),
                addressInitiallyOpen = addressInitiallyOpen,
                scheduled = editorModel.schedule != null,
                isReply = editorModel.replyAuthor != null,
                isDirect = editorModel.replyVisibility == StatusVisibility.DIRECT,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                languageComponent = component.header,
                onVisibilityPickerRequest = { component.header.onStatusVisibilityPickerRequest(true) },
                onSendClick = send,
                onBackClick = { component.onBackButtonClick() },
            )

            AnimatedVisibility(visible = editorModel.sending) {
                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }

            // Scrollable part
            LazyColumn(
                state = list,
                verticalArrangement = Arrangement.Top,
                modifier = Modifier.weight(weight = 1f, fill = true),
            ) {
                if (hasContext) {
                    item(key = "editor:context") {
                        EditorContext(editorModel, visibility, contextError, recipientsOpen) { recipientsOpen = !recipientsOpen }
                    }
                }
                // Warning
                item {
                    if (warningModel.warningContentVisible) {
                        EditorWarningContent(
                            draftFocus = draftFocus,
                            enabled = !editorModel.sending,
                            text = warningModel.text,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            onTextInput = component.warning::onTextInput,
                            onTextClear = component.warning::onClearTextInput,
                        )
                    }
                }

                item(key = "editor:input") {
                    // Reset the platform selection manager when leaving a modal scope. The
                    // authoritative draft and its UTF-16 selection remain in the component.
                    androidx.compose.runtime.key(headerModel.statusVisibilityPickerDisplayed) {
                        EditorInput(component, editorModel, limitError ?: contextError, body, hints, panel, draftFocus)
                    }
                }

                // Attachments
                item {
                    AnimatedVisibility(
                        visible = attachmentsModel.attachmentsContentVisible,
                        enter = inlineReveal(),
                        exit = ExitTransition.None,
                    ) {
                        EditorAttachmentsContent(
                            model = attachmentsModel,
                            enabled = !editorModel.sending,
                            onDelete = component.attachments::onFileDelete,
                            onRetry = component.attachments::onFileRetry,
                            onEdit = component.attachments::onFileEdit,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            detailsVisible = details != null,
                        )
                    }
                }

                // Poll
                item {
                    if (pollModel.pollContentVisible) {
                        EditorPollContent(
                            draftFocus = draftFocus,
                            component = component.poll,
                            enabled = !editorModel.sending,
                            model = pollModel,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                }
            }

            MobileInputHints(
                suggestions = if (body.composing) emptyList() else hints,
                onSelect = component::onInputHintSelect,
                domain = editorModel.publicDomain.ifBlank { headerModel.domain },
            )

            if (limitError != null) {
                Text(
                    limitError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.step)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            val scheduleFocus = rememberScheduleFocus(component, editorModel)
            editorModel.schedule?.let { schedule ->
                ScheduledPostDate(
                    schedule, !editorModel.sending, scheduleFocus.row,
                    edit = component::openSchedule,
                    reset = { component.resetSchedule(schedule) },
                )
            }
            HorizontalDivider()
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(TackleSpacing.step),
            ) {
                // Toolbar
                EditorToolbar(
                    warningButton = warningButton,
                    scheduleButton = scheduleFocus.tool,
                    items = buildToolbarState(editorModel, attachmentsModel, emojisModel, pollModel, warningModel),
                    onClick = { component.onToolbarAction(it, launcher) },
                )
                if (known) RemainingCharacters(editorModel, Modifier.align(Alignment.CenterVertically))
            }
            if (panel) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    EditorEmojisContent(
                        emojis = emojisModel.emojis,
                        modifier = Modifier.height(minOf(224.dp, maxHeight * PANEL_FRACTION)),
                        onClick = component.emojis::onEmojiClick,
                        category = category,
                        onCategory = { category = it },
                        query = query,
                        onQuery = component::onEmojiQuery,
                        onKeyboard = component::onEmojisButtonClick,
                        autoFocus = true,
                    )
                }
            }
        }
    }

    EditorDialogs(component, editorModel, headerModel, warningModel, pollModel, details)
}

private class ScheduleFocus {
    val tool = FocusRequester()
    val row = FocusRequester()
    var wasOpen = false
    var wasScheduled = false
}

@Composable
private fun rememberScheduleFocus(component: EditorComponent, model: EditorComponent.Model): ScheduleFocus {
    val focus = remember(component) { ScheduleFocus() }
    val open = model.scheduleRequest != null
    val scheduled = model.schedule != null
    LaunchedEffect(focus, open, scheduled) {
        val reset = focus.wasScheduled && !scheduled
        val restoreFocus = focus.wasOpen || reset
        if (!open && !model.sending && restoreFocus) {
            if (scheduled) focus.row.requestFocus() else focus.tool.requestFocus()
        }
        focus.wasOpen = open
        focus.wasScheduled = scheduled
    }
    return focus
}

@Composable
private fun EditorDialogs(
    component: EditorComponent,
    editorModel: EditorComponent.Model,
    headerModel: EditorHeaderComponent.Model,
    warningModel: EditorWarningComponent.Model,
    pollModel: EditorPollComponent.Model,
    details: EditorAttachmentDetailsComponent?,
) {
    val visibility = headerModel.statusVisibility
    warningModel.disableRequest?.let { request ->
        val decide: (Boolean) -> Unit = { component.warning.resolveDisable(request, it) }
        EditorDraftDialog({ decide(false) }) { WarningDecision(decide) }
    }
    if (pollModel.pollContentVisible && pollModel.durationPickerVisible) {
        androidx.compose.runtime.key(component) { PollSettingsDialog(component.poll, pollModel) }
    }

    // Visibility dialog
    if (headerModel.statusVisibilityPickerDisplayed && !editorModel.sending) {
        VisibilitySelectorDialog(component, editorModel, visibility)
    }

    editorModel.scheduleRequest?.let { request ->
        key(component, request) {
            val close = { component.dismissSchedule(request) }
            BackHandler(component.backHandler, onBack = close)
            EditorDraftDialog(close) {
                ScheduleSelector(
                    initial = ScheduleFields.initial(request.openedAt, request.zone, editorModel.schedule?.instant),
                    zone = request.zone,
                    confirmLabel = stringResource(Res.string.schedule_apply),
                    dismiss = close,
                    confirm = { component.applySchedule(request, it) },
                    onInput = request.input::update,
                )
            }
        }
    }

    if (details != null) key(details) {
        EditorAttachmentDetailsContent(component = details)
    }
}

@Composable
private fun editorHints(
    component: EditorComponent,
    panel: Boolean,
    modal: Boolean,
    editorModel: EditorComponent.Model,
): List<EditorInputHintItem> {
    val hints = if (panel || modal || editorModel.sending) emptyList() else editorModel.suggestions
    BackHandler(component.backHandler, !modal && (panel || hints.isNotEmpty()), component::onBackButtonClick)
    return hints
}

private const val BODY_INDEX = 1

@Composable
private fun RestoreEditorInput(
    component: EditorComponent,
    panel: Boolean,
    query: String?,
    body: BodyFocus,
    list: LazyListState,
    hasContext: Boolean,
    canReturn: Boolean,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var returning by remember(component) { mutableStateOf(false) }
    LaunchedEffect(component, panel, query) {
        if (panel && query == null) keyboard?.hide()
        if (returning && !panel && canReturn) {
            if (body.requester == null) list.scrollToItem(if (hasContext) BODY_INDEX + 1 else BODY_INDEX)
            withFrameNanos { }
            body.requester?.requestFocus()
            keyboard?.show()
        }
        returning = panel
    }
}

@Composable
private fun limitMessage(model: EditorComponent.Model): String? {
    val missing = model.insertionOverflow.takeIf { it > 0 } ?: -model.statusCharactersLeft
    return if (model.statusCharactersLimit >= 0 && missing > 0) {
        pluralStringResource(Res.plurals.editor_remove, missing, missing)
    } else null
}

private fun canSubmit(model: EditorComponent.Model, contextError: String?): Boolean =
    model.statusCharactersLimit >= 0 && model.statusCharactersLeft >= 0 && contextError == null

private class BodyFocus {
    var composing by mutableStateOf(false)
    var requester: FocusRequester? = null
}

private fun handleInputFocus(component: EditorComponent, panel: Boolean, focused: Boolean, next: Boolean) {
    if (next == focused) return
    if (next && panel && component.emojis.model.value.emojisContentVisible) component.onEmojisButtonClick()
    if (!next && !panel) component.dismissHints()
}

@Composable
private fun EditorInput(
    component: EditorComponent,
    model: EditorComponent.Model,
    limitError: String?,
    body: BodyFocus,
    suggestions: List<EditorInputHintItem>,
    panel: Boolean,
    draftFocus: DraftFocus,
) {
    val focus = remember(component) { FocusRequester() }
    DisposableEffect(body, focus) {
        body.requester = focus
        onDispose {
            if (body.requester === focus) {
                body.requester = null
                body.composing = false
            }
        }
    }
    // Keep IME-only updates (including a changed composition with unchanged text) local to the field.
    // Reconcile external edits such as a selected suggestion without carrying a stale composing range.
    var lastInput by remember(component) { mutableStateOf<TextFieldValue?>(null) }
    val scope = rememberCoroutineScope()
    var focused by remember(component) { mutableStateOf(false) }
    val selection = TextRange(model.statusTextSelection.first, model.statusTextSelection.second)
    val value = lastInput?.takeIf { it.text == model.statusText && it.selection == selection }
        ?: TextFieldValue(model.statusText, selection)
    val hint = stringResource(
        when {
            model.quoteTarget != null -> Res.string.editor_quote_hint
            model.replyAuthor != null -> Res.string.editor_reply_hint
            else -> Res.string.editor_input_hint
        }
    )
    val tag = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    val hints = rememberInputHints(
        value, if (focused) suggestions else emptyList(),
        component::onInputHintSelect, component::dismissHints, domain = model.publicDomain,
    )
    BasicTextField(
        value = value,
        onTextLayout = hints::onTextLayout,
        enabled = !model.sending,
        onValueChange = {
            body.composing = it.composition != null
            lastInput = it
            if (it.text == value.text && it.selection == value.selection) return@BasicTextField
            val range = it.selection.start to it.selection.end
            // Compose reports a collapsed selection before blur is delivered. Keep the saved
            // range on blur, but accept deliberate caret movement if focus stays in the field.
            if (it.text == value.text && it.selection.collapsed && !value.selection.collapsed) {
                scope.launch {
                    withFrameNanos { }
                    if (focused && lastInput === it && component.model.value.statusText == it.text) {
                        component.onTextInput(it.text, range)
                    }
                }
            } else {
                component.onTextInput(it.text, range)
            }
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = { source ->
            val annotated = buildAnnotatedString {
                append(source)
                TackleRegex.editorTags.findAll(source.text).forEach {
                    addStyle(tag, it.range.first, it.range.last + 1)
                }
            }
            TransformedText(annotated, OffsetMapping.Identity)
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge)
            .heightIn(min = TackleSpacing.minimumTarget).testTag("editor:input")
            .then(draftFocus.track(focus))
            .onPreviewKeyEvent(hints::onKeyEvent)
            .onFocusChanged {
                handleInputFocus(component, panel, focused, it.isFocused)
                focused = it.isFocused
            }
            .semantics {
                contentDescription = hint
                if (limitError != null) error(limitError)
            },
        decorationBox = { field ->
            Box(Modifier.padding(vertical = TackleSpacing.quoteInset).onGloballyPositioned(hints::onPositioned)) {
                if (value.text.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                field()
                DesktopInputHints(hints)
            }
        },
    )
}

@Preview
@Composable
private fun EditorTabContentPreviewIdle() {
    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                attachmentsButtonAvailable = true,
                emojisButtonAvailable = true,
                pollButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
            )
        )
    }
}

@Preview
@Composable
private fun EditorTabContentPreviewWarning() {
    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                attachmentsButtonAvailable = true,
                emojisButtonAvailable = true,
                pollButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
                warningContentVisible = true,
            )
        )
    }
}

@Preview
@Composable
private fun EditorTabContentPreviewAttachments() {
    val platformFile = PlatformFileWrapper("", "", "", "", 0L, "123 Mb") { ByteArray(0) }

    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                emojisButtonAvailable = true,
                pollButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
                attachmentsContentVisible = true,
                attachmentsButtonAvailable = false,
                attachments = listOf(
                    AttachedFile("id", platformFile.copy(mimeType = "audio"), AttachedFile.Status.LOADING, 0.25f),
                    AttachedFile("id", platformFile.copy(mimeType = "image"), AttachedFile.Status.LOADED, 1f),
                    AttachedFile("id", platformFile.copy(mimeType = "video"), AttachedFile.Status.PENDING, 0f),
                    AttachedFile("id", platformFile.copy(mimeType = "unknown"), AttachedFile.Status.ERROR, 1f),
                )
            )
        )
    }
}

@Preview
@Composable
private fun EditorTabContentPreviewPoll() {
    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                attachmentsButtonAvailable = false,
                emojisButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
                pollOptions = listOf(
                    PollChoiceOption(id = "1", text = "Some text here"),
                    PollChoiceOption(id = "2", text = "Another text here"),
                    PollChoiceOption(id = "3", text = ""),
                ),
                multiselectEnabled = true,
                duration = PollDuration.ONE_DAY,
                insertionAvailable = true,
                deletionAvailable = true,
                pollButtonAvailable = true,
                pollContentVisible = true,
            )
        )
    }
}

@Preview
@Composable
private fun EditorTabContentAccountAndHashTagPreview() {
    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                attachmentsButtonAvailable = true,
                emojisButtonAvailable = true,
                pollButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
                statusText = "This is @mention and #hashTag here.",
                suggestions = listOf(
                    EditorInputHintItem.HashTag("Test"),
                    EditorInputHintItem.HashTag("Tag"),
                    EditorInputHintItem.HashTag("Stop"),
                )
            )
        )
    }
}

@Preview
@Composable
private fun EditorTabContentPreviewEverything() {
    val platformFile = PlatformFileWrapper("", "", "", "", 0L, "123 Mb") { ByteArray(0) }

    TackleScreenPreview {
        EditorContent(
            component = EditorComponentPreview(
                emojisButtonAvailable = true,
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                selectedLocale = AppLocale("English", "en"),
                statusCharactersLeft = 123,
                suggestions = listOf(
                    EditorInputHintItem.HashTag("Test"),
                    EditorInputHintItem.HashTag("Tag"),
                    EditorInputHintItem.HashTag("Stop"),
                ),
                pollOptions = listOf(
                    PollChoiceOption(id = "1", text = "Some text here"),
                    PollChoiceOption(id = "2", text = "Another text here"),
                    PollChoiceOption(id = "3", text = ""),
                ),
                multiselectEnabled = true,
                duration = PollDuration.ONE_DAY,
                insertionAvailable = true,
                deletionAvailable = true,
                pollButtonAvailable = true,
                pollContentVisible = true,
                warningContentVisible = true,
                attachmentsContentVisible = true,
                attachmentsButtonAvailable = true,
                attachments = listOf(
                    AttachedFile("id", platformFile.copy(mimeType = "audio"), AttachedFile.Status.LOADING, 0.25f),
                ),
                schedule = PostSchedule(Instant.parse("2024-08-30T12:34:00Z"), TimeZone.UTC),
                sendingActive = true,
            )
        )
    }
}

@Composable
private fun RemainingCharacters(editorModel: EditorComponent.Model, modifier: Modifier = Modifier) {
    val left = editorModel.statusCharactersLeft
    val remaining = stringResource(Res.string.editor_remaining, left)
    Text(
        text = left.toString(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (editorModel.statusCharactersNearLimit || left < 0) FontWeight.SemiBold else null,
        color = when {
            left < 0 -> MaterialTheme.colorScheme.error
            editorModel.statusCharactersNearLimit -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier.padding(horizontal = TackleSpacing.step)
            .testTag("editor:remaining").semantics { contentDescription = remaining },
    )
}

private const val PANEL_FRACTION = 0.65f
private const val POLL_OFFSET = 3 // Warning, body, attachments

@Composable
private fun rememberAttachmentPicker(component: EditorComponent): PickerResultLauncher =
    rememberFilePickerLauncher(mode = FileKitMode.Multiple()) { files: List<PlatformFile>? ->
        if (component.canAcceptFiles) files?.let(component.attachments::onFilesSelect)
    }

private fun EditorComponent.onToolbarAction(type: EditorToolbarItem.Type, launcher: PickerResultLauncher) {
    when (type) {
        EditorToolbarItem.Type.ATTACH -> launcher.launch()
        EditorToolbarItem.Type.EMOJIS -> onEmojisButtonClick()
        EditorToolbarItem.Type.POLL -> onPollButtonClick()
        EditorToolbarItem.Type.WARNING -> onWarningButtonClick()
        EditorToolbarItem.Type.SCHEDULE -> openSchedule()
    }
}

@Composable
private fun rememberDraftToolFocus(
    component: EditorComponent,
    list: LazyListState,
    hasContext: Boolean,
    warningModel: EditorWarningComponent.Model,
    pollModel: EditorPollComponent.Model,
): FocusRequester {
    val warningButton = remember(component) { FocusRequester() }
    var returning by remember(component) { mutableStateOf(false) }
    LaunchedEffect(warningModel.disableRequest) {
        if (returning && warningModel.disableRequest == null) warningButton.requestFocus()
        returning = warningModel.disableRequest != null
    }
    var previousPoll by remember(component) { mutableStateOf(pollModel.pollContentVisible) }
    var previousWarning by remember(component) { mutableStateOf(warningModel.warningContentVisible) }
    LaunchedEffect(pollModel.pollContentVisible, warningModel.warningContentVisible) {
        val first = if (hasContext) 1 else 0
        if (!previousWarning && warningModel.warningContentVisible) list.scrollToItem(first)
        if (!previousPoll && pollModel.pollContentVisible) list.scrollToItem(first + POLL_OFFSET)
        previousWarning = warningModel.warningContentVisible
        previousPoll = pollModel.pollContentVisible
    }
    return warningButton
}

// The toolbar and the dialog can both take focus. Remember only a still-mounted input.
internal class DraftFocus {
    private var last: FocusRequester? = null

    @Composable
    fun track(field: FocusRequester): Modifier {
        DisposableEffect(this, field) {
            onDispose { if (last === field) last = null }
        }
        return Modifier.focusRequester(field).onFocusChanged { if (it.isFocused) last = field }
    }

    fun restore() {
        last?.requestFocus()
    }
}

@Composable
private fun DraftDiscard(component: EditorComponent, draftFocus: DraftFocus) {
    val request by component.discardRequest.subscribeAsState()
    var wasOpen by remember(component) { mutableStateOf(false) }
    LaunchedEffect(request.request) {
        if (request.request == null && wasOpen) draftFocus.restore()
        wasOpen = request.request != null
    }
    request.request?.let { token ->
        androidx.compose.runtime.key(token) {
            val stay = { component.resolveDiscard(token, false) }
            EditorDraftDialog(stay) {
                EditDiscardDecision(stay) {
                    wasOpen = false
                    component.resolveDiscard(token, true)
                }
            }
        }
    }
}

package com.sedsoftware.tackle.compose.ui.scheduled

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftDialog
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftSheet
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleFields
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleSelector
import com.sedsoftware.tackle.compose.ui.editor.content.minuteText
import com.sedsoftware.tackle.compose.ui.editor.content.offsetLabel
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import kotlinx.coroutines.delay
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_error_schedule_date
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.details_consequence
import tackle.shared.compose.generated.resources.details_deleting
import tackle.shared.compose.generated.resources.details_edit
import tackle.shared.compose.generated.resources.details_remove
import tackle.shared.compose.generated.resources.details_saving
import tackle.shared.compose.generated.resources.home_menu_scheduled
import tackle.shared.compose.generated.resources.queue_hide
import tackle.shared.compose.generated.resources.queue_months
import tackle.shared.compose.generated.resources.queue_retry_hint
import tackle.shared.compose.generated.resources.queue_show
import tackle.shared.compose.generated.resources.scheduled_confirm
import tackle.shared.compose.generated.resources.scheduled_delete
import tackle.shared.compose.generated.resources.scheduled_details
import tackle.shared.compose.generated.resources.scheduled_details_loading
import tackle.shared.compose.generated.resources.scheduled_gone
import tackle.shared.compose.generated.resources.scheduled_keep
import tackle.shared.compose.generated.resources.scheduled_load_error
import tackle.shared.compose.generated.resources.scheduled_local
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.scheduled_reschedule
import tackle.shared.compose.generated.resources.scheduled_save_error
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.status_more_actions

@Composable
internal fun ScheduledDetailsContent(
    component: ScheduledDetailsComponent,
    modifier: Modifier = Modifier,
    fixedNow: Instant? = null,
    fixedZone: TimeZone? = null,
) = key(component) {
    val state by component.model.subscribeAsState()
    val model = if (component.current()) state else Model(loading = false, gone = true)
    val edit = remember { FocusRequester() }
    val more = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    var exitKey by remember { mutableStateOf<Key?>(null) }
    val panel = model.panel
    val zone = fixedZone ?: TimeZone.currentSystemDefault()
    MulberryTheme {
        TackleScreenLayout(
            modifier.onPreviewKeyEvent {
                if (it.key == Key.Escape || it.key == Key.Back) {
                    if (it.type == KeyEventType.KeyDown) exitKey = it.key
                    if (it.type == KeyEventType.KeyUp && exitKey == it.key) {
                        exitKey = null
                        component.onBack()
                    }
                    true
                } else false
            },
            headerColor = MaterialTheme.colorScheme.secondaryContainer,
            cornerRadius = 8.dp,
            topBar = { DetailsHeader(component, model, more) },
        ) {
            val post = model.status
            when {
                post != null -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TimeRow(post, zone, edit, !model.saving, component::onEdit)
                    Feedback(model, retry, component::onRetry)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PostDetails(post, model.revealed) { component.onReveal(post, !model.revealed) }
                }
                model.gone -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Text(stringResource(Res.string.scheduled_gone), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    MulberryButton(stringResource(Res.string.home_menu_scheduled), component::onBack)
                }
                model.failed -> MulberryFailure(
                    stringResource(Res.string.scheduled_load_error), stringResource(Res.string.queue_retry_hint),
                    MessageAction(stringResource(Res.string.common_retry), component::onRetry), StatePlacement.Screen,
                )
                else -> MulberryLoading(stringResource(Res.string.scheduled_details_loading), StatePlacement.Screen)
            }
        }
        if (panel != null && panel !is Panel.Menu) {
            val dismiss = { component.onDismiss(panel) }
            key(panel) {
                if (fixedNow != null) {
                    Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        DetailsSheet(component, model, panel, dismiss, fixedNow)
                    }
                } else {
                    EditorDraftDialog(dismiss) { DetailsSheet(component, model, panel, dismiss, null) }
                }
            }
        }
    }
    var previous by remember { mutableStateOf<Panel?>(null) }
    LaunchedEffect(panel, model.saving, model.failed, model.invalidTime, model.status) {
        val canFocus = !model.saving && model.status != null
        if (fixedNow == null && panel == null && canFocus) {
            // Scaffold attaches the header and body focus targets during layout.
            withFrameNanos { }
            when {
                model.failed -> retry.requestFocus()
                previous is Panel.Picker || model.invalidTime -> edit.requestFocus()
                previous != null -> more.requestFocus()
                else -> edit.requestFocus()
            }
        }
        previous = panel
    }
}

@Composable
private fun DetailsHeader(component: ScheduledDetailsComponent, model: Model, more: FocusRequester) {
    val back = stringResource(Res.string.status_content_description_back)
    val title = stringResource(Res.string.scheduled_details)
    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding()) {
        val stacked = maxWidth < 352.dp * LocalDensity.current.fontScale
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(component::onBack, Modifier.semantics { contentDescription = back }, enabled = !model.saving) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                if (!stacked) Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (model.status != null && !model.saving) Box {
                    val label = stringResource(Res.string.status_more_actions)
                    val menu = model.panel as? Panel.Menu
                    MenuTrigger(
                        label, MenuPresentation.Dropdown, component::onMenu,
                        Modifier.focusRequester(more).testTag("details.more"), expanded = menu != null,
                    )
                    if (menu != null) {
                        val cancel = MenuCommand(stringResource(Res.string.scheduled_delete), AtlasIcon.EDITOR_DELETE, true) {
                            component.onCancelPost(menu)
                        }
                        MenuPopup(
                            label, listOf(listOf(cancel)), MenuPresentation.Dropdown,
                            dismiss = { component.onDismiss(menu) }, choose = { it.onClick() },
                        )
                    }
                }
            }
            if (stacked) Text(
                title, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun DetailsSheet(
    component: ScheduledDetailsComponent,
    model: Model,
    panel: Panel,
    dismiss: () -> Unit,
    fixedNow: Instant?,
) {
    val post = model.status ?: return
    if (panel is Panel.Picker) {
        val original = post.scheduledInstant?.toLocalDateTime(panel.zone) ?: post.scheduledAt
        val draft = model.draft?.let {
            if (it.zone == panel.zone) it.local else it.local.toInstant(it.zone).toLocalDateTime(panel.zone)
        }
        ScheduleSelector(
            ScheduleFields(draft ?: original), panel.zone, stringResource(Res.string.scheduled_reschedule),
            dismiss, { component.onReschedule(panel, it) }, fixedNow,
            onInput = panel.input::update, baseline = ScheduleFields(original),
        )
    } else if (panel is Panel.Confirm) {
        val keep = remember { FocusRequester() }
        val timeout = LocalViewConfiguration.current.doubleTapTimeoutMillis
        var ready by remember { mutableStateOf(fixedNow != null) }
        EditorDraftSheet(stringResource(Res.string.scheduled_confirm), dismiss) {
            Text(stringResource(Res.string.details_consequence))
            MulberryButton(
                stringResource(Res.string.scheduled_keep), dismiss,
                Modifier.fillMaxWidth().focusRequester(keep).testTag("details.keep"),
            )
            MulberryButton(
                stringResource(Res.string.details_remove), { if (ready) component.onDelete(panel) },
                Modifier.fillMaxWidth().testTag("details.confirm"), priority = ButtonPriority.DestructiveText, enabled = ready,
            )
            LaunchedEffect(Unit) {
                if (fixedNow == null) {
                    keep.requestFocus()
                    delay(timeout)
                    ready = true
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeRow(post: ScheduledStatus, zone: TimeZone, edit: FocusRequester, enabled: Boolean, open: () -> Unit) {
    val instant = post.scheduledInstant ?: post.scheduledAt.toInstant(zone)
    val local = instant.toLocalDateTime(zone)
    val month = stringResource(Res.string.queue_months).split(" ")[local.month.ordinal]
    val label = stringResource(Res.string.details_edit)
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, TackleShapes.control) else Modifier
    FlowRow(
        Modifier.fillMaxWidth().focusRequester(edit).testTag("details.edit")
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = open)
            .tackleActionSize().then(ring).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.padding(end = 8.dp)) {
            Text("${local.dayOfMonth} $month ${local.year}, ${local.minuteText()}", style = MaterialTheme.typography.titleMedium)
            Text(
                "${stringResource(Res.string.scheduled_local)} · ${zone.offsetLabel(instant)}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.tackleActionSize(), verticalAlignment = Alignment.CenterVertically) {
            AtlasGlyph(AtlasIcon.EDITOR_EDIT, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
            Text(label, Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ColumnScope.Feedback(model: Model, retry: FocusRequester, onRetry: () -> Unit) {
    when {
        model.saving -> {
            val label = stringResource(if (model.deleting) Res.string.details_deleting else Res.string.details_saving)
            Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            MulberryLoading(label, StatePlacement.Embedded)
        }
        model.failed || model.invalidTime -> {
            val error = if (model.invalidTime) Res.string.common_error_schedule_date else Res.string.scheduled_save_error
            Text(stringResource(error), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            if (model.failed) MulberryButton(
                stringResource(Res.string.common_retry), onRetry, Modifier.focusRequester(retry).testTag("details.retry"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.PostDetails(post: ScheduledStatus, revealed: Boolean, toggle: () -> Unit) {
    val params = post.params
    val warning = params.spoilerText.isNotBlank()
    val count = maxOf(params.mediaIds.size, post.mediaAttachments.size)
    val sensitive = params.sensitive && count > 0
    if (warning) Text(params.spoilerText, style = MaterialTheme.typography.titleMedium)
    if (warning || sensitive) {
        MulberryButton(
            stringResource(if (revealed) Res.string.queue_hide else Res.string.queue_show), toggle,
            Modifier.testTag("details.reveal"), priority = ButtonPriority.Secondary,
        )
    }
    if (warning && !revealed) return
    Text(params.text.ifBlank { stringResource(Res.string.scheduled_media) }, style = MaterialTheme.typography.bodyLarge)
    QueueMetadata(post, count, sensitive && !revealed)
    params.poll?.options?.forEach { Text("• $it") }
    if (sensitive && !revealed) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        post.mediaAttachments.forEach { file ->
            if (file.previewUrl.isNotBlank()) {
                TackleImage(
                    file.previewUrl, TackleImageParams(file.blurhash, 1f), file.description,
                    Modifier.size(112.dp).clip(TackleShapes.control),
                    contentScale = ContentScale.Crop,
                )
            } else if (file.description.isNotBlank()) {
                Text(file.description)
            }
        }
    }
}

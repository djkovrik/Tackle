package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.list_editor_checking
import tackle.shared.compose.generated.resources.list_editor_saving
import tackle.shared.compose.generated.resources.lists_failed
import tackle.shared.compose.generated.resources.lists_follow_hint
import tackle.shared.compose.generated.resources.lists_hidden_posts
import tackle.shared.compose.generated.resources.lists_membership
import tackle.shared.compose.generated.resources.lists_profile_empty
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.lists_unsupported
import tackle.shared.compose.generated.resources.picker_add_failed
import tackle.shared.compose.generated.resources.picker_check
import tackle.shared.compose.generated.resources.picker_open
import tackle.shared.compose.generated.resources.picker_remove_failed
import tackle.shared.compose.generated.resources.picker_unknown
import tackle.shared.compose.generated.resources.status_alt_close

@Composable
internal fun PickerWindow(component: ListsComponent, model: Model, state: LazyListState, rows: ListRows, back: FocusRequester) {
    MulberryTheme {
        if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
            ModalBottomSheet(
                sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
                onDismissRequest = component::onBack,
                sheetState = rememberModalBottomSheetState(
                    skipPartiallyExpanded = true,
                    confirmValueChange = { it != SheetValue.Hidden || !component.model.value.busy },
                ),
                shape = TackleShapes.sheet,
                containerColor = MaterialTheme.colorScheme.surface,
            ) { ListPicker(component, model, state, rows, back) }
        } else {
            Dialog(onDismissRequest = component::onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                    ListPicker(component, model, state, rows, back)
                }
            }
        }
    }
}

@Composable
internal fun ListPicker(
    component: ListsComponent,
    model: Model,
    state: LazyListState = rememberLazyListState(),
    rows: ListRows = rememberListRows(),
    back: FocusRequester = remember { FocusRequester() },
) {
    val title = stringResource(Res.string.lists_title)
    val inspect = LocalInspectionMode.current
    LaunchedEffect(Unit) {
        if (!inspect && !rows.returning && !model.busy) {
            withFrameNanos { }
            back.requestFocus()
        }
    }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 620.dp).semantics { paneTitle = title }.onPreviewKeyEvent {
            if (it.key == Key.Escape || it.key == Key.Back) {
                if (it.type == KeyEventType.KeyUp) component.onBack()
                true
            } else false
        },
    ) {
        PickerHeader(title, component, model, back)
        if (model.loading || model.failed || model.capabilities?.lists != true) {
            Column(Modifier.verticalScroll(rememberScrollState())) { PickerInfo(model, component) }
            return@Column
        }
        rows.Restore(state, model.lists, 1, back) { focus ->
            LazyColumn(Modifier.fillMaxWidth().testTag("lists-rows"), state) {
                item { PickerInfo(model, component) }
                items(model.lists, key = { it.id }) { list ->
                    PickerRow(component, model, list, focus) {
                        if (component.model.value === model && !model.busy) {
                            rows.capture(state, list.id)
                            component.onOpen(list.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(title: String, component: ListsComponent, model: Model, back: FocusRequester) {
    val close = stringResource(Res.string.status_alt_close)
    val handle = model.accountHandle.orEmpty().removePrefix("@")
    val address = if ('@' in handle || model.localDomain.isBlank()) "@$handle" else "@$handle@${model.localDomain}"
    Column {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = component::onBack, enabled = !model.busy,
                modifier = Modifier.focusRequester(back).testTag("lists-back").tackleActionSize().semantics { contentDescription = close },
            ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
            Column(Modifier.weight(1f).heightIn(max = 144.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
    }
}

@Composable
private fun PickerInfo(model: Model, component: ListsComponent) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        when {
            model.loading -> Text(stringResource(Res.string.explore_loading))
            model.failed -> key(model.failureId) {
                Text(stringResource(Res.string.lists_failed), color = MaterialTheme.colorScheme.error)
                MulberryButton(stringResource(Res.string.common_retry), { component.onRetryRead(model.failureId) })
            }
            model.capabilities?.lists != true -> Text(stringResource(Res.string.lists_unsupported))
            model.lists.isEmpty() -> Text(stringResource(Res.string.lists_profile_empty))
            !model.following -> Text(stringResource(Res.string.lists_follow_hint), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PickerRow(
    component: ListsComponent,
    model: Model,
    list: MastodonList,
    rowFocus: @Composable (String) -> Modifier,
    open: () -> Unit,
) {
    val member = list.id in model.memberships
    val failure = model.membershipFailures[list.id]
    val allowed = member || model.following
    val label = stringResource(Res.string.picker_open, list.title)
    val membership = stringResource(Res.string.lists_membership, list.title)
    val toggle = remember { FocusRequester() }
    val arrow = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(model, refocus) {
        if (refocus && !model.busy && component.model.value === model) {
            when {
                failure != null -> retry.requestFocus()
                allowed -> toggle.requestFocus()
                else -> arrow.requestFocus()
            }
            refocus = false
        }
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            key(model.pickerVisit, model.revision, model.failureId) {
                MulberryChoice(
                    list.title, ChoiceKind.Checkbox, member,
                    onCheckedChange = {
                        refocus = true
                        component.onSetMembership(list.id, it, model)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp).focusRequester(toggle).testTag("lists-toggle-${list.id}")
                        .semantics { contentDescription = membership },
                    enabled = !model.busy && allowed && failure == null,
                    supportingText = if (list.exclusive == true) stringResource(Res.string.lists_hidden_posts) else null,
                )
            }
            VerticalDivider(Modifier.height(24.dp))
            IconButton(
                onClick = open, enabled = !model.busy,
                modifier = rowFocus(list.id).focusRequester(arrow).testTag("lists-open-${list.id}").tackleActionSize()
                    .semantics { contentDescription = label },
            ) { AtlasGlyph(AtlasIcon.EDITOR_BACK, Modifier.rotate(BACK_TO_FORWARD), MaterialTheme.colorScheme.primary) }
        }
        val pending = model.pendingMembership
        if (pending?.list?.id == list.id) {
            Text(
                stringResource(if (pending.uncertain) Res.string.list_editor_checking else Res.string.list_editor_saving),
                Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (failure != null) {
            val message = when {
                failure.uncertain -> Res.string.picker_unknown
                failure.add -> Res.string.picker_add_failed
                else -> Res.string.picker_remove_failed
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    stringResource(message, list.title), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                )
                key(model.failureId) {
                    MulberryButton(
                        stringResource(if (failure.uncertain) Res.string.picker_check else Res.string.common_retry),
                        {
                            refocus = true
                            component.onRetryMembership(list.id, model)
                        },
                        Modifier.focusRequester(retry).testTag("lists-retry-${list.id}"),
                        priority = ButtonPriority.Text, enabled = !model.busy,
                    )
                }
            }
        }
        HorizontalDivider()
    }
}

private const val BACK_TO_FORWARD = 180f

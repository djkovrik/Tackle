package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.domain.model.FeatureApproval
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_add
import tackle.shared.compose.generated.resources.collections_address
import tackle.shared.compose.generated.resources.collections_check_member
import tackle.shared.compose.generated.resources.collections_check
import tackle.shared.compose.generated.resources.collections_denied
import tackle.shared.compose.generated.resources.collections_direct
import tackle.shared.compose.generated.resources.collections_duplicate
import tackle.shared.compose.generated.resources.collections_full
import tackle.shared.compose.generated.resources.collections_hint
import tackle.shared.compose.generated.resources.collections_load_failed
import tackle.shared.compose.generated.resources.collections_lookup
import tackle.shared.compose.generated.resources.collections_lookup_failed
import tackle.shared.compose.generated.resources.collections_manual
import tackle.shared.compose.generated.resources.collections_paused
import tackle.shared.compose.generated.resources.collections_request
import tackle.shared.compose.generated.resources.collections_retry_lookup
import tackle.shared.compose.generated.resources.collections_retry_send
import tackle.shared.compose.generated.resources.collections_save_failed
import tackle.shared.compose.generated.resources.collections_member_uncertain
import tackle.shared.compose.generated.resources.collections_sending_request
import tackle.shared.compose.generated.resources.collections_adding
import tackle.shared.compose.generated.resources.collections_looking_up
import tackle.shared.compose.generated.resources.collections_checking
import tackle.shared.compose.generated.resources.status_alt_close

private val Model.canDismissPicker get() = !busy || searching

private fun CollectionsComponent.dismissPicker(model: Model) {
    val current = this.model.value
    if (current.pickerInstance === model.pickerInstance && current.canDismissPicker) onClose()
}

@Composable
internal fun AccountPicker(component: CollectionsComponent, model: Model) {
    val dismiss = { component.dismissPicker(model) }
    if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { it != SheetValue.Hidden || component.model.value.canDismissPicker },
            ),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            CollectionPickerForm(component, model, Modifier.testTag("picker.sheet"))
        }
    } else {
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(16.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                CollectionPickerForm(component, model, Modifier.testTag("picker.dialog"))
            }
        }
    }
}

@Composable
internal fun CollectionPickerForm(component: CollectionsComponent, model: Model, modifier: Modifier = Modifier) {
    val field = remember { FocusRequester() }
    val result = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val close = stringResource(Res.string.status_alt_close)
    val retry = model.feedback == Feedback.LOOKUP_FAILED
    val hasResult = model.candidate != null || retry || model.inputPaused
    LaunchedEffect(model.pickerAttempt, model.busy, hasResult) {
        if (!model.busy) {
            withFrameNanos { }
            if (hasResult) {
                keyboard?.hide()
                result.requestFocus()
            } else field.requestFocus()
        }
    }
    Column(
        modifier.fillMaxWidth().imePadding().onPreviewKeyEvent {
            if (it.key == Key.Escape || it.key == Key.Back) {
                if (it.type == KeyEventType.KeyUp) component.dismissPicker(model)
                true
            } else false
        }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.collections_add), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                { component.dismissPicker(model) },
                Modifier.size(48.dp).testTag("picker.close").semantics { contentDescription = close },
                enabled = model.canDismissPicker,
            ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
        }
        PickerSearch(component, model, field)
        PickerResult(component, model, result)
    }
}

@Composable
private fun PickerSearch(component: CollectionsComponent, model: Model, field: FocusRequester) {
    val label = stringResource(Res.string.collections_lookup)
    val editing = remember { mutableStateOf(false) }
    val enabled = model.available && !model.busy && model.address.trim().removePrefix("@").isNotBlank()
    fun search() {
        if (enabled && component.model.value === model) component.onLookup(model.address)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MulberrySearchField(
            model.address,
            {
                val current = component.model.value
                if (current.pickerInstance === model.pickerInstance && current.pickerAttempt == model.pickerAttempt) {
                    component.onAddressChange(it)
                }
            },
            stringResource(Res.string.collections_address),
            Modifier.weight(1f).focusRequester(field).testTag("picker.address").onFocusChanged {
                editing.value = it.isFocused
            }.onPreviewKeyEvent {
                if (editing.value && (it.key == Key.Enter || it.key == Key.NumPadEnter)) {
                    if (it.type == KeyEventType.KeyUp) search()
                    true
                } else false
            },
            enabled = model.available && model.canDismissPicker,
            keyboardActions = KeyboardActions(onSearch = { search() }),
        )
        IconButton(
            ::search, Modifier.size(48.dp).testTag("picker.search").semantics { contentDescription = label }, enabled = enabled,
        ) { AtlasGlyph(AtlasIcon.MATERIAL_SEARCH) }
    }
}

@Composable
private fun PickerResult(component: CollectionsComponent, model: Model, result: FocusRequester) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val candidate = model.candidate
        if (candidate != null) Identity(candidate, Modifier.fillMaxWidth(), expanded = true)
        val manual = candidate?.featureApproval == FeatureApproval.MANUAL
        val message = pickerMessage(model)
        val action = pickerAction(model, manual)
        if (message != null) {
            val focus = if (candidate != null && action == null && !model.busy) Modifier.focusRequester(result).focusable() else Modifier
            val colors = MaterialTheme.colorScheme
            Text(
                stringResource(message), focus.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (model.feedback != null || model.checkingMembership) colors.error else colors.onSurfaceVariant,
            )
        }
        if (action != null) key(model.pickerAttempt, action) {
            MulberryButton(
                stringResource(action),
                {
                    if (component.model.value === model) when {
                        model.inputPaused || model.checkingMembership -> component.onRetry()
                        model.feedback == Feedback.LOOKUP_FAILED -> component.onLookup(model.address)
                        else -> component.onAdd()
                    }
                },
                Modifier.fillMaxWidth().focusRequester(result).testTag("picker.action"),
            )
        }
    }

private fun pickerMessage(model: Model): StringResource? {
    val candidate = model.candidate
    val manual = candidate?.featureApproval == FeatureApproval.MANUAL
    return when {
        model.addingMember -> if (manual) Res.string.collections_sending_request else Res.string.collections_adding
        model.searching -> Res.string.collections_looking_up
        model.busy -> Res.string.collections_checking
        model.inputPaused -> Res.string.collections_paused
        model.checkingMembership && model.feedback == Feedback.LOAD_FAILED -> Res.string.collections_load_failed
        model.checkingMembership -> Res.string.collections_member_uncertain
        model.feedback == Feedback.LOOKUP_FAILED -> Res.string.collections_lookup_failed
        model.feedback == Feedback.SAVE_FAILED -> Res.string.collections_save_failed
        candidate == null -> Res.string.collections_hint
        model.selected?.items?.any { it.accountId == candidate.id } == true -> Res.string.collections_duplicate
        candidate.featureApproval == FeatureApproval.DENIED -> Res.string.collections_denied
        !model.canAdd -> Res.string.collections_full
        manual -> Res.string.collections_manual
        else -> null
    }
}

private fun pickerAction(model: Model, manual: Boolean) = when {
    model.busy -> null
    model.inputPaused -> Res.string.collections_check
    model.checkingMembership -> Res.string.collections_check_member
    model.feedback == Feedback.LOOKUP_FAILED -> Res.string.collections_retry_lookup
    !model.canAdd -> null
    model.feedback == Feedback.SAVE_FAILED -> Res.string.collections_retry_send
    manual -> Res.string.collections_request
    else -> Res.string.collections_direct
}

package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import com.sedsoftware.tackle.profile.safety.FiltersComponent.RuleError
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.filters_add
import tackle.shared.compose.generated.resources.filters_add_keyword
import tackle.shared.compose.generated.resources.filters_add_post
import tackle.shared.compose.generated.resources.filters_case
import tackle.shared.compose.generated.resources.filters_check
import tackle.shared.compose.generated.resources.filters_duplicate
import tackle.shared.compose.generated.resources.filters_edit_keyword
import tackle.shared.compose.generated.resources.filters_hint
import tackle.shared.compose.generated.resources.filters_keyword
import tackle.shared.compose.generated.resources.filters_keyword_required
import tackle.shared.compose.generated.resources.filters_post
import tackle.shared.compose.generated.resources.filters_post_digits
import tackle.shared.compose.generated.resources.filters_post_link
import tackle.shared.compose.generated.resources.filters_post_max
import tackle.shared.compose.generated.resources.filters_post_required
import tackle.shared.compose.generated.resources.filters_whole

@Composable
internal fun RuleOverlay(model: Model, actions: EditorActions) {
    if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        val current by rememberUpdatedState(actions)
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = actions::back,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { value ->
                    // The component owns dismissal, including the dirty check. Keep the sheet under the prompt.
                    if (value == SheetValue.Hidden) current.back()
                    value != SheetValue.Hidden
                },
            ),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            FilterForm(model, actions)
        }
    } else {
        Dialog(onDismissRequest = actions::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                FilterForm(model, actions)
            }
        }
    }
}

@Composable
internal fun FilterForm(model: Model, actions: EditorActions, interactive: Boolean = true) {
    val word = model.draft as? Draft.Keyword
    val post = model.draft as? Draft.Post
    val editing = word?.id != null
    val title = stringResource(when {
        post != null -> Res.string.filters_add_post
        editing -> Res.string.filters_edit_keyword
        else -> Res.string.filters_add_keyword
    })
    val enabled = !model.busy && !model.needsCheck && !model.confirmDiscard
    val input = remember { FocusRequester() }
    val submit = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var touched by remember { mutableStateOf(model.dirty) }
    if (interactive) LaunchedEffect(model.confirmDiscard, model.busy, model.requestNumber) {
        if (!model.confirmDiscard && !model.busy) {
            withFrameNanos { }
            if (model.failed && model.canSave || model.needsCheck) submit.requestFocus() else input.requestFocus()
        }
    }
    Column(
        Modifier.fillMaxWidth().imePadding().featureBack(actions::back).semantics { paneTitle = title }
            .verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        val error = model.ruleError?.takeIf { touched }?.let { stringResource(it.message()) }
        MulberryTextField(
            value = word?.text ?: post?.statusId.orEmpty(),
            onValueChange = { value ->
                touched = true
                actions.update {
                    when (it) {
                        is Draft.Keyword -> it.copy(text = value)
                        is Draft.Post -> it.copy(statusId = value)
                        is Draft.Group -> it
                    }
                }
            },
            label = stringResource(if (post == null) Res.string.filters_keyword else Res.string.filters_post),
            modifier = Modifier.focusRequester(input).testTag("filter-input"),
            enabled = enabled,
            errorMessage = error,
            showErrorText = false,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (post == null) KeyboardType.Text else KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = {
                touched = true
                if (enabled) actions.save()
            }),
        )
        Text(
            error ?: stringResource(if (post == null) Res.string.filters_case else Res.string.filters_hint),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (error == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
        if (word != null) MulberryChoice(
            stringResource(Res.string.filters_whole), ChoiceKind.Switch, word.wholeWord,
            { actions.edit(word.copy(wholeWord = it)) }, Modifier.testTag("filter-whole"), enabled,
        )
        EditorFeedback(model)
        RuleActions(model, actions, editing, submit)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleActions(model: Model, actions: EditorActions, editing: Boolean, submit: FocusRequester) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        MulberryButton(
            stringResource(Res.string.common_cancel), actions::back, Modifier.testTag("filter-cancel"),
            priority = ButtonPriority.Text, enabled = !model.busy,
        )
        val action = when {
            model.needsCheck -> Res.string.filters_check
            model.failed -> Res.string.common_retry
            editing -> Res.string.edit_save
            else -> Res.string.filters_add
        }
        MulberryButton(
            stringResource(action), actions::save, Modifier.focusRequester(submit).testTag("filter-save"),
            enabled = model.canSave,
        )
    }
}

private fun RuleError.message() = when (this) {
    RuleError.EMPTY_KEYWORD -> Res.string.filters_keyword_required
    RuleError.EMPTY_POST -> Res.string.filters_post_required
    RuleError.URL -> Res.string.filters_post_link
    RuleError.FORMAT -> Res.string.filters_post_digits
    RuleError.OVERFLOW -> Res.string.filters_post_max
    RuleError.DUPLICATE -> Res.string.filters_duplicate
}

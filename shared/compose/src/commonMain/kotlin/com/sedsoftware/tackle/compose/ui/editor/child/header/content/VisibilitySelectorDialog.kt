package com.sedsoftware.tackle.compose.ui.editor.child.header.content

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceMark
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getDescription
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.extension.audienceIcon
import com.sedsoftware.tackle.compose.ui.quotes.policyLabel
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.header.editorAudiences
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.editor_audience
import tackle.shared.compose.generated.resources.editor_audience_back
import tackle.shared.compose.generated.resources.quote_policy

@Composable
internal fun VisibilitySelectorDialog(component: EditorComponent, model: EditorComponent.Model, visibility: StatusVisibility) {
    var nested by remember(component) { mutableStateOf(false) }
    var returning by remember(component) { mutableStateOf(false) }
    val policy = nested && model.canSetPolicy(visibility)
    // A queued click must not change a newly opened picker, even for the same editor.
    var active by remember(component, policy) { mutableStateOf(true) }
    DisposableEffect(component, policy) { onDispose { active = false } }
    val dismiss: () -> Unit = dismiss@{
        if (!active) return@dismiss
        if (nested) {
            nested = false
            returning = true
        } else {
            component.header.onStatusVisibilityPickerRequest(false)
        }
    }
    LaunchedEffect(policy, nested) { if (nested && !policy) dismiss() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().pointerInput(policy) { detectTapGestures { dismiss() } })
            AudienceSheet(
                model, visibility, policy, returning, dismiss,
                openPolicy = { if (active) nested = true },
                select = {
                    if (active && component.header.model.value.statusVisibilityPickerDisplayed && !nested) {
                        returning = false
                        component.header.onStatusVisibilitySelect(it)
                    }
                },
                selectPolicy = {
                    if (active && component.header.model.value.statusVisibilityPickerDisplayed && nested) {
                        component.onQuoteApprovalPolicySelect(it)
                    }
                },
            )
        }
    }
}

@Composable
internal fun AudienceSheet(
    model: EditorComponent.Model,
    visibility: StatusVisibility,
    policy: Boolean,
    returning: Boolean = false,
    dismiss: () -> Unit = {},
    openPolicy: () -> Unit = {},
    select: (StatusVisibility) -> Unit = {},
    selectPolicy: (String?) -> Unit = {},
) {
    val title = stringResource(if (policy) Res.string.quote_policy else Res.string.editor_audience)
    val focus = remember { FocusRequester() }
    val showPolicy = model.canSetPolicy(visibility)
    val current = model.quoteApprovalPolicy.takeIf { model.policySelected }
    Surface(
        modifier = Modifier.widthIn(max = sheetMaxWidth(desktopMax = 560.dp)).fillMaxWidth().semantics { paneTitle = title }
            .onPreviewKeyEvent {
                if (it.key == Key.Escape || it.key == Key.Back) {
                    if (it.type == KeyEventType.KeyUp) dismiss()
                    true
                } else false
            },
        shape = TackleShapes.sheet,
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.postBlock),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (policy) SheetIcon(AtlasIcon.EDITOR_BACK, stringResource(Res.string.editor_audience_back), dismiss)
                Text(title, Modifier.weight(1f).padding(TackleSpacing.postBlock), style = MaterialTheme.typography.titleMedium)
                SheetIcon(AtlasIcon.ATTACHMENT_CANCEL, stringResource(Res.string.common_cancel), dismiss)
            }
            key(policy) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Column(Modifier.selectableGroup()) {
                        if (policy) {
                            listOf(null, "public", "followers", "nobody").forEach { value ->
                                ChoiceRow(
                                    stringResource(policyLabel(value, true)), current == value,
                                    focus, { selectPolicy(value) }, Modifier.testTag("editor:policy:$value"),
                                )
                            }
                        } else {
                            val source = model.replyVisibility ?: model.quoteTarget?.visibility?.takeIf { it == StatusVisibility.PRIVATE }
                            val range = editorAudiences(source, model.quoteTarget == null)
                            StatusVisibility.entries.filter { it in range }.forEach { value ->
                                ChoiceRow(
                                    stringResource(value.getTitle()), visibility == value,
                                    focus, { select(value) }, Modifier.testTag("editor:visibility:$value"),
                                    value.audienceIcon(), stringResource(value.getDescription()),
                                )
                            }
                        }
                    }
                    if (showPolicy && !policy) {
                        HorizontalDivider()
                        PolicyLink(current, returning, openPolicy)
                    }
                }
            }
        }
    }
    LaunchedEffect(policy) {
        if (policy || !returning || !showPolicy) focus.requestFocus()
    }
}

@Composable
private fun SheetIcon(icon: AtlasIcon, label: String, dismiss: () -> Unit) {
    Box(
        Modifier.clickable(role = Role.Button, onClick = dismiss).semantics { contentDescription = label }.tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) { AtlasGlyph(icon) }
}

@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    focus: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: AtlasIcon? = null,
    detail: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().then(if (selected) Modifier.focusRequester(focus) else Modifier)
            .onFocusChanged { focused = it.isFocused }.selectable(selected, role = Role.RadioButton, onClick = onClick)
            .tackleActionSize().then(if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier)
            .padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postBlock),
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.quoteInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) AtlasGlyph(icon, tint = if (selected) colors.primary else colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        ChoiceMark(ChoiceKind.Radio, selected)
    }
}

@Composable
private fun PolicyLink(current: String?, returning: Boolean, openPolicy: () -> Unit) {
    val trigger = remember { FocusRequester() }
    Row(
        Modifier.fillMaxWidth().focusRequester(trigger).testTag("editor:policy")
            .clickable(role = Role.Button, onClick = openPolicy).tackleActionSize()
            .padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postBlock),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.quote_policy).removeSuffix("?"), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(policyLabel(current, true)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT)
    }
    LaunchedEffect(returning) { if (returning) trigger.requestFocus() }
}

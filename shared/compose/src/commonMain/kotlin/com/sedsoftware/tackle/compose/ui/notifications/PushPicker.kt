package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.push_count
import tackle.shared.compose.generated.resources.push_disable
import tackle.shared.compose.generated.resources.push_disable_hint
import tackle.shared.compose.generated.resources.push_disable_title
import tackle.shared.compose.generated.resources.push_done
import tackle.shared.compose.generated.resources.push_empty
import tackle.shared.compose.generated.resources.push_leave
import tackle.shared.compose.generated.resources.push_leave_hint
import tackle.shared.compose.generated.resources.push_leave_title
import tackle.shared.compose.generated.resources.push_source
import tackle.shared.compose.generated.resources.push_types

@Composable
internal fun PushPicker(draft: PushDraft, action: (PushAction) -> Unit = {}) {
    val source = draft.picker == PushCategory.SOURCE
    val close = remember { FocusRequester() }
    val cancel = { action(PushAction.Cancel) }
    val label = stringResource(Res.string.common_cancel)
    Column(Modifier.fillMaxWidth().featureBack(cancel).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (source) Res.string.push_source else Res.string.push_types),
                Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            )
            IconButton(cancel, Modifier.focusRequester(close).testTag("push-cancel").semantics { contentDescription = label }) {
                AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL, Modifier.size(24.dp))
            }
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .then(if (source) Modifier.selectableGroup() else Modifier),
        ) {
            if (source) {
                PushState.sources.forEach { policy ->
                    MulberryChoice(
                        stringResource(pushPolicies.getValue(policy)), ChoiceKind.Radio, policy == draft.policy,
                        { action(PushAction.Choose(policy)) }, Modifier.testTag("push-$policy"),
                    )
                    HorizontalDivider()
                }
            } else {
                PushState.types.forEach { type ->
                    MulberryChoice(
                        stringResource(alertTypeLabels.getValue(type)), ChoiceKind.Checkbox, type in draft.selection,
                        { action(PushAction.Choose(type)) }, Modifier.testTag("push-$type"),
                    )
                    HorizontalDivider()
                }
            }
        }
        if (!source) {
            val empty = draft.selection.isEmpty()
            val count = if (empty) stringResource(Res.string.push_empty)
            else stringResource(Res.string.push_count, draft.selection.size, PushState.types.size)
            Text(
                count, Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = if (empty) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MulberryButton(
                stringResource(Res.string.push_done), { action(PushAction.Done) },
                Modifier.fillMaxWidth().testTag("push-done"), enabled = !empty,
            )
        }
    }
    LaunchedEffect(Unit) { close.requestFocus() }
}

@Composable
internal fun PushPrompt(disable: Boolean, cancel: () -> Unit, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 432.dp).padding(16.dp).featureBack(cancel), shape = TackleShapes.media) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (disable) Res.string.push_disable_title else Res.string.push_leave_title),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(if (disable) Res.string.push_disable_hint else Res.string.push_leave_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel, Modifier.fillMaxWidth().focusRequester(focus).testTag("push-keep"),
                priority = ButtonPriority.Text,
            )
            MulberryButton(
                stringResource(if (disable) Res.string.push_disable else Res.string.push_leave), confirm,
                Modifier.fillMaxWidth().testTag(if (disable) "push-confirm" else "push-leave"),
                priority = ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.ListsComponent.Removal
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.members_check
import tackle.shared.compose.generated.resources.members_follow_preserved
import tackle.shared.compose.generated.resources.members_remove
import tackle.shared.compose.generated.resources.members_remove_failed
import tackle.shared.compose.generated.resources.members_remove_title
import tackle.shared.compose.generated.resources.members_removing
import tackle.shared.compose.generated.resources.members_uncertain

@Composable
internal fun MemberRemovalDialog(component: ListsComponent, model: Model, removal: Removal, title: String, address: String) {
    val cancel = { component.onCancelRemoval(removal) }
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MemberRemovalCard(model, title, address, cancel, interactive = true) {
            if (model.changeFailed) component.onRetryChange(model.failureId) else component.onConfirmRemoval(removal)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemberRemovalCard(
    model: Model,
    title: String,
    address: String,
    cancel: () -> Unit,
    interactive: Boolean,
    confirm: () -> Unit,
) {
    val stay = remember { FocusRequester() }
    val action = remember { FocusRequester() }
    if (interactive && !model.busy) LaunchedEffect(model.failureId) {
        withFrameNanos { }
        if (model.changeFailed) action.requestFocus() else stay.requestFocus()
    }
    Surface(Modifier.padding(16.dp).widthIn(max = 320.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            Modifier.onPreviewKeyEvent {
                if (it.key == Key.Escape || it.key == Key.Back) {
                    if (it.type == KeyEventType.KeyUp && !model.busy) cancel()
                    true
                } else false
            }.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.members_remove_title, title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(Res.string.members_follow_preserved, address), style = MaterialTheme.typography.bodyMedium)
            if (model.changeFailed) {
                Text(
                    stringResource(if (model.uncertain) Res.string.members_uncertain else Res.string.members_remove_failed),
                    Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                )
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), cancel, Modifier.focusRequester(stay).testTag("member-cancel"),
                    ButtonSize.Compact, ButtonPriority.Text, enabled = !model.busy,
                )
                val label = when {
                    model.uncertain -> Res.string.members_check
                    model.busy -> Res.string.members_removing
                    model.changeFailed -> Res.string.common_retry
                    else -> Res.string.members_remove
                }
                key(model.failureId) {
                    MulberryButton(
                        stringResource(label), confirm, Modifier.focusRequester(action).testTag("member-confirm"),
                        ButtonSize.Compact, if (model.uncertain) ButtonPriority.Text else ButtonPriority.DestructiveText,
                        enabled = !model.busy,
                    )
                }
            }
        }
    }
}

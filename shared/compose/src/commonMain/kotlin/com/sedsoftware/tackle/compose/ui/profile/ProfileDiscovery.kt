@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.profile_collections_consent
import tackle.shared.compose.generated.resources.profile_discover
import tackle.shared.compose.generated.resources.profile_discovery_off
import tackle.shared.compose.generated.resources.profile_discovery_on
import tackle.shared.compose.generated.resources.profile_discovery_unavailable
import tackle.shared.compose.generated.resources.profile_discovery_undo
import tackle.shared.compose.generated.resources.profile_discovery_unsupported
import tackle.shared.compose.generated.resources.profile_unknown

@Composable
internal fun ProfileDiscovery(model: Model, focus: EditorFocus, change: (Boolean?) -> Unit) {
    val value = model.profile?.discoverable
    val editable = !model.readOnly && !model.confirmDiscard
    val enabled = editable && model.supportsDiscovery == true
    val primary = remember { FocusRequester() }
    var restore by remember(model.attempt) { mutableStateOf(false) }
    fun choose(next: Boolean?) {
        if (editable && (enabled || next == model.originalDiscovery)) {
            restore = enabled
            change(next)
        }
    }
    LaunchedEffect(model.discoveryRevision) {
        if (restore && enabled) primary.requestFocus()
        restore = false
    }

    HorizontalDivider()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = stringResource(Res.string.profile_discover)
        if (value != null) {
            MulberryChoice(
                label, ChoiceKind.Switch, value, { choose(it) },
                focus.input().focusRequester(primary).testTag("editor.discovery"), enabled,
            )
        } else {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
        DiscoveryHint(model)
        if (model.supportsCollections) {
            Text(
                stringResource(Res.string.profile_collections_consent), Modifier.testTag("editor.discovery.collections"),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (value == null && model.supportsDiscovery == true) {
            DiscoveryOptions(focus, primary, enabled) { choose(it) }
        } else if (value != model.originalDiscovery) {
            MulberryButton(
                stringResource(Res.string.profile_discovery_undo), { choose(model.originalDiscovery) },
                focus.input().testTag("editor.discovery.undo"), ButtonSize.Compact, ButtonPriority.Text, editable,
            )
        }
    }
}

@Composable
private fun DiscoveryHint(model: Model) {
    val message = when (model.supportsDiscovery) {
        null -> Res.string.profile_discovery_unavailable
        false -> Res.string.profile_discovery_unsupported
        true -> if (model.profile?.discoverable == null) Res.string.profile_unknown else null
    }
    if (message != null) {
        Text(stringResource(message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DiscoveryOptions(focus: EditorFocus, primary: FocusRequester, enabled: Boolean, choose: (Boolean) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (on in listOf(true, false)) {
            val label = if (on) Res.string.profile_discovery_on else Res.string.profile_discovery_off
            MulberryButton(
                stringResource(label), { choose(on) },
                focus.input().then(if (on) Modifier.focusRequester(primary) else Modifier)
                    .testTag(if (on) "editor.discovery.on" else "editor.discovery.off")
                    .weight(1f).border(1.dp, MaterialTheme.colorScheme.outlineVariant, TackleShapes.control),
                ButtonSize.Compact, ButtonPriority.Text, enabled,
            )
        }
    }
}

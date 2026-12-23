package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.profile.ProfileTabComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.profile_address
import tackle.shared.compose.generated.resources.profile_approval
import tackle.shared.compose.generated.resources.profile_approval_disable_error
import tackle.shared.compose.generated.resources.profile_approval_enable_error
import tackle.shared.compose.generated.resources.profile_approval_load_error
import tackle.shared.compose.generated.resources.profile_approval_loading
import tackle.shared.compose.generated.resources.profile_find
import tackle.shared.compose.generated.resources.profile_invalid
import tackle.shared.compose.generated.resources.profile_logout
import tackle.shared.compose.generated.resources.profile_logout_details

@Composable
internal fun FollowApproval(component: ProfileTabComponent) {
    val approval by component.approval.subscribeAsState()
    val locked = approval.locked
    val retry = remember { FocusRequester() }
    val toggle = remember { FocusRequester() }
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(approval) {
        if (requested && !approval.busy) {
            requested = false
            if (approval.failed) retry.requestFocus() else if (locked != null) toggle.requestFocus()
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge)) {
        val control = if (locked != null) {
            Modifier.focusRequester(toggle).toggleable(
                value = locked,
                enabled = !approval.busy,
                role = Role.Switch,
                onValueChange = {
                    requested = true
                    component.onApprovalChange(it)
                },
            )
        } else {
            Modifier
        }
        Row(
            modifier = Modifier.fillMaxWidth().testTag("profile.approval").then(control).tackleActionSize().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.profile_approval), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (locked != null) {
                Switch(checked = locked, onCheckedChange = null, enabled = !approval.busy)
            }
        }
        val status = when {
            approval.failed && locked == null -> Res.string.profile_approval_load_error
            approval.failed && locked == true -> Res.string.profile_approval_disable_error
            approval.failed -> Res.string.profile_approval_enable_error
            locked == null -> Res.string.profile_approval_loading
            approval.busy -> Res.string.edit_saving
            else -> null
        }
        if (status != null) {
            Text(
                text = stringResource(status),
                style = MaterialTheme.typography.bodyMedium,
                color = if (approval.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (approval.failed) {
            MulberryButton(
                stringResource(Res.string.common_retry), {
                    requested = true
                    component.onApprovalRetry()
                },
                Modifier.testTag("profile.retry").focusRequester(retry), priority = ButtonPriority.Text,
            )
        }
    }
}

@Composable
internal fun ProfileLogout(component: ProfileTabComponent, cancel: () -> Unit, visible: () -> Boolean) {
    val focus = remember { FocusRequester() }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = TackleSpacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(component.accountLabel, style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(Res.string.profile_logout_details), style = MaterialTheme.typography.bodyLarge)
        MulberryButton(
            stringResource(Res.string.common_cancel), {
                active = false
                cancel()
            },
            Modifier.focusRequester(focus), priority = ButtonPriority.Text,
        )
        MulberryButton(
            stringResource(Res.string.profile_logout),
            {
                if (active && visible() && component.canInteract()) {
                    active = false
                    component.onLogoutClick()
                }
            },
            Modifier.testTag("profile.confirm"), priority = ButtonPriority.DestructiveText,
        )
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
internal fun ProfileLookup(component: ProfileTabComponent, address: String, change: (String) -> Unit, visible: () -> Boolean) {
    var invalid by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val latest by rememberUpdatedState(address)
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    fun submit() {
        if (!active || !visible() || !component.canInteract()) return
        if (latest.isBlank() || latest != address) return
        invalid = !component.onAddressSubmit(address)
        if (invalid) focus.requestFocus() else {
            active = false
            manager.clearFocus()
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = TackleSpacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MulberryTextField(
            value = address,
            onValueChange = {
                change(it)
                invalid = false
            },
            label = stringResource(Res.string.profile_address),
            placeholder = "@user@example.org",
            modifier = Modifier.testTag("profile.address").focusRequester(focus).onPreviewKeyEvent {
                if (it.key == Key.Enter || it.key == Key.NumPadEnter) {
                    if (it.type == KeyEventType.KeyUp) submit()
                    true
                } else false
            },
            errorMessage = if (invalid) stringResource(Res.string.profile_invalid) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        MulberryButton(stringResource(Res.string.profile_find), ::submit, enabled = address.isNotBlank())
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

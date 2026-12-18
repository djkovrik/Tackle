package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.history_close
import tackle.shared.compose.generated.resources.push_all
import tackle.shared.compose.generated.resources.push_allow
import tackle.shared.compose.generated.resources.push_app_settings
import tackle.shared.compose.generated.resources.push_ask
import tackle.shared.compose.generated.resources.push_channel_settings
import tackle.shared.compose.generated.resources.push_code
import tackle.shared.compose.generated.resources.push_disable
import tackle.shared.compose.generated.resources.push_enable
import tackle.shared.compose.generated.resources.push_enroll_error
import tackle.shared.compose.generated.resources.push_error
import tackle.shared.compose.generated.resources.push_followed
import tackle.shared.compose.generated.resources.push_follower
import tackle.shared.compose.generated.resources.push_info
import tackle.shared.compose.generated.resources.push_none
import tackle.shared.compose.generated.resources.push_on
import tackle.shared.compose.generated.resources.push_open
import tackle.shared.compose.generated.resources.push_rationale
import tackle.shared.compose.generated.resources.push_request_again
import tackle.shared.compose.generated.resources.push_retry
import tackle.shared.compose.generated.resources.push_settings
import tackle.shared.compose.generated.resources.push_source
import tackle.shared.compose.generated.resources.push_title
import tackle.shared.compose.generated.resources.push_types
import tackle.shared.compose.generated.resources.push_unavailable
import tackle.shared.compose.generated.resources.push_unsupported

private val policies = mapOf(
    "all" to Res.string.push_all,
    "followed" to Res.string.push_followed,
    "follower" to Res.string.push_follower,
    "none" to Res.string.push_none,
)

private val pushTypes = PushState.types.associateWith { alertTypeLabels.getValue(it) }

@Composable
internal fun PushSettingsButton(controller: PushController, modifier: Modifier = Modifier) {
    var open by remember(controller) { mutableStateOf(false) }
    TextButton(
        modifier = modifier.testTag("push-open"),
        onClick = {
            controller.refresh()
            open = true
        },
    ) {
        Text(stringResource(Res.string.push_open))
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }) {
            PushSettings(controller) { open = false }
        }
    }
}

@Composable
internal fun PushSettings(controller: PushController, modifier: Modifier = Modifier, close: () -> Unit) {
    val state by controller.state.collectAsState()
    val scroll = rememberScrollState()
    LaunchedEffect(state.status, state.permission, state.failed) {
        scroll.scrollTo(0)
    }
    Surface(modifier = modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.push_title), style = MaterialTheme.typography.titleLarge)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.failed) {
                Text(
                    stringResource(if (state.status == PushStatus.OFF) Res.string.push_enroll_error else Res.string.push_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            when (state.status) {
                PushStatus.UNAVAILABLE -> Text(stringResource(Res.string.push_unavailable))
                PushStatus.UNSUPPORTED -> Text(stringResource(Res.string.push_unsupported))
                PushStatus.PERMISSION, PushStatus.BLOCKED -> PushPermission(state, controller)
                PushStatus.OFF, PushStatus.ON -> PushForm(state, controller)
            }
            TextButton(onClick = close, modifier = Modifier.align(Alignment.End).testTag("push-close")) {
                Text(stringResource(Res.string.history_close))
            }
        }
    }
}

@Composable
private fun PushPermission(state: PushState, controller: PushController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val (message, request) = when (state.permission) {
            PushPermissionAction.REQUEST -> Res.string.push_ask to Res.string.push_allow
            PushPermissionAction.RATIONALE -> Res.string.push_rationale to Res.string.push_request_again
            PushPermissionAction.RETRY -> Res.string.push_retry to Res.string.push_request_again
            PushPermissionAction.APP_SETTINGS -> Res.string.push_app_settings to null
            PushPermissionAction.CHANNEL_SETTINGS -> Res.string.push_channel_settings to null
            PushPermissionAction.GRANTED -> null to null
        }
        if (message != null) {
            Text(stringResource(message), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (request != null) {
                TackleButton(
                    text = stringResource(request),
                    modifier = Modifier.fillMaxWidth().testTag("push-permission"),
                    enabled = !state.busy,
                    onClick = controller::permission,
                )
                TextButton(onClick = controller::openSettings, modifier = Modifier.testTag("push-settings")) {
                    Text(stringResource(Res.string.push_settings))
                }
            } else {
                TackleButton(
                    text = stringResource(Res.string.push_settings),
                    modifier = Modifier.fillMaxWidth().testTag("push-settings"),
                    onClick = controller::openSettings,
                )
            }
        }
        if (state.status == PushStatus.BLOCKED) DisablePush(controller)
    }
}

@Composable
private fun DisablePush(controller: PushController) {
    TextButton(onClick = controller::disable, modifier = Modifier.testTag("push-disable")) {
        Text(stringResource(Res.string.push_disable), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun PushForm(state: PushState, controller: PushController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val active = state.status == PushStatus.ON
        var alerts by remember(state.alerts, active) { mutableStateOf(state.alerts) }
        var policy by remember(state.policy, active) { mutableStateOf(state.policy) }
        // Never write the beta code to saved state or retain it after submission.
        var code by remember(active) { mutableStateOf("") }
        Text(
            stringResource(if (active) Res.string.push_on else Res.string.push_info),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (active) DisablePush(controller)
        PushChoices(Res.string.push_types, pushTypes, alerts, !state.busy) {
            alerts = if (it in alerts) alerts - it else alerts + it
        }
        PushChoices(Res.string.push_source, policies, setOf(policy), !state.busy) { policy = it }
        if (!active) {
            TackleTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text(stringResource(Res.string.push_code)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("push-code"),
                enabled = !state.busy,
                singleLine = true,
            )
        }
        val ready = if (active) alerts != state.alerts || policy != state.policy else code.isNotBlank()
        TackleButton(
            text = stringResource(if (active) Res.string.edit_save else Res.string.push_enable),
            modifier = Modifier.fillMaxWidth().testTag("push-submit"),
            enabled = ready && alerts.isNotEmpty() && !state.busy,
            onClick = {
                if (active) {
                    controller.update(alerts, policy)
                } else {
                    controller.enable(code.trim(), alerts, policy)
                    code = ""
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PushChoices(
    title: StringResource,
    options: Map<String, StringResource>,
    selected: Set<String>,
    enabled: Boolean,
    choose: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (key, name) ->
                FilterChip(
                    selected = key in selected,
                    enabled = enabled,
                    onClick = { choose(key) },
                    leadingIcon = if (key in selected) { { Icon(Icons.Default.Check, contentDescription = null) } } else null,
                    label = { Text(stringResource(name)) },
                    modifier = Modifier.testTag("push-$key"),
                )
            }
        }
    }
}

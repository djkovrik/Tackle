package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.push_all
import tackle.shared.compose.generated.resources.push_allow
import tackle.shared.compose.generated.resources.push_app_settings
import tackle.shared.compose.generated.resources.push_ask
import tackle.shared.compose.generated.resources.push_channel_settings
import tackle.shared.compose.generated.resources.push_check
import tackle.shared.compose.generated.resources.push_code
import tackle.shared.compose.generated.resources.push_count
import tackle.shared.compose.generated.resources.push_disable
import tackle.shared.compose.generated.resources.push_disabled
import tackle.shared.compose.generated.resources.push_enable
import tackle.shared.compose.generated.resources.push_enabled
import tackle.shared.compose.generated.resources.push_enroll_error
import tackle.shared.compose.generated.resources.push_error
import tackle.shared.compose.generated.resources.push_followed
import tackle.shared.compose.generated.resources.push_follower
import tackle.shared.compose.generated.resources.push_info
import tackle.shared.compose.generated.resources.push_missing
import tackle.shared.compose.generated.resources.push_more
import tackle.shared.compose.generated.resources.push_none
import tackle.shared.compose.generated.resources.push_on
import tackle.shared.compose.generated.resources.push_paused
import tackle.shared.compose.generated.resources.push_rationale
import tackle.shared.compose.generated.resources.push_request_again
import tackle.shared.compose.generated.resources.push_required
import tackle.shared.compose.generated.resources.push_retry
import tackle.shared.compose.generated.resources.push_saved
import tackle.shared.compose.generated.resources.push_settings
import tackle.shared.compose.generated.resources.push_silent
import tackle.shared.compose.generated.resources.push_source
import tackle.shared.compose.generated.resources.push_subscribed
import tackle.shared.compose.generated.resources.push_sync
import tackle.shared.compose.generated.resources.push_title
import tackle.shared.compose.generated.resources.push_types
import tackle.shared.compose.generated.resources.push_unavailable
import tackle.shared.compose.generated.resources.push_conflict
import tackle.shared.compose.generated.resources.push_uncertain
import tackle.shared.compose.generated.resources.push_unsupported
import tackle.shared.compose.generated.resources.search_back

internal val pushPolicies = mapOf(
    "all" to Res.string.push_all,
    "followed" to Res.string.push_followed,
    "follower" to Res.string.push_follower,
    "none" to Res.string.push_none,
)

private const val SUMMARY_LIMIT = 4

@Composable
internal fun PushPanel(
    state: PushState,
    draft: PushDraft,
    modifier: Modifier = Modifier,
    code: String = "",
    saved: Boolean = false,
    action: (PushAction) -> Unit = {},
) {
    val back = remember { FocusRequester() }
    val source = remember { FocusRequester() }
    val types = remember { FocusRequester() }
    val disable = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    val input = remember { FocusRequester() }
    var restore by remember(state.sessionEpoch, state.status) { mutableStateOf(back) }
    val form = state.status in setOf(PushStatus.ON, PushStatus.OFF)
    val editable = !state.busy && !state.reconcile
    LaunchedEffect(state, draft.picker, draft.prompt) {
        when {
            draft.picker == PushCategory.SOURCE -> restore = source
            draft.picker == PushCategory.TYPES -> restore = types
            draft.prompt == PushConfirmation.DISABLE -> restore = disable
            draft.prompt == PushConfirmation.LEAVE -> restore = back
            !state.busy -> {
                val rejected = state.failed && draft.dirty(state) && state.status == PushStatus.ON
                when {
                    restore !== back -> restore.requestFocus()
                    state.reconcile || rejected -> retry.requestFocus()
                    state.failed && state.status == PushStatus.OFF -> input.requestFocus()
                    else -> back.requestFocus()
                }
                restore = back
            }
        }
    }
    Surface(modifier.fillMaxSize().featureBack { action(PushAction.Back) }) {
        Column {
            val label = stringResource(Res.string.search_back)
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    { action(PushAction.Back) },
                    Modifier.focusRequester(back).testTag("push-close").semantics { contentDescription = label },
                    enabled = !state.busy,
                ) { AtlasGlyph(AtlasIcon.EDITOR_BACK, Modifier.size(24.dp)) }
                Text(
                    stringResource(Res.string.push_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            val scroll = rememberScrollState()
            LaunchedEffect(state.status, state.permission, state.sessionEpoch) { scroll.scrollTo(0) }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeliveryStatus(state)
                if (form) {
                    PushCategories(draft, editable, source, types, action)
                    if (state.status == PushStatus.OFF) {
                        OutlinedTextField(
                            code, { action(PushAction.Code(it)) }, Modifier.fillMaxWidth().focusRequester(input).testTag("push-code"),
                            enabled = editable, singleLine = true, shape = TackleShapes.control,
                            label = { Text(stringResource(Res.string.push_code)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                    }
                }
                if (state.status in setOf(PushStatus.PERMISSION, PushStatus.BLOCKED)) {
                    key(state.sessionEpoch, state.permission, state.status) { PermissionButtons(state, action) }
                }
                if (state.status == PushStatus.ON || state.status == PushStatus.BLOCKED) {
                    MulberryButton(
                        stringResource(Res.string.push_disable), { action(PushAction.Disable) },
                        Modifier.focusRequester(disable).testTag("push-disable"),
                        priority = ButtonPriority.DestructiveText, enabled = !state.busy,
                    )
                }
            }
            if (saved && !state.busy && !state.failed) {
                Text(
                    stringResource(Res.string.push_saved), Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            key(action) { PushFooter(state, draft, code.isNotBlank(), retry, action) }
        }
    }
}

@Composable
private fun DeliveryStatus(state: PushState) {
    val permission = when (state.permission) {
        PushPermissionAction.REQUEST -> Res.string.push_ask
        PushPermissionAction.RATIONALE -> Res.string.push_rationale
        PushPermissionAction.RETRY -> Res.string.push_retry
        PushPermissionAction.APP_SETTINGS -> Res.string.push_app_settings
        PushPermissionAction.CHANNEL_SETTINGS -> Res.string.push_channel_settings
        PushPermissionAction.GRANTED -> Res.string.push_on
    }
    val (title, message) = when (state.status) {
        PushStatus.ON -> Res.string.push_enabled to Res.string.push_on
        PushStatus.OFF -> Res.string.push_disabled to Res.string.push_info
        PushStatus.BLOCKED -> Res.string.push_paused to permission
        PushStatus.PERMISSION -> {
            val settings = state.permission == PushPermissionAction.APP_SETTINGS ||
                state.permission == PushPermissionAction.CHANNEL_SETTINGS
            (if (settings) Res.string.push_disabled else Res.string.push_required) to permission
        }
        PushStatus.UNSUPPORTED -> Res.string.push_missing to Res.string.push_unsupported
        PushStatus.UNAVAILABLE -> Res.string.push_missing to Res.string.push_unavailable
    }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tabIndicator, TackleShapes.media)
            .padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AtlasGlyph(AtlasIcon.TAB_NOTIFICATIONS, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
        if (state.status == PushStatus.BLOCKED) {
            Text(stringResource(Res.string.push_subscribed), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ColumnScope.PermissionButtons(state: PushState, action: (PushAction) -> Unit) {
    val request = when (state.permission) {
        PushPermissionAction.REQUEST -> Res.string.push_allow
        PushPermissionAction.RATIONALE, PushPermissionAction.RETRY -> Res.string.push_request_again
        else -> null
    }
    if (request != null) {
        MulberryButton(
            stringResource(request), { action(PushAction.Allow) },
            Modifier.fillMaxWidth().testTag("push-permission"), enabled = !state.busy,
        )
    }
    MulberryButton(
        stringResource(Res.string.push_settings), { action(PushAction.Settings) },
        Modifier.fillMaxWidth().testTag("push-settings"), enabled = !state.busy,
        priority = if (request == null) ButtonPriority.Primary else ButtonPriority.Secondary,
    )
}

@Composable
private fun ColumnScope.PushCategories(
    draft: PushDraft,
    enabled: Boolean,
    source: FocusRequester,
    types: FocusRequester,
    action: (PushAction) -> Unit,
) {
    val policy = pushPolicies[draft.policy]
    CategoryRow(
        stringResource(Res.string.push_source), policy?.let { stringResource(it) }.orEmpty(),
        enabled, Modifier.focusRequester(source).testTag("push-source"),
    ) { action(PushAction.Open(PushCategory.SOURCE)) }
    if (draft.policy == "none") Text(stringResource(Res.string.push_silent), style = MaterialTheme.typography.bodyMedium)
    val choices = PushState.types.filter { it in draft.alerts }
    val names = choices.take(SUMMARY_LIMIT).map { stringResource(alertTypeLabels.getValue(it)) }.joinToString()
    val summary = if (choices.size > SUMMARY_LIMIT) stringResource(Res.string.push_more, names, choices.size - SUMMARY_LIMIT) else names
    CategoryRow(
        stringResource(Res.string.push_types), stringResource(Res.string.push_count, choices.size, PushState.types.size),
        enabled, Modifier.focusRequester(types).testTag("push-types"), summary,
    ) { action(PushAction.Open(PushCategory.TYPES)) }
}

@Composable
private fun ColumnScope.CategoryRow(
    title: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    detail: String = "",
    open: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, role = Role.Button, onClick = open)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(24.dp))
    }
    HorizontalDivider()
}

@Composable
private fun PushFooter(state: PushState, draft: PushDraft, hasCode: Boolean, retry: FocusRequester, action: (PushAction) -> Unit) {
    val enroll = state.status == PushStatus.OFF
    val submit = enroll || state.status == PushStatus.ON && draft.dirty(state)
    val hasFeedback = state.busy || state.reconcile || state.failed
    if (!submit && !hasFeedback) return
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.failed) {
            val message = when {
                state.conflict -> Res.string.push_conflict
                state.reconcile -> Res.string.push_uncertain
                enroll -> Res.string.push_enroll_error
                else -> Res.string.push_error
            }
            Text(
                stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
        }
        val button = Modifier.fillMaxWidth().focusRequester(retry)
        if (state.reconcile) {
            MulberryButton(
                stringResource(Res.string.push_check), { action(PushAction.Check) },
                button.testTag("push-check"), loading = state.busy, priority = ButtonPriority.Secondary,
            )
        } else if (submit || state.busy) {
            val label = when {
                state.busy -> Res.string.push_sync
                state.failed -> Res.string.common_retry
                enroll -> Res.string.push_enable
                else -> Res.string.edit_save
            }
            MulberryButton(
                stringResource(label), { action(PushAction.Submit) }, button.testTag(if (submit) "push-submit" else "push-progress"),
                enabled = submit && draft.alerts.isNotEmpty() && (!enroll || hasCode), loading = state.busy,
            )
        }
    }
}

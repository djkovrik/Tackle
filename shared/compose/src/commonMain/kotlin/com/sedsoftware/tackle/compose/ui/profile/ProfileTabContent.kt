package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.profile.ProfileTabComponent
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.profile_approval
import tackle.shared.compose.generated.resources.profile_approval_load_error
import tackle.shared.compose.generated.resources.profile_approval_loading
import tackle.shared.compose.generated.resources.profile_approval_disable_error
import tackle.shared.compose.generated.resources.profile_approval_enable_error
import tackle.shared.compose.generated.resources.filters_title
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.moderation_title
import tackle.shared.compose.generated.resources.preferences_title
import tackle.shared.compose.generated.resources.profile_logout
import tackle.shared.compose.generated.resources.profile_logout_details
import tackle.shared.compose.generated.resources.profile_logout_title
import tackle.shared.compose.generated.resources.profile_address
import tackle.shared.compose.generated.resources.profile_invalid
import tackle.shared.compose.generated.resources.profile_find
import tackle.shared.compose.generated.resources.profile_my
import tackle.shared.compose.generated.resources.profile_edit
import tackle.shared.compose.generated.resources.profile_endorsements
import tackle.shared.compose.generated.resources.profile_collections
import tackle.shared.compose.generated.resources.profile_featured_tags
import tackle.shared.compose.generated.resources.profile_followed_tags
import tackle.shared.compose.generated.resources.tab_profile

@Composable
internal fun ProfileTabContent(
    component: ProfileTabComponent,
    modifier: Modifier = Modifier,
) {
    val editor by component.editor.model.subscribeAsState()
    if (editor.open) {
        ProfileEditorContent(component.editor, editor, modifier)
        return
    }
    var confirming by remember(component.accountLabel) { mutableStateOf(false) }
    ProfileContent(
        component = component,
        confirming = confirming,
        onConfirmationChange = { confirming = it },
        modifier = modifier,
    )
}

@Composable
internal fun ProfileContent(
    component: ProfileTabComponent,
    confirming: Boolean,
    onConfirmationChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (confirming) 16.dp else 10.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(Res.drawable.tab_profile),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = if (confirming) stringResource(Res.string.profile_logout_title) else stringResource(Res.string.main_tab_profile),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(text = component.accountLabel, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (confirming) {
            Text(
                text = stringResource(Res.string.profile_logout_details),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 360.dp),
            )
            TextButton(onClick = { onConfirmationChange(false) }) {
                Text(stringResource(Res.string.common_cancel))
            }
            TackleButton(
                text = stringResource(Res.string.profile_logout),
                onClick = component::onLogoutClick,
                modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
            )
        } else {
            TackleButton(
                text = stringResource(Res.string.profile_my),
                onClick = component::onProfileClick,
                modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
            )
            OutlinedButton(onClick = component.editor::onOpen, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.profile_edit))
            }
            OutlinedButton(onClick = component::onEndorsementsClick, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.profile_endorsements), textAlign = TextAlign.Center)
            }
            OutlinedButton(onClick = component::onFeaturedTagsClick, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.profile_featured_tags), textAlign = TextAlign.Center)
            }
            OutlinedButton(onClick = component::onFiltersClick, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.filters_title), textAlign = TextAlign.Center)
            }
            OutlinedButton(onClick = component::onModerationClick, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.moderation_title), textAlign = TextAlign.Center)
            }
            OutlinedButton(onClick = component::onPreferencesClick, modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                Text(stringResource(Res.string.preferences_title), textAlign = TextAlign.Center)
            }
            FollowApproval(component)
            ProfileDiscovery(component)
            ProfileLookup(component)
            TextButton(onClick = { onConfirmationChange(true) }) {
                Text(stringResource(Res.string.profile_logout), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ProfileDiscovery(component: ProfileTabComponent) {
    val supportsCollections by component.supportsCollections.subscribeAsState()
    Column(
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(onClick = component::onFollowedTagsClick, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.profile_followed_tags), textAlign = TextAlign.Center)
        }
        if (supportsCollections) {
            OutlinedButton(onClick = component::onCollectionsClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.profile_collections), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun FollowApproval(component: ProfileTabComponent) {
    val approval by component.approval.subscribeAsState()
    val locked = approval.locked
    Column(Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
        val control = if (locked != null) {
            Modifier.toggleable(
                value = locked,
                enabled = !approval.busy,
                role = Role.Switch,
                onValueChange = component::onApprovalChange,
            )
        } else {
            Modifier
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(control),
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
            TextButton(onClick = component::onApprovalRetry) {
                Text(stringResource(Res.string.common_retry))
            }
        }
    }
}

@Composable
private fun ProfileLookup(component: ProfileTabComponent) {
    var address by rememberSaveable(component.accountLabel) { mutableStateOf("") }
    var invalid by rememberSaveable(component.accountLabel) { mutableStateOf(false) }
    val submit = { invalid = !component.onAddressSubmit(address.trim()) }
    Column(
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TackleTextField(
            value = address,
            onValueChange = {
                address = it
                invalid = false
            },
            modifier = Modifier.fillMaxWidth(),
            isError = invalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            label = { Text(stringResource(Res.string.profile_address)) },
            placeholder = { Text("@user@example.org") },
        )
        if (invalid) {
            Text(
                text = stringResource(Res.string.profile_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        TextButton(onClick = submit, enabled = address.isNotBlank()) {
            Text(stringResource(Res.string.profile_find))
        }
    }
}

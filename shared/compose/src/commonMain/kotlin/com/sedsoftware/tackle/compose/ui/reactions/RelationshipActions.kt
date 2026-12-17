package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.root.AccountProfileComponent
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.featured_change_error
import tackle.shared.compose.generated.resources.profile_close
import tackle.shared.compose.generated.resources.profile_saved
import tackle.shared.compose.generated.resources.social_cancel_request
import tackle.shared.compose.generated.resources.social_details
import tackle.shared.compose.generated.resources.social_familiar
import tackle.shared.compose.generated.resources.social_familiar_error
import tackle.shared.compose.generated.resources.social_follow
import tackle.shared.compose.generated.resources.social_followed_by
import tackle.shared.compose.generated.resources.social_following
import tackle.shared.compose.generated.resources.social_language_hint
import tackle.shared.compose.generated.resources.social_languages
import tackle.shared.compose.generated.resources.social_load_error
import tackle.shared.compose.generated.resources.social_note
import tackle.shared.compose.generated.resources.social_notify
import tackle.shared.compose.generated.resources.social_pending
import tackle.shared.compose.generated.resources.social_reblogs
import tackle.shared.compose.generated.resources.social_remove
import tackle.shared.compose.generated.resources.social_request
import tackle.shared.compose.generated.resources.social_save_note
import tackle.shared.compose.generated.resources.social_save_options
import tackle.shared.compose.generated.resources.social_unfollow

@Composable
internal fun RelationshipActions(component: AccountProfileComponent, model: AccountProfileComponent.Model, account: Account) {
    val hasRelationship = model.relationship != null || model.relationshipBusy || model.relationshipFailed
    if (!hasRelationship && !model.familiarFailed && model.familiarFollowers.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (model.relationshipBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (model.relationshipFailed) Retry(stringResource(Res.string.social_load_error), component::onRetry)
        model.relationship?.let { relationship ->
            val enabled = !model.relationshipBusy && !model.relationshipFailed
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FollowControl(component, relationship, account, enabled)
                RelationshipDetails(component, model, relationship, enabled)
            }
        }
        if (model.familiarFailed) Retry(stringResource(Res.string.social_familiar_error), component::onRetry)
        if (model.familiarFollowers.isNotEmpty()) {
            Column {
                Text(stringResource(Res.string.social_familiar), style = MaterialTheme.typography.titleSmall)
                model.familiarFollowers.forEach { follower ->
                    TextButton(onClick = { component.onFamiliarClick(follower.id) }) { Text("@${follower.acct}") }
                }
            }
        }
    }
}

@Composable
private fun FollowControl(component: AccountProfileComponent, relationship: Relationship, account: Account, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (relationship.followedBy) {
            Text(stringResource(Res.string.social_followed_by), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            relationship.following || relationship.requested -> {
                val status = if (relationship.following) Res.string.social_following else Res.string.social_pending
                val action = if (relationship.following) Res.string.social_unfollow else Res.string.social_cancel_request
                Text(stringResource(status), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                ConfirmAction(action, enabled, component::onUnfollow)
            }
            account.moved == null && !account.suspended -> TackleButton(
                text = stringResource(if (account.locked) Res.string.social_request else Res.string.social_follow),
                enabled = enabled,
                onClick = component::onFollow,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ConfirmAction(label: StringResource, enabled: Boolean, confirm: () -> Unit) {
    var confirming by rememberSaveable(label) { mutableStateOf(false) }
    if (confirming) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { confirming = false }) { Text(stringResource(Res.string.common_cancel)) }
            TackleButton(
                text = stringResource(label),
                enabled = enabled,
                onClick = {
                    confirming = false
                    confirm()
                },
            )
        }
    } else {
        OutlinedButton(onClick = { confirming = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(label))
        }
    }
}

@Composable
private fun RelationshipDetails(
    component: AccountProfileComponent,
    model: AccountProfileComponent.Model,
    relationship: Relationship,
    enabled: Boolean,
) {
    var expanded by rememberSaveable(relationship.id) { mutableStateOf(model.editFailed) }
    var note by rememberSaveable(relationship.id, relationship.note) { mutableStateOf(relationship.note) }
    val options = relationship.options
    var reblogs by rememberSaveable(relationship.id, relationship.following, options) { mutableStateOf(options.reblogs) }
    var notify by rememberSaveable(relationship.id, relationship.following, options) { mutableStateOf(options.notify) }
    var languages by rememberSaveable(relationship.id, relationship.following, options) {
        mutableStateOf(options.languages.joinToString())
    }
    val codes = AccountProfileComponent.parseLanguages(languages)
    val draft = codes?.let { FollowOptions(reblogs, notify, it) }
    val optionsEdited = relationship.following && draft != options
    val noteEdited = note != relationship.note
    val edited = optionsEdited || noteEdited
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) Res.string.profile_close else Res.string.social_details))
        }
        if (expanded) {
            if (relationship.following) {
                FollowSwitch(Res.string.social_reblogs, reblogs, enabled) { reblogs = it }
                FollowSwitch(Res.string.social_notify, notify, enabled) { notify = it }
                TackleTextField(
                    value = languages,
                    onValueChange = { languages = it },
                    enabled = enabled,
                    label = { Text(stringResource(Res.string.social_languages)) },
                    isError = codes == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(Res.string.social_language_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (codes == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TackleButton(
                    text = stringResource(Res.string.social_save_options),
                    enabled = enabled && optionsEdited && draft != null,
                    onClick = { draft?.let(component::onFollowOptions) },
                )
            }
            TackleTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(Res.string.social_note)) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            TackleButton(
                text = stringResource(Res.string.social_save_note),
                enabled = enabled && noteEdited,
                onClick = { component.onSaveNote(note) },
            )
            if (relationship.followedBy) ConfirmAction(Res.string.social_remove, enabled, component::onRemoveFollower)
        }
        if (model.changeFailed) {
            Text(stringResource(Res.string.featured_change_error), color = MaterialTheme.colorScheme.error)
            if (!model.editFailed && !edited) {
                TextButton(onClick = component::onRetryChange, enabled = enabled) { Text(stringResource(Res.string.common_retry)) }
            }
        } else if (model.successCount > 0 && !edited && enabled) {
            Text(stringResource(Res.string.profile_saved), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun FollowSwitch(label: StringResource, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, enabled = enabled, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

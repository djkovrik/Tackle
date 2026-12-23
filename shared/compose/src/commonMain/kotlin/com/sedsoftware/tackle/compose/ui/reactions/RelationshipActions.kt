package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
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
import tackle.shared.compose.generated.resources.social_details
import tackle.shared.compose.generated.resources.social_familiar
import tackle.shared.compose.generated.resources.social_note
import tackle.shared.compose.generated.resources.social_remove
import tackle.shared.compose.generated.resources.social_save_note

@Composable
internal fun RelationshipActions(component: AccountProfileComponent, model: AccountProfileComponent.Model) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        model.relationship?.let { relationship ->
            RelationshipDetails(component, model, relationship, !model.relationshipBusy && !model.relationshipFailed)
        }
        if (model.familiarBusy || model.familiarFailed) {
            key(model.visit, model.familiarAttempt) {
                SocialState(model.familiarBusy, familiar = true, retry = { component.onRetryFamiliar(model) })
            }
        }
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
private fun ConfirmAction(label: StringResource, enabled: Boolean, confirm: () -> Unit) {
    var confirming by rememberSaveable(label) { mutableStateOf(false) }
    if (confirming) {
        Column {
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
    val noteEdited = note != relationship.note
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) Res.string.profile_close else Res.string.social_details))
        }
        if (expanded) {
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
        val saved = model.successCount > 0 && !model.changeFailed
        if (model.changeFailed && !model.followFailed) {
            Text(stringResource(Res.string.featured_change_error), color = MaterialTheme.colorScheme.error)
            if (!model.editFailed && !noteEdited) {
                TextButton(onClick = { component.onRetryChange(model) }, enabled = enabled) {
                    Text(stringResource(Res.string.common_retry))
                }
            }
        } else if (saved && !noteEdited && enabled) {
            Text(stringResource(Res.string.profile_saved), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

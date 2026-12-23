package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.DetailAction
import com.sedsoftware.tackle.root.DetailNotice
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.follower_removed
import tackle.shared.compose.generated.resources.note_deleted
import tackle.shared.compose.generated.resources.note_saved
import tackle.shared.compose.generated.resources.social_familiar
import tackle.shared.compose.generated.resources.social_note

@Composable
internal fun RelationshipActions(component: AccountProfileComponent, model: AccountProfileComponent.Model) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (model.canModerate && model.relationship?.id == model.account?.id && !model.relationship?.note.isNullOrEmpty()) {
            NoteRow(component, model)
        }
        model.notice?.let {
            val message = when (it) {
                DetailNotice.SAVED -> Res.string.note_saved
                DetailNotice.DELETED -> Res.string.note_deleted
                DetailNotice.REMOVED -> Res.string.follower_removed
            }
            Text(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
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
private fun NoteRow(component: AccountProfileComponent, model: AccountProfileComponent.Model) {
    val trigger = remember { FocusRequester() }
    var restore by remember(component, model.visit) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().testTag("note.row").focusRequester(trigger).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(enabled = model.canOpenDetail, role = Role.Button) { component.onDetail(DetailAction.OPEN_ROW, model) }
            .heightIn(min = 48.dp).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        AtlasGlyph(AtlasIcon.VISIBILITY_PRIVATE, Modifier.size(20.dp))
        Text(stringResource(Res.string.social_note), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(20.dp))
    }
    if (model.detail?.fromRow == true) {
        LaunchedEffect(Unit) { restore = true }
    } else if (restore && model.canOpenDetail) {
        LaunchedEffect(Unit) {
            trigger.requestFocus()
            restore = false
        }
    }
}

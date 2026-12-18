package com.sedsoftware.tackle.compose.ui.instance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.inbox_unread
import tackle.shared.compose.generated.resources.instance_add_reaction
import tackle.shared.compose.generated.resources.instance_empty
import tackle.shared.compose.generated.resources.instance_mark_read
import tackle.shared.compose.generated.resources.instance_read
import tackle.shared.compose.generated.resources.instance_remove_reaction

@Composable
internal fun Announcements(component: InstanceComponent, model: Model) {
    val section = Section.ANNOUNCEMENTS
    val idle = section !in model.loading && section !in model.errors && model.busyId == null
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (model.failedId == null && !idle && model.busyId == null) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                SectionStatus(component, model, section)
            }
        }
        AnnouncementList(component, model, idle)
    }
}

@Composable
private fun AnnouncementList(component: InstanceComponent, model: Model, idle: Boolean) {
    val section = Section.ANNOUNCEMENTS
    LazyColumn(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().testTag("instance-announcements-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (idle && model.announcements.isEmpty()) {
            item { Text(stringResource(Res.string.instance_empty), Modifier.padding(16.dp)) }
        }
        items(model.announcements, key = { it.id }) { announcement ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(if (announcement.read) Res.string.instance_read else Res.string.inbox_unread),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (announcement.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(plainContent(announcement.content))
                    Reactions(component, announcement, idle)
                    if (!announcement.read) {
                        TextButton(
                            onClick = { component.onReadClick(announcement.id) },
                            enabled = idle,
                            modifier = Modifier.align(Alignment.End).testTag("instance-read-${announcement.id}"),
                        ) {
                            Text(stringResource(Res.string.instance_mark_read))
                        }
                    }
                    when (announcement.id) {
                        model.busyId -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        model.failedId -> SectionStatus(component, model, section)
                    }
                }
            }
        }
    }
}

private val suggestions = listOf("👍", "❤️", "🎉").map { AnnouncementReaction(it, count = 0, me = false) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Reactions(component: InstanceComponent, announcement: Announcement, idle: Boolean) {
    val reactions = if (announcement.reactionsAllowed) {
        (announcement.reactions + suggestions).distinctBy { it.name }
    } else {
        announcement.reactions
    }
    if (reactions.isEmpty()) return

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        reactions.forEach { reaction ->
            val label = if (reaction.count > 0) "${reaction.name} ${reaction.count}" else reaction.name
            val action = stringResource(
                if (reaction.me) Res.string.instance_remove_reaction else Res.string.instance_add_reaction,
                label,
            )
            FilterChip(
                selected = reaction.me,
                enabled = idle && announcement.reactionsAllowed,
                label = { Text(label) },
                leadingIcon = if (reaction.me) { { Icon(Icons.Default.Check, contentDescription = null) } } else null,
                onClick = { component.onReactionClick(announcement.id, reaction.name) },
                modifier = Modifier.testTag("instance-reaction-${announcement.id}-${reaction.name}").semantics {
                    if (announcement.reactionsAllowed) contentDescription = action
                    liveRegion = LiveRegionMode.Polite
                },
            )
        }
    }
}

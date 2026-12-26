package com.sedsoftware.tackle.compose.ui.instance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section.ANNOUNCEMENTS
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.inbox_unread
import tackle.shared.compose.generated.resources.instance_add_reaction
import tackle.shared.compose.generated.resources.instance_empty
import tackle.shared.compose.generated.resources.instance_mark_read
import tackle.shared.compose.generated.resources.instance_reactions_disabled
import tackle.shared.compose.generated.resources.instance_read
import tackle.shared.compose.generated.resources.instance_remove_reaction

@Composable
internal fun Announcements(component: InstanceComponent, model: Model, visit: InstanceVisit, state: LazyListState) {
    val idle = ANNOUNCEMENTS !in model.loading && ANNOUNCEMENTS !in model.errors && model.busyId == null
    val retry = remember { FocusRequester() }
    val list = remember { FocusRequester() }
    val error = ANNOUNCEMENTS in model.errors && model.failedId == null
    LaunchedEffect(model, visit) {
        if (!visit.active || ANNOUNCEMENTS in model.loading || model.busyId != null) return@LaunchedEffect
        if (error && (visit.notice != null || visit.restore == ANNOUNCEMENTS)) {
            retry.requestFocus()
        } else if (idle && visit.restore == ANNOUNCEMENTS && visit.notice == null) {
            visit.restore = null
            list.requestFocus()
        }
    }
    Column(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
        if (error || ANNOUNCEMENTS in model.loading) {
            Column(Modifier.padding(horizontal = TackleSpacing.screenEdge).focusRequester(retry)) {
                SectionStatus(component, model, ANNOUNCEMENTS, visit)
            }
        }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().focusRequester(list).testTag("instance-announcements-list")
                .sectionFade(model, ANNOUNCEMENTS, model.announcements.isNotEmpty()),
            contentPadding = PaddingValues(start = TackleSpacing.screenEdge, end = TackleSpacing.screenEdge, bottom = 20.dp),
        ) {
            if (idle && model.announcements.isEmpty()) {
                item { Text(stringResource(Res.string.instance_empty), Modifier.focusable().padding(vertical = 16.dp)) }
            }
            itemsIndexed(model.announcements, key = { _, row -> row.id }) { index, row ->
                Column(Modifier.fillMaxWidth().testTag("instance-announcement-${row.id}")) {
                    if (index > 0) HorizontalDivider()
                    Notice(component, model, row, visit, idle)
                }
            }
        }
    }
}

@Composable
private fun Notice(component: InstanceComponent, model: Model, row: Announcement, visit: InstanceVisit, idle: Boolean) {
    val status = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    val read = remember { FocusRequester() }
    val reaction = remember { FocusRequester() }
    var target by remember { mutableStateOf<String?>(null) }
    var mounted by remember { mutableStateOf(true) }
    DisposableEffect(visit) {
        onDispose {
            mounted = false
            if (visit.notice == row.id) visit.notice = null
        }
    }
    val actions = remember(row) { row.reactionChoices() }
    val canRestore = row.reactionsAllowed && target?.let { it in actions } == true
    LaunchedEffect(model, visit) {
        if (!visit.active || visit.notice != row.id) return@LaunchedEffect
        if (idle || model.failedId == row.id) {
            visit.notice = null
            visit.restore = null
            when {
                model.failedId == row.id -> retry
                canRestore -> reaction
                target == null && !row.read -> read
                else -> status
            }.requestFocus()
        }
    }
    fun submit(name: String?) {
        if (mounted && visit.active && idle) component.ifCurrent(model) {
            visit.notice = row.id
            target = name
            if (name == null) component.onReadClick(row.id) else component.onReactionClick(row.id, name)
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        NoticeStatus(row, visit.control.focusRequester(status))
        Text(plainContent(row.content), Modifier.padding(vertical = 8.dp))
        key(model.revision) {
            ReactionGroup(row, actions, visit, idle, target, reaction, ::submit)
            if (!row.read) {
                MulberryButton(
                    text = stringResource(Res.string.instance_mark_read),
                    onClick = { submit(null) },
                    enabled = idle,
                    modifier = visit.control.align(Alignment.End).focusRequester(read).testTag("instance-read-${row.id}"),
                    priority = ButtonPriority.Text,
                )
            }
        }
        when (row.id) {
            model.busyId -> LinearProgressIndicator(Modifier.fillMaxWidth())
            model.failedId -> Column(Modifier.focusRequester(retry)) { SectionStatus(component, model, ANNOUNCEMENTS, visit) }
        }
    }
}

@Composable
private fun NoticeStatus(row: Announcement, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, colors.primary) else Modifier
    Row(
        modifier.testTag("instance-status-${row.id}").semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        }.onFocusChanged { focused = it.isFocused }.focusable().then(ring).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!row.read) Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
        Text(
            stringResource(if (row.read) Res.string.instance_read else Res.string.inbox_unread),
            color = if (row.read) colors.onSurfaceVariant else colors.primary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionGroup(
    row: Announcement,
    actions: Map<String, AnnouncementReaction?>,
    visit: InstanceVisit,
    idle: Boolean,
    target: String?,
    focus: FocusRequester,
    submit: (String) -> Unit,
) {
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            actions.forEach { (name, value) ->
                key(name) {
                    val mine = value?.me == true || name in row.confirmedAdditions
                    val label = value?.count?.takeIf { it > 0 }?.let { "$name $it" } ?: name
                    val description = if (row.reactionsAllowed) {
                        stringResource(if (mine) Res.string.instance_remove_reaction else Res.string.instance_add_reaction, label)
                    } else label
                    var focused by remember { mutableStateOf(false) }
                    val colors = MaterialTheme.colorScheme
                    val ring = if (focused) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier
                    val ripple = rememberActionRipple()
                    val request = if (name == target) Modifier.focusRequester(focus) else Modifier
                    Box(
                        visit.control.then(request).onFocusChanged { focused = it.isFocused }
                            .testTag("instance-reaction-${row.id}-$name")
                            .semantics {
                                contentDescription = description
                                liveRegion = LiveRegionMode.Polite
                            }
                            .selectable(
                                selected = mine, interactionSource = ripple.source, indication = null,
                                enabled = idle && row.reactionsAllowed, role = Role.Button,
                            ) {
                                if (row.reactionsAllowed && idle) submit(name)
                            }.tackleActionSize().then(ring),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier.background(if (mine) colors.tabIndicator else colors.surfaceVariant, CircleShape)
                                .then(ripple.indication(CircleShape)).padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (mine) Text("✓", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                            Text(
                                label,
                                color = if (mine) colors.primary else colors.onSecondaryContainer,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
        if (!row.reactionsAllowed) {
            Text(
                stringResource(Res.string.instance_reactions_disabled),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private fun Announcement.reactionChoices(): Map<String, AnnouncementReaction?> = buildMap {
    reactions.forEach { if (it.name.isNotBlank() && it.name !in this) put(it.name, it) }
    confirmedAdditions.forEach { if (it !in this) put(it, null) }
    if (reactionsAllowed) Announcement.quickReactions.forEach { if (it !in this) put(it, null) }
}

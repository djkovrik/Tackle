package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceMark
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.moderation_initial_post
import tackle.shared.compose.generated.resources.moderation_load_error
import tackle.shared.compose.generated.resources.report_loading
import tackle.shared.compose.generated.resources.moderation_no_posts
import tackle.shared.compose.generated.resources.moderation_posts
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.report_collapse
import tackle.shared.compose.generated.resources.report_count
import tackle.shared.compose.generated.resources.report_expand
import tackle.shared.compose.generated.resources.report_less
import tackle.shared.compose.generated.resources.report_more
import tackle.shared.compose.generated.resources.report_no_other
import tackle.shared.compose.generated.resources.report_original_selected
import tackle.shared.compose.generated.resources.report_page_error

@Composable
internal fun EvidenceToggle(events: ModerationEvents, report: Report, focus: EvidenceFocus) {
    val state = stringResource(if (report.postsOpen) Res.string.menu_expanded else Res.string.menu_collapsed)
    val count = stringResource(Res.string.report_count, report.postIds.size)
    val original = report.initialPostId?.let { it in report.postIds } == true
    Row(
        focus.anchor("posts").fillMaxWidth().semantics { stateDescription = state }
            .clickable(enabled = events.enabled, role = Role.Button) { events.perform { onTogglePosts() } }
            .tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.moderation_posts), style = MaterialTheme.typography.titleSmall)
            Text(
                if (original) stringResource(Res.string.report_original_selected, count) else count,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
            )
            if (!report.postsOpen && events.model.feedback == Feedback.LOAD_FAILED) {
                Text(stringResource(Res.string.moderation_load_error), color = MaterialTheme.colorScheme.error)
            }
        }
        AtlasGlyph(if (report.postsOpen) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE)
    }
}

internal class EvidenceFocus {
    var firstNew by mutableStateOf<Int?>(null)
    var target by mutableStateOf<String?>(null)
}

// The form and the disclosure precede the keyed post rows. A duplicate original only
// enriches the pinned row, so it must not shift focus past the first new post.
private const val POST_START = 2

@Composable
internal fun RestoreEvidenceFocus(events: ModerationEvents, posts: List<Entry>, focus: EvidenceFocus, list: LazyListState) {
    val first = focus.firstNew ?: return
    if (events.model.busy) return
    LaunchedEffect(events, first) {
        val added = posts.getOrNull(first)
        val retry = events.model.feedback == Feedback.LOAD_FAILED
        val footer = retry || events.model.hasMore
        val index = when {
            added != null -> POST_START + first
            footer -> POST_START + posts.size
            else -> POST_START - 1
        }
        list.scrollToItem(index)
        focus.target = when {
            added != null -> "post-${added.id}"
            retry -> "retry"
            footer -> "more"
            else -> "posts"
        }
        focus.firstNew = null
    }
}

@Composable
internal fun EvidenceFocus.anchor(tag: String): Modifier {
    val requester = remember { FocusRequester() }
    if (target == tag) LaunchedEffect(tag) {
        withFrameNanos { }
        requester.requestFocus()
        target = null
    }
    return Modifier.focusRequester(requester).testTag("report-$tag")
}

internal fun LazyListScope.evidenceRows(events: ModerationEvents, report: Report, posts: List<Entry>, focus: EvidenceFocus) {
    items(posts, key = { post -> "post-${post.id}" }) { post ->
        EvidenceRow(events, report, post, focus)
    }
    item("paging") {
        Column(Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp)) {
            val model = events.model
            when {
                model.busy -> Text(stringResource(Res.string.report_loading))
                model.feedback == Feedback.LOAD_FAILED -> {
                    val error = if (model.hasMore) Res.string.report_page_error else Res.string.moderation_load_error
                    Text(
                        stringResource(error), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                    MulberryButton(
                        stringResource(Res.string.common_retry),
                        { events.perform { focus.firstNew = posts.size; onRetry() } },
                        focus.anchor("retry"), priority = ButtonPriority.Text,
                    )
                }
                model.hasMore -> MulberryButton(
                    stringResource(Res.string.reactions_load_more),
                    { events.perform { focus.firstNew = posts.size; onLoadMore() } },
                    focus.anchor("more"), priority = ButtonPriority.Text,
                )
                posts.none { it.id != report.initialPostId } -> {
                    Text(stringResource(if (posts.isEmpty()) Res.string.moderation_no_posts else Res.string.report_no_other))
                }
            }
        }
    }
}

@Composable
private fun EvidenceRow(events: ModerationEvents, report: Report, post: Entry, focus: EvidenceFocus) {
    val checked = post.id in report.postIds
    val expanded = post.id in report.expanded
    val date = post.label.substringBefore('\n', "")
    val summary = post.label.substringAfter('\n')
    var overflow by remember(summary) { mutableStateOf(false) }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            focus.anchor("post-${post.id}").weight(1f).toggleable(checked, events.enabled, Role.Checkbox) {
                if (it != checked) events.perform { onPost(post.id) }
            }.tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            ChoiceMark(ChoiceKind.Checkbox, checked)
            Column(Modifier.weight(1f)) {
                if (post.id == report.initialPostId) {
                    Text(
                        stringResource(Res.string.moderation_initial_post, post.id),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
                    )
                }
                if (date.isNotBlank()) {
                    Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (summary.isNotEmpty()) Text(
                    summary, style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
                )
            }
        }
        if (overflow || expanded) {
            val label = if (expanded) Res.string.report_collapse else Res.string.report_expand
            val description = stringResource(label, date.ifBlank { post.id })
            MulberryButton(
                stringResource(if (expanded) Res.string.report_less else Res.string.report_more),
                { events.perform { onExpandPost(post.id) } },
                Modifier.testTag("report-expand-${post.id}").semantics { contentDescription = description },
                priority = ButtonPriority.Text, enabled = events.enabled,
            )
        }
    }
}

package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.explore.SearchPost
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_back_links
import tackle.shared.compose.generated.resources.discovery_empty
import tackle.shared.compose.generated.resources.discovery_followed_tags
import tackle.shared.compose.generated.resources.discovery_link_error
import tackle.shared.compose.generated.resources.discovery_link_posts
import tackle.shared.compose.generated.resources.discovery_links_disabled
import tackle.shared.compose.generated.resources.discovery_load_error
import tackle.shared.compose.generated.resources.discovery_save_error
import tackle.shared.compose.generated.resources.discovery_tag_error
import tackle.shared.compose.generated.resources.explore_unsupported
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun DiscoveryContent(component: DiscoveryComponent, pages: SaveableStateHolder) {
    val model by component.model.subscribeAsState()
    Column(Modifier.fillMaxSize()) {
        val section = model.section
        if (section is Section.Link) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = component::onCloseLink) { Text(stringResource(Res.string.discovery_back_links)) }
                Text(section.url, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            DiscoveryNavigation(component, model)
        }
        val pageKey = when (section) {
            is Section.Directory -> "directory"
            is Section.Link -> "link"
            else -> section.toString()
        }
        pages.SaveableStateProvider(pageKey) {
            if (section == model.people) {
                key(section) { PeopleList(component, model) }
            } else if (section == Section.Tags) {
                TagList(component, model)
            } else {
                DiscoveryList(component, model, Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
internal fun FollowedTagsContent(component: DiscoveryComponent, onBack: () -> Unit, modifier: Modifier = Modifier) = MulberryTheme {
    val model by component.model.subscribeAsState()
    val back = stringResource(Res.string.status_content_description_back)
    val refresh = stringResource(Res.string.scheduled_refresh)
    TackleScreenLayout(
        modifier = modifier,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = back }) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                Text(
                    stringResource(Res.string.discovery_followed_tags), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(
                    onClick = component::onRefresh, enabled = !model.busy,
                    modifier = Modifier.semantics { contentDescription = refresh },
                ) { AtlasGlyph(AtlasIcon.SCHEDULED_REFRESH) }
            }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            TagList(component, model, Modifier.widthIn(max = 640.dp))
        }
    }
}

@Composable
private fun FeedbackRow(component: DiscoveryComponent, model: Model) {
    Column {
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val message = when (model.feedback) {
            Feedback.LOAD_FAILED -> if (model.section is Section.Tag) {
                Res.string.discovery_tag_error
            } else {
                Res.string.discovery_load_error
            }
            Feedback.SAVE_FAILED -> Res.string.discovery_save_error
            Feedback.PEOPLE_UNAVAILABLE -> Res.string.explore_unsupported
            Feedback.LINK_UNAVAILABLE -> Res.string.discovery_link_error
            null -> return@Column
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(message),
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (model.feedback != Feedback.LINK_UNAVAILABLE) {
                TextButton(onClick = component::onRetry) { Text(stringResource(Res.string.common_retry)) }
            }
        }
    }
}

@Composable
private fun DiscoveryList(component: DiscoveryComponent, model: Model, modifier: Modifier = Modifier) {
    Column(modifier) {
        FeedbackRow(component, model)
        val links = rememberLazyListState()
        val state = if (model.section == Section.Links) links else key(model.section) { rememberLazyListState() }
        val finished = !model.busy && !model.hasMore && model.feedback == null
        val empty = model.accounts.isEmpty() && model.statuses.isEmpty() && model.links.isEmpty()
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            if (empty && finished) item {
                Text(stringResource(Res.string.discovery_empty), modifier = Modifier.padding(vertical = 16.dp))
            }
            items(model.statuses, key = { it.id }) { post ->
                SearchPost(post) { component.onStatusClick(post.id) }
                HorizontalDivider()
            }
            if (model.links.isNotEmpty() && !model.canOpenLink) item {
                Text(stringResource(Res.string.discovery_links_disabled), style = MaterialTheme.typography.bodyMedium)
            }
            items(model.links, key = { it.url }) { link ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (link.title.isNotBlank()) Text(link.title, style = MaterialTheme.typography.titleMedium)
                    SelectionContainer {
                        Text(link.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (model.canOpenLink) {
                        TextButton(onClick = { component.onOpenLink(link.url) }, enabled = !model.busy) {
                            Text(stringResource(Res.string.discovery_link_posts))
                        }
                    }
                }
                HorizontalDivider()
            }
            if (model.hasMore && model.feedback == null) item {
                TextButton(onClick = component::onLoadMore, enabled = !model.busy) {
                    Text(stringResource(Res.string.reactions_load_more))
                }
            }
        }
    }
}

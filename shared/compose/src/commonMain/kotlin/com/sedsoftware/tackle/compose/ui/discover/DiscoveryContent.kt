package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.explore.SearchPost
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.domain.model.HashTag
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_active
import tackle.shared.compose.generated.resources.discovery_back_links
import tackle.shared.compose.generated.resources.discovery_directory
import tackle.shared.compose.generated.resources.discovery_empty
import tackle.shared.compose.generated.resources.discovery_empty_followed
import tackle.shared.compose.generated.resources.discovery_followed_tags
import tackle.shared.compose.generated.resources.discovery_hide
import tackle.shared.compose.generated.resources.discovery_history
import tackle.shared.compose.generated.resources.discovery_link_error
import tackle.shared.compose.generated.resources.discovery_link_posts
import tackle.shared.compose.generated.resources.discovery_links
import tackle.shared.compose.generated.resources.discovery_links_disabled
import tackle.shared.compose.generated.resources.discovery_load_error
import tackle.shared.compose.generated.resources.discovery_local
import tackle.shared.compose.generated.resources.discovery_no_history
import tackle.shared.compose.generated.resources.discovery_recent
import tackle.shared.compose.generated.resources.discovery_save_error
import tackle.shared.compose.generated.resources.discovery_suggestions
import tackle.shared.compose.generated.resources.discovery_tag_error
import tackle.shared.compose.generated.resources.discovery_trending
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.reactions_posts
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.search_hashtags
import tackle.shared.compose.generated.resources.social_follow
import tackle.shared.compose.generated.resources.social_unfollow
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun DiscoveryContent(component: DiscoveryComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            when (val section = model.section) {
                is Section.Link -> {
                    TextButton(onClick = component::onCloseLink) { Text(stringResource(Res.string.discovery_back_links)) }
                    Text(section.url, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                else -> {
                    val title = when (section) {
                        is Section.Directory -> Res.string.discovery_directory
                        Section.Suggestions -> Res.string.discovery_suggestions
                        else -> Res.string.discovery_trending
                    }
                    Text(
                        stringResource(title),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Refresh(component, model)
        }
        DiscoveryList(component, model)
    }
}

@Composable
internal fun FollowedTagsContent(component: DiscoveryComponent, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        modifier = modifier,
        titleResource = Res.string.discovery_followed_tags,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = onBack,
        actions = { Refresh(component, model) },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            DiscoveryList(component, model, Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp))
        }
    }
}

@Composable
internal fun TagHeader(component: DiscoveryComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        FeedbackRow(component, model)
        model.tag?.let { tag ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TagHistory(tag, Modifier.weight(1f))
                if (tag.following) {
                    OutlinedButton(onClick = { component.onSetFollowing(false) }, enabled = !model.busy) {
                        Text(stringResource(Res.string.social_unfollow))
                    }
                } else {
                    Button(onClick = { component.onSetFollowing(true) }, enabled = !model.busy) {
                        Text(stringResource(Res.string.social_follow))
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun Refresh(component: DiscoveryComponent, model: Model) {
    IconButton(onClick = component::onRefresh, enabled = !model.busy) {
        Icon(painterResource(Res.drawable.scheduled_refresh), stringResource(Res.string.scheduled_refresh))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sections(component: DiscoveryComponent, model: Model) {
    Column {
        val directory = model.section as? Section.Directory
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Section.Tags to Res.string.search_hashtags,
                Section.Posts to Res.string.reactions_posts,
                Section.Links to Res.string.discovery_links,
                (directory ?: Section.Directory()) to Res.string.discovery_directory,
                Section.Suggestions to Res.string.discovery_suggestions,
            ).forEach { (section, label) ->
                FilterChip(
                    selected = section == model.section,
                    enabled = !model.busy,
                    onClick = { component.onSection(section) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        if (directory != null) {
            HorizontalDivider()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = directory.local,
                    enabled = !model.busy,
                    onClick = { component.onSection(directory.copy(local = !directory.local)) },
                    label = { Text(stringResource(Res.string.discovery_local)) },
                )
                listOf(true to Res.string.discovery_active, false to Res.string.discovery_recent).forEach { (active, label) ->
                    FilterChip(
                        selected = directory.active == active,
                        enabled = !model.busy,
                        onClick = { component.onSection(directory.copy(active = active)) },
                        label = { Text(stringResource(label)) },
                    )
                }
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
        val empty = model.accounts.isEmpty() && model.statuses.isEmpty() && model.tags.isEmpty() && model.links.isEmpty()
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            if (model.section !is Section.Link && model.section != Section.FollowedTags) {
                item { Sections(component, model) }
            }
            if (empty && finished) item {
                val message = when (model.section) {
                    Section.FollowedTags -> Res.string.discovery_empty_followed
                    else -> Res.string.discovery_empty
                }
                Text(stringResource(message), modifier = Modifier.padding(vertical = 16.dp))
            }
            items(model.tags, key = { it.name }) { tag ->
                Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { component.onTagClick(tag.name) }
                        .heightIn(min = 48.dp).padding(vertical = 10.dp),
                ) {
                    Text("#${tag.name}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    if (tag.history.isNotEmpty()) TagHistory(tag)
                }
                HorizontalDivider()
            }
            items(model.accounts, key = { it.id }) { account ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Identity(
                        account,
                        Modifier.weight(1f).clickable(role = Role.Button) { component.onAccountClick(account.id) }
                            .padding(vertical = 10.dp),
                    )
                    if (model.section == Section.Suggestions) {
                        IconButton(onClick = { component.onDismissSuggestion(account.id) }, enabled = !model.busy) {
                            Icon(Icons.Default.Close, stringResource(Res.string.discovery_hide, account.acct))
                        }
                    }
                }
                HorizontalDivider()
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

@Composable
private fun TagHistory(tag: HashTag, modifier: Modifier = Modifier) {
    val uses = tag.history.mapNotNull { it.uses.toLongOrNull() }
    Text(
        if (uses.isEmpty()) stringResource(Res.string.discovery_no_history)
        else stringResource(Res.string.discovery_history, uses.sum().toString()),
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

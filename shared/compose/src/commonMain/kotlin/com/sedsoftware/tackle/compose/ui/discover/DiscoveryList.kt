package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_back_links
import tackle.shared.compose.generated.resources.discovery_empty
import tackle.shared.compose.generated.resources.discovery_link_error
import tackle.shared.compose.generated.resources.discovery_link_posts
import tackle.shared.compose.generated.resources.discovery_links_disabled
import tackle.shared.compose.generated.resources.discovery_load_error
import tackle.shared.compose.generated.resources.discovery_site_failed
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.scheduled_refresh

private fun position(keys: List<String>) = listSaver<LazyListState, Any>(
    save = {
        val index = it.firstVisibleItemIndex
        listOf(index, it.firstVisibleItemScrollOffset, keys.getOrNull(index).orEmpty())
    },
    restore = {
        val index = keys.indexOf(it[2] as String)
        LazyListState(if (index < 0) it[0] as Int else index, it[1] as Int)
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DiscoveryList(component: DiscoveryComponent, model: Model) {
    val keys = remember(model.links, model.statuses) { model.links.map { it.url } + model.statuses.map { it.id } }
    val state = rememberSaveable(saver = position(keys)) { LazyListState() }
    var originIndex by rememberSaveable { mutableIntStateOf(0) }
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var returning by remember(model.article) { mutableStateOf(origin.takeIf { model.article == null }) }
    val focus = remember { FocusRequester() }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(model.article) {
        val target = returning ?: return@LaunchedEffect
        withFrameNanos { }
        val index = keys.indexOf(target).takeIf { it >= 0 } ?: originIndex
        val nearby = state.layoutInfo.visibleItemsInfo
            .filter { it.key is String }
            .minByOrNull { kotlin.math.abs(it.index - index) }?.key as? String
        if (nearby != null) {
            returning = nearby
            withFrameNanos { }
            if (state.layoutInfo.visibleItemsInfo.any { it.key == nearby }) focus.requestFocus()
            withFrameNanos { }
        }
        origin = null
        returning = null
    }
    val link = model.section as? Section.Link
    Column(Modifier.fillMaxSize().onPreviewKeyEvent {
        if (link != null && it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
            component.onCloseLink()
            true
        } else false
    }) {
        if (link != null) LinkHeader(component, model, link.url, origin == null)
        if (failed) Message(stringResource(Res.string.discovery_site_failed))
        if (model.links.isNotEmpty() && !model.canOpenLink) Message(stringResource(Res.string.discovery_links_disabled))
        val reveal = if (returning == null) LocalBringIntoViewSpec.current else PreserveRowOffset
        CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
            LazyColumn(Modifier.fillMaxSize().testTag("discovery.list"), state = state) {
                itemsIndexed(model.links, key = { _, card -> card.url }) { index, card ->
                    val row = if (returning == card.url) Modifier.focusRequester(focus) else Modifier
                    ArticleCard(card, !model.busy, row.testTag("discovery.article.$index")) {
                        failed = false
                        originIndex = index
                        origin = card.url
                        component.onSelectArticle(card.url)
                    }
                }
                itemsIndexed(model.statuses, key = { _, post -> post.id }) { index, post ->
                    val row = if (returning == post.id) Modifier.focusRequester(focus) else Modifier
                    DiscoveryPost(post, row.testTag("discovery.post.${post.id}")) {
                        originIndex = index
                        origin = post.id
                        if (component.model.value.section == model.section) component.onStatusClick(post.id)
                    }
                    HorizontalDivider()
                }
                item { Footer(component, model) }
            }
        }
    }
    model.article?.let { article ->
        key(article) { ArticleSheet(component, article, model.canOpenLink) { failed = true } }
    }
}

@Composable
private fun LinkHeader(component: DiscoveryComponent, model: Model, url: String, initialFocus: Boolean) {
    val back = stringResource(Res.string.discovery_back_links)
    val refresh = stringResource(Res.string.scheduled_refresh)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (initialFocus) first.requestFocus()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = component::onCloseLink, modifier = Modifier.focusRequester(first).semantics { contentDescription = back }) {
            AtlasGlyph(AtlasIcon.EDITOR_BACK)
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.discovery_link_posts), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!model.linkClosed) {
            IconButton(
                onClick = component::onRefresh, enabled = !model.busy,
                modifier = Modifier.semantics { contentDescription = refresh },
            ) {
                AtlasGlyph(AtlasIcon.SCHEDULED_REFRESH)
            }
        }
    }
}

@Composable
private fun Footer(component: DiscoveryComponent, model: Model) {
    when {
        model.busy -> MulberryLoading(stringResource(Res.string.explore_loading), StatePlacement.Embedded)
        model.linkClosed -> {
            val unsupported = model.feedback == Feedback.LINK_UNSUPPORTED
            Message(stringResource(if (unsupported) Res.string.discovery_links_disabled else Res.string.discovery_link_error))
            MulberryButton(stringResource(Res.string.discovery_back_links), component::onCloseLink, priority = ButtonPriority.Text)
        }
        model.feedback != null -> {
            val retry = MessageAction(stringResource(Res.string.common_retry)) {
                val current = component.model.value
                if (current.feedback == Feedback.LOAD_FAILED && current.failureNumber == model.failureNumber) component.onRetry()
            }
            MulberryPageFailure(stringResource(Res.string.discovery_load_error), retry)
        }
        model.hasMore -> MulberryButton(
            stringResource(Res.string.reactions_load_more), component::onLoadMore, priority = ButtonPriority.Text,
        )
        model.statuses.isEmpty() && model.links.isEmpty() -> Message(stringResource(Res.string.discovery_empty))
    }
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
}

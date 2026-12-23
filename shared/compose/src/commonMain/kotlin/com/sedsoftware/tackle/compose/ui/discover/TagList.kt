package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.discover.discovery.TagWeek
import com.sedsoftware.tackle.discover.discovery.week
import com.sedsoftware.tackle.domain.model.HashTag
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_daily
import tackle.shared.compose.generated.resources.discovery_empty
import tackle.shared.compose.generated.resources.discovery_empty_followed
import tackle.shared.compose.generated.resources.discovery_followed_tags
import tackle.shared.compose.generated.resources.discovery_load_error
import tackle.shared.compose.generated.resources.discovery_period
import tackle.shared.compose.generated.resources.discovery_week
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.explore_tags
import tackle.shared.compose.generated.resources.reactions_load_more

private const val GROUP = 3
private const val PLURAL_CYCLE = 100

private fun Long.grouped() = toString().reversed().chunked(GROUP).joinToString("\u00a0").reversed()

@Composable
internal fun TagWeek.summary(): String {
    // Preserve the EN singular and RU last two digits even for totals beyond Int.MAX_VALUE.
    val quantity = if (total <= Int.MAX_VALUE) total.toInt() else PLURAL_CYCLE + (total % PLURAL_CYCLE).toInt()
    return pluralStringResource(Res.plurals.discovery_week, quantity, total.grouped())
}

private fun position(tags: List<HashTag>) = listSaver<LazyListState, Any>(
    save = {
        val index = it.firstVisibleItemIndex
        listOf(index, it.firstVisibleItemScrollOffset, tags.getOrNull(index)?.name.orEmpty())
    },
    restore = {
        val name = it[2]
        val index = tags.indexOfFirst { tag -> tag.name == name }
        LazyListState(if (index < 0) it[0] as Int else index, it[1] as Int)
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TagList(component: DiscoveryComponent, model: Model, modifier: Modifier = Modifier) {
    val tags = model.tags
    val followed = model.section == Section.FollowedTags
    val weeks = remember(tags) { tags.map { it.week() } }
    val state = rememberSaveable(saver = position(tags)) { LazyListState() }
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var returning by remember { mutableStateOf(origin) }
    val target = returning?.let { tags.returnTarget(it, index) }
    val focus = remember { FocusRequester() }
    val retry = MessageAction(stringResource(Res.string.common_retry), component::onRetry)
    val error = stringResource(Res.string.discovery_load_error)
    val loading = stringResource(Res.string.explore_loading)
    val empty = tags.isEmpty() && !model.busy && model.feedback == null && !model.hasMore
    LaunchedEffect(returning, target, empty) {
        if (returning == null || (target == null && !empty)) return@LaunchedEffect
        withFrameNanos { }
        if (target != null && state.layoutInfo.visibleItemsInfo.none { it.key == target.name }) {
            state.scrollToItem(tags.indexOf(target))
        }
        focus.requestFocus()
        withFrameNanos { }
        origin = null
        returning = null
    }
    if (tags.isEmpty() && !model.hasMore) {
        val title = stringResource(if (followed) Res.string.discovery_followed_tags else Res.string.explore_tags)
        when {
            model.busy -> MulberryLoading(loading, StatePlacement.Embedded)
            model.feedback != null -> MulberryFailure(title, error, retry, StatePlacement.Embedded)
            else -> MulberryEmpty(
                title, stringResource(if (followed) Res.string.discovery_empty_followed else Res.string.discovery_empty),
                StatePlacement.Embedded, headingModifier = Modifier.testTag("tags.empty").focusRequester(focus).focusable(),
            )
        }
        return
    }
    Column(modifier.fillMaxSize()) {
        if (followed && weeks.any { it != null }) {
            Text(
                stringResource(Res.string.discovery_period), Modifier.align(Alignment.End).padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val reveal = if (returning != null) PreserveRowOffset else LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
            LazyColumn(Modifier.fillMaxSize().testTag("tags.list"), state = state) {
                itemsIndexed(tags, key = { _, tag -> tag.name }) { i, tag ->
                    val row = if (returning != null && target == tag) Modifier.focusRequester(focus) else Modifier
                    TagRow(tag.name, weeks[i], followed, row) {
                        origin = tag.name
                        index = i
                        component.onTagClick(tag.name)
                    }
                    HorizontalDivider()
                }
                item {
                    TagFooter(model, loading, error, retry, component::onLoadMore)
                }
            }
        }
    }
}

@Composable
private fun TagRow(name: String, week: TagWeek?, followed: Boolean, modifier: Modifier = Modifier, open: () -> Unit) {
    BoxWithConstraints(
        modifier.fillMaxWidth().testTag("tags.row.$name").clickable(role = Role.Button, onClick = open)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = if (followed) 8.dp else 10.dp),
    ) {
        TagCells(name, week, followed, maxWidth / 2)
    }
}

@Composable
private fun TagCells(name: String, week: TagWeek?, followed: Boolean, maxCountWidth: Dp) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("#$name", style = MaterialTheme.typography.titleMedium)
            if (!followed && week != null) {
                Text(week.summary(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (week != null && followed) {
            val summary = week.summary()
            Text(week.total.grouped(), Modifier.widthIn(max = maxCountWidth).semantics { contentDescription = summary },
                color = colors.onSurfaceVariant)
        } else if (week != null) {
            Trend(week)
        }
    }
}

@Composable
private fun Trend(week: TagWeek) {
    val color = MaterialTheme.colorScheme.primary
    val description = stringResource(Res.string.discovery_daily, week.daily.joinToString())
    Canvas(Modifier.size(60.dp, 28.dp).semantics { contentDescription = description }) {
        val max = week.daily.max().coerceAtLeast(1L)
        val margin = 3.dp.toPx()
        val step = (size.width - margin * 2) / week.daily.lastIndex
        fun point(i: Int) = Offset(
            margin + i * step, size.height - margin - (size.height - margin * 2) * (week.daily[i].toFloat() / max),
        )
        val stroke = 1.8.dp.toPx()
        for (i in 1..week.daily.lastIndex) {
            drawLine(color, point(i - 1), point(i), stroke, StrokeCap.Round)
        }
    }
}

private fun List<HashTag>.returnTarget(name: String, index: Int): HashTag? =
    firstOrNull { it.name == name } ?: getOrNull(index.coerceAtMost(lastIndex))

@Composable
private fun TagFooter(model: Model, loading: String, error: String, retry: MessageAction, load: () -> Unit) {
    when {
        model.busy -> MulberryLoading(loading, StatePlacement.Embedded)
        model.feedback != null -> MulberryPageFailure(error, retry)
        model.hasMore -> MulberryButton(
            stringResource(Res.string.reactions_load_more), load, priority = ButtonPriority.Text,
        )
    }
}

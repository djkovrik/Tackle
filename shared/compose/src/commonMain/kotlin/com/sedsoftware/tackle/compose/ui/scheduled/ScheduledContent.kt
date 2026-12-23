package com.sedsoftware.tackle.compose.ui.scheduled

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.editor.content.offsetLabel
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.utils.DateTimeUtils
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.home_menu_scheduled
import tackle.shared.compose.generated.resources.home_scheduled_posts
import tackle.shared.compose.generated.resources.queue_days
import tackle.shared.compose.generated.resources.queue_loading
import tackle.shared.compose.generated.resources.queue_months
import tackle.shared.compose.generated.resources.queue_more_error
import tackle.shared.compose.generated.resources.queue_retry_hint
import tackle.shared.compose.generated.resources.queue_today
import tackle.shared.compose.generated.resources.queue_tomorrow
import tackle.shared.compose.generated.resources.scheduled_empty
import tackle.shared.compose.generated.resources.scheduled_error
import tackle.shared.compose.generated.resources.scheduled_hint
import tackle.shared.compose.generated.resources.scheduled_local
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

private class PressPosition(var offset: Int? = null)

private data class ReturnRow(val id: String, val offset: Int)

@Composable
internal fun ScheduledContent(
    component: ScheduledComponent,
    modifier: Modifier = Modifier,
    fixedNow: Instant? = null,
    fixedZone: TimeZone? = null,
) {
    val model by component.model.subscribeAsState()
    val details by component.details.subscribeAsState()
    var target by remember(component) { mutableStateOf<ReturnRow?>(null) }
    val shown = remember(component) { mutableStateMapOf<String, ScheduledStatus>() }
    LaunchedEffect(model.items) {
        val current = model.items.associateBy { it.id }
        shown.keys.toList().filter { current[it] != shown[it] }.forEach { shown.remove(it) }
    }
    val active = details.child?.instance
    if (active != null) {
        ScheduledDetailsContent(active, modifier)
        return
    }
    var now by remember { mutableStateOf(fixedNow ?: Clock.System.now()) }
    LaunchedEffect(fixedNow) {
        while (fixedNow == null) {
            delay(1.minutes)
            now = Clock.System.now()
        }
    }
    val zone = fixedZone ?: TimeZone.currentSystemDefault()
    val days = remember(model.items, zone) { model.days(zone) }
    // A single numeric offset cannot describe a schedule spanning a daylight-saving transition.
    val zoneLabel = remember(model.items, zone, now) {
        val offset = zone.offsetLabel(now)
        val varies = model.items.any { post -> post.scheduledInstant?.let { zone.offsetLabel(it) != offset } == true }
        if (varies) zone.id else offset
    }
    MulberryTheme {
        TackleScreenLayout(
            modifier = modifier,
            headerColor = MaterialTheme.colorScheme.secondaryContainer,
            cornerRadius = 8.dp,
            topBar = { QueueHeader(component, model.loading) },
        ) {
            if (days.isEmpty() && !model.hasMore) {
                LaunchedEffect(Unit) { target = null }
                QueueState(component, model)
            } else {
                QueueList(
                    days, now.toLocalDateTime(zone).date, zoneLabel, target,
                    restored = { target = null },
                    open = { id, offset ->
                        target = ReturnRow(id, offset)
                        component.onOpen(id)
                    },
                    shown = shown,
                    footer = { state -> QueueState(component, model, state, days.size + if (days.isEmpty()) 1 else 2) },
                )
            }
        }
    }
}

@Composable
private fun QueueHeader(component: ScheduledComponent, loading: Boolean) {
    val back = stringResource(Res.string.status_content_description_back)
    val refresh = stringResource(Res.string.scheduled_refresh)
    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding()) {
        val stacked = maxWidth < 304.dp * LocalDensity.current.fontScale
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(component::onBack, Modifier.semantics { contentDescription = back }) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                if (!stacked) QueueTitle(Modifier.weight(1f))
                IconButton(component::onRefresh, Modifier.semantics { contentDescription = refresh }, enabled = !loading) {
                    AtlasGlyph(AtlasIcon.SCHEDULED_REFRESH)
                }
            }
            if (stacked) QueueTitle(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        }
    }
}

@Composable
private fun QueueTitle(modifier: Modifier = Modifier) {
    Text(stringResource(Res.string.home_menu_scheduled), modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@OptIn(ExperimentalFoundationApi::class)
private object KeepOffset : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueList(
    days: Map<LocalDate, List<ScheduledStatus>>,
    today: LocalDate,
    offsetLabel: String,
    target: ReturnRow?,
    restored: () -> Unit,
    open: (String, Int) -> Unit,
    shown: SnapshotStateMap<String, ScheduledStatus>,
    footer: @Composable (LazyListState) -> Unit,
) {
    val onRestored by rememberUpdatedState(restored)
    val state = rememberLazyListState()
    val index = remember(days, target) {
        if (target == null) return@remember -1
        // The zone and every day heading occupy their own lazy item.
        var position = 1
        for (posts in days.values) {
            val row = posts.indexOfFirst { it.id == target.id }
            if (row >= 0) return@remember position + 1 + row
            position += posts.size + 1
        }
        -1
    }
    var positioned by remember(target, index) { mutableStateOf(false) }
    if (target != null) {
        LaunchedEffect(target, index) {
            if (index < 0) return@LaunchedEffect onRestored()
            state.scrollToItem(index, -target.offset)
            positioned = true
        }
    }
    // As in reactions, keyboard focus must not scroll a clipped row into full view.
    CompositionLocalProvider(LocalBringIntoViewSpec provides if (positioned) KeepOffset else LocalBringIntoViewSpec.current) {
        LazyColumn(Modifier.fillMaxSize().testTag("queue.list"), state = state) {
            if (days.isNotEmpty()) item(key = "zone") {
                Text(
                    stringResource(Res.string.scheduled_local) + " · " + offsetLabel,
                    Modifier.padding(start = TackleSpacing.screenEdge, top = 14.dp), style = MaterialTheme.typography.bodySmall,
                )
            }
            days.forEach { (date, posts) ->
                item(key = "day:$date") { DayHeading(date, today) }
                items(posts, key = { "post:${it.id}" }) { post ->
                    val focus = remember { FocusRequester() }
                    if (positioned && target?.id == post.id) {
                        LaunchedEffect(target, index) {
                            if (focus.requestFocus(FocusDirection.Enter)) {
                                withFrameNanos { }
                                state.scrollToItem(index, -target.offset)
                                onRestored()
                            }
                        }
                    }
                    val press = remember { PressPosition() }
                    fun offset() = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "post:${post.id}" }?.offset
                    QueueRow(
                        post, shown[post.id] == post, modifier = Modifier.focusRequester(focus).pointerInput(post.id) {
                            // Desktop focus may scroll a clipped row between pointer down and click.
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                press.offset = offset()
                                while (awaitPointerEvent(PointerEventPass.Final).changes.any { it.pressed }) {
                                    // Keep the original viewport until release or cancellation.
                                }
                                press.offset = null
                            }
                        },
                        toggle = { if (shown[post.id] == post) shown.remove(post.id) else shown[post.id] = post },
                    ) {
                        open(post.id, press.offset ?: offset() ?: 0)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            item(key = "footer") { footer(state) }
        }
    }
}

@Composable
private fun DayHeading(date: LocalDate, today: LocalDate) {
    val day = when (today.daysUntil(date)) {
        0 -> stringResource(Res.string.queue_today)
        1 -> stringResource(Res.string.queue_tomorrow)
        else -> stringResource(Res.string.queue_days).split(" ")[date.dayOfWeek.ordinal]
    }
    val month = stringResource(Res.string.queue_months).split(" ")[date.month.ordinal]
    val year = if (date.year != today.year) " ${date.year}" else ""
    Text(
        "$day · ${date.dayOfMonth} $month$year",
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun QueueState(
    component: ScheduledComponent,
    model: ScheduledComponent.Model,
    state: LazyListState? = null,
    decorations: Int = 0,
) {
    val empty = model.items.isEmpty()
    val retry = MessageAction(stringResource(Res.string.common_retry), component::onRetry)
    when {
        model.failed && empty && !model.hasMore -> MulberryFailure(
            stringResource(Res.string.scheduled_error), stringResource(Res.string.queue_retry_hint), retry, StatePlacement.Screen,
        )
        model.failed -> MulberryPageFailure(
            stringResource(if (model.hasMore) Res.string.queue_more_error else Res.string.scheduled_error), retry,
        )
        model.loading -> MulberryLoading(
            stringResource(Res.string.queue_loading), if (empty && !model.hasMore) StatePlacement.Screen else StatePlacement.Embedded,
        )
        model.hasMore -> LaunchedEffect(model.pageRevision) {
            // LazyColumn can reuse or precompose a footer that is not actually in view.
            if (state != null) {
                val expectedRows = model.items.size
                snapshotFlow {
                    val layout = state.layoutInfo
                    layout.totalItemsCount == expectedRows + decorations && layout.visibleItemsInfo.any { it.key == "footer" }
                }.first { it }
                component.onLoadMore()
            }
        }
        empty -> MulberryEmpty(
            stringResource(Res.string.scheduled_empty), stringResource(Res.string.scheduled_hint),
            StatePlacement.Screen, icon = AtlasIcon.EDITOR_SCHEDULED,
        )
    }
}

@Composable
internal fun ScheduledRow(post: ScheduledStatus, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(Res.drawable.home_scheduled_posts),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                DateTimeUtils.prettify(post.scheduledAt),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val summary = post.params.spoilerText.ifBlank { post.params.text }
        Text(
            text = summary.ifBlank { stringResource(Res.string.scheduled_media) },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

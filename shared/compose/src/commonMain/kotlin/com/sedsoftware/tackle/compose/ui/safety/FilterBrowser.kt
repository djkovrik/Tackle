package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMenu
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import com.sedsoftware.tackle.utils.DateTimeUtils
import kotlin.math.abs
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.filters_change_failed
import tackle.shared.compose.generated.resources.filters_delete_all
import tackle.shared.compose.generated.resources.filters_edit
import tackle.shared.compose.generated.resources.filters_empty
import tackle.shared.compose.generated.resources.filters_expired
import tackle.shared.compose.generated.resources.filters_failed
import tackle.shared.compose.generated.resources.filters_loading
import tackle.shared.compose.generated.resources.filters_menu
import tackle.shared.compose.generated.resources.filters_never
import tackle.shared.compose.generated.resources.filters_new
import tackle.shared.compose.generated.resources.filters_no_rules
import tackle.shared.compose.generated.resources.filters_open_failed
import tackle.shared.compose.generated.resources.filters_session
import tackle.shared.compose.generated.resources.filters_title
import tackle.shared.compose.generated.resources.filters_unsupported
import tackle.shared.compose.generated.resources.filters_until
import tackle.shared.compose.generated.resources.status_content_description_back

internal class FilterBrowserState(val catalog: LazyListState, val rules: FilterRules, val origin: MutableState<FilterOrigin?>)

internal data class FilterOrigin(val id: String?, val index: Int, val anchor: String?, val first: Int, val offset: Int)

@Composable
internal fun rememberFilterBrowser(component: FiltersComponent, model: Model): FilterBrowserState {
    val catalog = rememberLazyListState()
    val origin = remember(component, model.expiredSession) { mutableStateOf<FilterOrigin?>(null) }
    val rules = remember(component, model.selectedId) { FilterRules(model.selected) }
    return remember(catalog, rules, origin) { FilterBrowserState(catalog, rules, origin) }
}

// Callbacks retained by a popup or accessibility client belong to just this rendering.
internal class FilterActions(private val component: FiltersComponent, val model: Model, private val rules: FilterRules) {
    private val posts = rules.posts
    var mounted = true

    fun perform(action: FiltersComponent.() -> Unit) {
        if (!mounted || rules.posts != posts || component.model.value !== model) return
        if (model.busy || model.expiredSession) return
        if (model.draft == null && component.canNavigate()) component.action()
    }
}

@Composable
internal fun FilterBrowser(component: FiltersComponent, model: Model, browser: FilterBrowserState, back: () -> Unit) {
    val actions = remember(component, model, browser.rules.posts) { FilterActions(component, model, browser.rules) }
    DisposableEffect(actions) { onDispose { actions.mounted = false } }
    val selected = model.selected
    val navigate: () -> Unit = {
        val current = actions.mounted && component.model.value === model
        if (current && model.draft == null && component.canNavigate()) {
            if (model.atRoot) back() else component.onBack()
        }
    }
    MulberryTheme {
        TackleScreenLayout(
            modifier = Modifier.featureBack(navigate),
            topBar = { FilterHeader(selected, actions, navigate) },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                    val firstLoad = model.busy && model.filters.isEmpty()
                    if (model.draft == null && model.busy && !firstLoad) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.draft == null && model.failed) FilterFailure(actions, browser)
                    when {
                        firstLoad -> MulberryLoading(stringResource(Res.string.filters_loading), StatePlacement.Screen)
                        model.expiredSession -> Text(stringResource(Res.string.filters_session), Modifier.padding(TackleSpacing.screenEdge))
                        model.failed && model.atRoot && model.failedOpenId == null -> Unit
                        selected != null -> Rules(selected, actions, browser.rules)
                        else -> FilterList(browser, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterHeader(filter: Filter?, actions: FilterActions, back: () -> Unit) {
    val label = stringResource(Res.string.status_content_description_back)
    Row(Modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
        val requester = remember { FocusRequester() }
        IconButton(
            back, Modifier.focusRequester(requester).focusProperties { canFocus = true }
                .tackleActionSize().semantics { contentDescription = label },
        ) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
        if (filter != null) LaunchedEffect(filter.id) { requester.requestFocus() }
        Text(
            filter?.title ?: stringResource(Res.string.filters_title),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (filter != null && !actions.model.busy && actions.model.draft == null) FilterMenu(filter, actions)
    }
}

@Composable
private fun FilterMenu(filter: Filter, actions: FilterActions) {
    var confirm by remember { mutableStateOf(false) }
    val edit = MenuCommand(stringResource(Res.string.filters_edit), AtlasIcon.EDITOR_EDIT) {
        actions.perform { onEdit(Draft.Group(filter)) }
    }
    val delete = MenuCommand(stringResource(Res.string.common_delete), AtlasIcon.EDITOR_DELETE, destructive = true) {
        actions.perform { confirm = true }
    }
    MulberryMenu(
        stringResource(Res.string.filters_menu), listOf(listOf(edit), listOf(delete)),
        presentation = LocalPostMenuPresentation.current,
    )
    if (confirm) FilterConfirmation(stringResource(Res.string.filters_delete_all, filter.title), Res.string.common_delete) {
        if (it && confirm) actions.perform { onDelete() }
        confirm = false
    }
}

@Composable
private fun FilterFailure(actions: FilterActions, browser: FilterBrowserState) = Column {
    val model = actions.model
    val id = model.failedOpenId
    val message = when {
        !model.atRoot -> stringResource(Res.string.filters_change_failed)
        id == null -> stringResource(Res.string.filters_failed)
        else -> stringResource(Res.string.filters_open_failed, model.filters.first { it.id == id }.title)
    }
    Text(
        message, Modifier.padding(horizontal = TackleSpacing.screenEdge).semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error, maxLines = if (id == null) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
    )
    if (model.atRoot) {
        val retry = remember { FocusRequester() }
        MulberryButton(
            text = stringResource(Res.string.common_retry),
            onClick = {
                actions.perform {
                    if (id == null) {
                        browser.origin.value = FilterOrigin(null, -1, null, 0, 0)
                        onReload()
                    } else onOpen(id)
                }
            },
            modifier = Modifier.focusRequester(retry).testTag("filters.retry"),
            priority = ButtonPriority.Text,
        )
        LaunchedEffect(actions) { retry.requestFocus() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilterList(browser: FilterBrowserState, actions: FilterActions) {
    val model = actions.model
    val state = browser.catalog
    // Only restore when the catalog re-enters composition. A failed read keeps the list mounted.
    var origin by remember { mutableStateOf(browser.origin.value) }
    var restored by remember { mutableStateOf(false) }
    LaunchedEffect(origin) {
        val saved = origin ?: return@LaunchedEffect
        val anchor = model.filters.indexOfFirst { it.id == saved.anchor }.takeIf { it >= 0 }?.plus(1) ?: saved.first
        withFrameNanos { }
        state.scrollToItem(anchor.coerceAtMost(model.filters.size), saved.offset)
        withFrameNanos { }
        restored = true
    }
    // Layout can change between selecting a row and attaching its requester.
    val target by remember(origin, restored) {
        derivedStateOf {
            val saved = origin
            if (!restored || saved == null) return@derivedStateOf -1
            val index = model.filters.indexOfFirst { it.id == saved.id }.takeIf { it >= 0 } ?: saved.index
            state.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.index - (index + 1)) }?.index ?: -1
        }
    }
    @Composable
    fun returnFocus(index: Int): Modifier {
        val saved = origin ?: return Modifier
        if (target != index) return Modifier
        val focus = remember { FocusRequester() }
        LaunchedEffect(saved, index) {
            withFrameNanos { }
            if (target != index || !focus.requestFocus(FocusDirection.Enter)) return@LaunchedEffect
            withFrameNanos { }
            if (browser.origin.value === saved) browser.origin.value = null
            origin = null
        }
        return Modifier.focusRequester(focus)
    }
    val spec = if (origin == null) LocalBringIntoViewSpec.current else PreserveRowOffset
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyColumn(Modifier.fillMaxSize().testTag("filters.catalog"), state) {
            item {
                AddFilterRow(
                    stringResource(Res.string.filters_new),
                    !model.busy && (!model.failed || model.failedOpenId != null),
                    returnFocus(0),
                ) {
                    actions.perform {
                        browser.origin.value = FilterOrigin(null, -1, null, 0, state.firstVisibleItemScrollOffset)
                        onEdit(Draft.Group())
                    }
                }
            }
            if (!model.busy && !model.failed && model.filters.isEmpty()) item {
                Text(stringResource(Res.string.filters_empty), Modifier.padding(TackleSpacing.screenEdge))
            }
            itemsIndexed(model.filters, key = { _, filter -> filter.id }) { index, filter ->
                val modifier = returnFocus(index + 1)
                FilterRow(filter, !model.busy, modifier) {
                    actions.perform {
                        val first = state.firstVisibleItemIndex
                        val anchor = actions.model.filters.getOrNull(first - 1)
                        browser.origin.value = FilterOrigin(filter.id, index, anchor?.id, first, state.firstVisibleItemScrollOffset)
                        onOpen(filter.id)
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = TackleSpacing.screenEdge))
            }
        }
    }
}

@Composable
internal fun AddFilterRow(title: String, enabled: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    Row(
        modifier.fillMaxWidth().focusProperties { canFocus = enabled }
            .clickable(enabled = enabled, role = Role.Button, onClick = click)
            .tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AtlasGlyph(AtlasIcon.EDITOR_ADD, tint = MaterialTheme.colorScheme.primary)
        Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun FilterRow(filter: Filter, enabled: Boolean, modifier: Modifier = Modifier, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().testTag("filters.row.${filter.id}").focusProperties { canFocus = enabled }
            .clickable(enabled = enabled, role = Role.Button, onClick = open)
            .padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(filter.title, style = MaterialTheme.typography.titleMedium)
            val action = stringResource(filter.filterAction.label())
            Text("$action · ${filterExpiry(filter)}", style = MaterialTheme.typography.bodyMedium, color = colors.primary)
            val areas = filter.context.map { stringResource(it.label()) }
            val first = areas.firstOrNull() ?: stringResource(Res.string.filters_unsupported)
            Text(
                if (areas.size > 1) "$first +${areas.lastIndex}" else first,
                Modifier.clearAndSetSemantics { contentDescription = areas.joinToString().ifBlank { first } },
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            if (filter.keywords.isEmpty() && filter.statuses.isEmpty()) {
                Text(stringResource(Res.string.filters_no_rules), style = MaterialTheme.typography.bodySmall)
            }
        }
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(18.dp), colors.onSurfaceVariant)
    }
}

@Composable
internal fun filterExpiry(filter: Filter): String {
    val end = filter.expiresAt ?: return stringResource(Res.string.filters_never)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableStateOf(Clock.System.now()) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) now = Clock.System.now()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return if (end <= now) stringResource(Res.string.filters_expired)
    else stringResource(Res.string.filters_until, DateTimeUtils.prettify(end.toLocalDateTime(TimeZone.currentSystemDefault())))
}

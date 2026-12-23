package com.sedsoftware.tackle.compose.ui.explore

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.discover.DiscoveryContent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchComponent.Model
import com.sedsoftware.tackle.search.SearchType
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_warning_hint
import tackle.shared.compose.generated.resources.explore_search
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.search_back
import tackle.shared.compose.generated.resources.search_query
import tackle.shared.compose.generated.resources.search_submit
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun ExploreTabContent(component: ExploreTabComponent, modifier: Modifier = Modifier) {
    key(component) {
        val search = component.search
        val model by search.model.subscribeAsState()
        val pages = rememberSaveableStateHolder()
        val discovery by component.discovery.model.subscribeAsState()
        val browsing = model.query.isBlank()
        val focus = LocalFocusManager.current
        var editing by rememberSaveable { mutableStateOf(false) }
        val active = !browsing || editing
        fun back() {
            if (editing) {
                focus.clearFocus()
            } else {
                search.onQueryChanged("")
                search.onTypeSelected(SearchType.ALL)
            }
        }
        BackHandler(component.backHandler, active, ::back)
        Box(
            modifier.fillMaxSize().statusBarsPadding().onPreviewKeyEvent {
                if (active && it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                    back()
                    true
                } else false
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            MulberryTheme {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    if (discovery.section !is DiscoveryComponent.Section.Link) {
                        SearchInput(search, model, component.discovery, discovery.busy, editing, { editing = it }, ::back)
                    }
                    if (browsing) {
                        DiscoveryContent(component.discovery, pages)
                    } else {
                        SearchResults(search, model)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInput(
    search: SearchComponent,
    model: Model,
    discovery: DiscoveryComponent,
    busy: Boolean,
    editing: Boolean,
    edit: (Boolean) -> Unit,
    back: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val enabled = model.query.isNotBlank() && !model.loading
    fun submit() {
        if (enabled) {
            focus.clearFocus()
            search.onSubmit()
        }
    }

    val field = remember { FocusRequester() }
    val active = editing || model.query.isNotBlank()
    val wasFocused = remember { editing }
    LaunchedEffect(field) {
        if (wasFocused && model.query.isNotEmpty()) field.requestFocus()
    }
    Row(
        Modifier.padding(start = if (active) 4.dp else 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (active) {
            val label = stringResource(Res.string.search_back)
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = label }) {
                AtlasGlyph(AtlasIcon.EDITOR_BACK)
            }
        }
        MulberrySearchField(
            value = model.query,
            onValueChange = search::onQueryChanged,
            label = stringResource(if (model.query.isBlank()) Res.string.explore_search else Res.string.search_query),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier = Modifier.weight(1f).testTag("explore.query").focusRequester(field).onFocusChanged {
                edit(it.isFocused)
            }.onPreviewKeyEvent {
                if (editing && (it.key == Key.Enter || it.key == Key.NumPadEnter)) {
                    if (it.type == KeyEventType.KeyUp) submit()
                    true
                } else false
            },
        )
        if (!active) {
            val refresh = stringResource(Res.string.scheduled_refresh)
            IconButton(onClick = discovery::onRefresh, enabled = !busy, modifier = Modifier.semantics { contentDescription = refresh }) {
                AtlasGlyph(AtlasIcon.SCHEDULED_REFRESH)
            }
        } else {
            val label = stringResource(Res.string.search_submit)
            IconButton(onClick = ::submit, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
                AtlasGlyph(AtlasIcon.MATERIAL_SEARCH)
            }
        }
    }
}

@Composable
internal fun SearchPost(status: Status, modifier: Modifier = Modifier, open: () -> Unit) {
    val post = status.reblog ?: status
    val filtered = status.activeFilters(FilterContext.PUBLIC).any { it.filter.filterAction != FilterAction.BLUR }
    val label = stringResource(Res.string.thread_open)
    Column(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = label, onClick = open)
            .heightIn(min = 48.dp).padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "@${post.account.acct}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val warning = post.spoilerText.isNotBlank() && !LocalReadingPreferences.current.expandSpoilers
        if (warning && !filtered) {
            Text(
                stringResource(Res.string.editor_warning_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val summary = when {
            filtered -> stringResource(Res.string.quotes_filtered)
            warning -> post.spoilerText
            post.contentAsPlainText.isNotBlank() -> post.contentAsPlainText
            post.mediaAttachments.isNotEmpty() -> stringResource(Res.string.scheduled_media)
            else -> stringResource(Res.string.quotes_open)
        }
        Text(summary, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

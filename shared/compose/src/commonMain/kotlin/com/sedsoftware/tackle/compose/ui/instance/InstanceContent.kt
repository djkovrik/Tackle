package com.sedsoftware.tackle.compose.ui.instance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.readyFade
import com.sedsoftware.tackle.compose.designsystem.inlineReveal
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.instance_browser
import tackle.shared.compose.generated.resources.instance_check_change
import tackle.shared.compose.generated.resources.instance_collapse
import tackle.shared.compose.generated.resources.instance_description
import tackle.shared.compose.generated.resources.instance_documents
import tackle.shared.compose.generated.resources.instance_expand
import tackle.shared.compose.generated.resources.instance_failed
import tackle.shared.compose.generated.resources.instance_hide_rules
import tackle.shared.compose.generated.resources.instance_limited
import tackle.shared.compose.generated.resources.instance_link_failed
import tackle.shared.compose.generated.resources.instance_missing
import tackle.shared.compose.generated.resources.instance_privacy
import tackle.shared.compose.generated.resources.instance_retry_browser
import tackle.shared.compose.generated.resources.instance_rules
import tackle.shared.compose.generated.resources.instance_show_all
import tackle.shared.compose.generated.resources.instance_terms
import tackle.shared.compose.generated.resources.instance_title
import tackle.shared.compose.generated.resources.instance_unauthorized
import tackle.shared.compose.generated.resources.instance_write_failed
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded

private const val VISIBLE_RULES = 3

internal class InstanceVisit {
    var active = true
    var restore: Section? = null
    var notice: String? = null
    val control = Modifier.onFocusChanged {
        if (it.isFocused) {
            restore = null
            notice = null
        }
    }
}

@Composable
internal fun InstanceContent(
    component: InstanceComponent,
    modifier: Modifier = Modifier,
    announcementsInitially: Boolean = false,
    expandedInitially: Set<InstanceDocument> = emptySet(),
) = key(component) {
    val model by component.model.subscribeAsState()
    var announcements by rememberSaveable { mutableStateOf(announcementsInitially) }
    val sections = rememberSaveableStateHolder()
    // Keep live states (including the first visible key) while either list is detached.
    val aboutState = rememberLazyListState()
    val noticeState = rememberLazyListState()
    // Before a refreshed list is measured, resolve its live viewport, including scroll since returning.
    if (announcements) SideEffect { noticeState.restoreAnnouncement(model) }
    var visit by remember { mutableStateOf(InstanceVisit()) }
    val current = visit
    DisposableEffect(current) { onDispose { current.active = false } }
    val title = stringResource(Res.string.instance_title)
    MulberryTheme {
        TackleScreenLayout(
            modifier = modifier.semantics { paneTitle = title }.featureBack(component::onBackClick),
            topBar = {
                InstanceHeader(component, model, announcements, current) {
                    if (current.active && announcements != it) {
                        if (it) noticeState.restoreAnnouncement(model)
                        current.active = false
                        visit = InstanceVisit()
                        announcements = it
                    }
                }
            },
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                sections.SaveableStateProvider(announcements.toString()) {
                    if (announcements) {
                        Announcements(component, model, current, noticeState)
                    } else {
                        Overview(component, model, expandedInitially, current, aboutState)
                    }
                }
            }
        }
    }
}

// Lazy layouts index only nearby keys. A hidden refresh can insert a whole page before this row.
private fun LazyListState.restoreAnnouncement(model: Model) {
    val anchor = layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex } ?: return
    val index = model.announcements.indexOfFirst { it.id == anchor.key }
    if (index >= 0 && index != anchor.index) requestScrollToItem(index, firstVisibleItemScrollOffset)
}

@Composable
private fun Overview(
    component: InstanceComponent,
    model: Model,
    expandedInitially: Set<InstanceDocument>,
    visit: InstanceVisit,
    state: LazyListState,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val info = model.info
    val count = info.rules.size
    // Keep disclosure state outside lazy items, including documents scrolled off screen before a tab change.
    val expanded = InstanceDocument.entries.map { document ->
        rememberSaveable { mutableStateOf(document in expandedInitially) }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().testTag("instance-overview-list"),
        contentPadding = PaddingValues(horizontal = TackleSpacing.screenEdge, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("info") {
            Column(
                Modifier.sectionFade(model, Section.INFO, info.domain.isNotBlank() || info.title.isNotBlank()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (info.title.isNotBlank()) {
                    Text(info.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                if (info.domain.isNotBlank()) {
                    Text(info.domain, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                }
                if (info.description.isNotBlank()) Text(info.description, Modifier.padding(top = 8.dp))
                SectionStatus(component, model, Section.INFO, visit)
            }
        }
        if (info.rules.isNotEmpty()) {
            item("rules") {
                Text(
                    stringResource(Res.string.instance_rules),
                    Modifier.padding(top = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(if (showAll) count else minOf(count, VISIBLE_RULES), key = { "rule-$it" }) { index ->
                val rule = info.rules[index]
                Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.defaultMinSize(28.dp, 28.dp).background(MaterialTheme.colorScheme.tabIndicator, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rule.text)
                        if (rule.hint.isNotBlank()) {
                            Text(rule.hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (count > VISIBLE_RULES) item("toggle") {
                MulberryButton(
                    text = if (showAll) {
                        stringResource(Res.string.instance_hide_rules)
                    } else {
                        stringResource(Res.string.instance_show_all, count)
                    },
                    onClick = { showAll = !showAll },
                    modifier = visit.control.testTag("instance-rules-toggle").expansion(showAll),
                    priority = ButtonPriority.Text,
                    trailingIcon = arrow(showAll),
                )
            }
        }
        item("documents") {
            Text(
                stringResource(Res.string.instance_documents),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(Section.entries.filter { it.document != null }, key = { it.name }) { section ->
            val document = requireNotNull(section.document)
            val disclosure = expanded[document.ordinal]
            Document(component, model, section, visit, disclosure.value) { disclosure.value = it }
        }
    }
}

@Composable
private fun Modifier.expansion(expanded: Boolean): Modifier {
    val description = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    return semantics { stateDescription = description }
}

private fun arrow(expanded: Boolean) = if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE

@Composable
private fun Document(
    component: InstanceComponent,
    model: Model,
    section: Section,
    visit: InstanceVisit,
    expanded: Boolean,
    onExpansionChange: (Boolean) -> Unit,
) {
    val document = requireNotNull(section.document)
    val config = model.info.config
    val (label, url) = when (document) {
        InstanceDocument.EXTENDED_DESCRIPTION -> Res.string.instance_description to config.aboutUrl
        InstanceDocument.PRIVACY_POLICY -> Res.string.instance_privacy to config.privacyPolicyUrl
        InstanceDocument.TERMS_OF_SERVICE -> Res.string.instance_terms to config.termsOfServiceUrl
    }
    val content = plainContent(model.documents[document].orEmpty())
    val focus = remember { FocusRequester() }
    val loading = section in model.loading
    LaunchedEffect(visit, loading, model) {
        if (!loading && visit.active && visit.restore == section) {
            visit.restore = null
            if (content.isNotBlank() || section in model.errors || documentHost(url) != null) focus.requestFocus()
        }
    }
    DisposableEffect(visit) { onDispose { if (visit.restore == section) visit.restore = null } }
    var failedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val action = stringResource(if (expanded) Res.string.instance_collapse else Res.string.instance_expand)
    val toggle = if (content.isBlank()) Modifier else Modifier.expansion(expanded).clickable(role = Role.Button, onClickLabel = action) {
        onExpansionChange(!expanded)
    }
    Column(Modifier.focusRequester(focus).sectionFade(model, section, content.isNotBlank())) {
        HorizontalDivider()
        Row(
            visit.control.testTag("instance-document-${document.name}").fillMaxWidth().heightIn(min = 48.dp).then(toggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(label), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            if (content.isNotBlank()) {
                AtlasGlyph(arrow(expanded))
            }
        }
        SectionStatus(component, model, section, visit)
        val host = documentHost(url)
        // The link is interactive. Unmount it immediately when the document is closed.
        AnimatedVisibility(visible = content.isBlank() || expanded, enter = inlineReveal(), exit = ExitTransition.None) {
            Column {
                if (content.isNotBlank()) Text(content, Modifier.padding(bottom = 8.dp))
                if (host != null) BrowserLink(host, failedUrl == url, document, visit) { open ->
                    component.ifCurrent(model) {
                        failedUrl = if (runCatching { open(url) }.isFailure) url else null
                    }
                }
            }
        }
        val loaded = section !in model.errors && section !in model.loading
        if (loaded && host == null && content.isBlank()) {
            Text(
                stringResource(Res.string.instance_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun Modifier.sectionFade(model: Model, section: Section, hasContent: Boolean): Modifier = key(section) {
    readyFade(
        waiting = section in model.loading && !hasContent,
        ready = hasContent && section !in model.errors,
    )
}

@Composable
private fun BrowserLink(
    host: String,
    failed: Boolean,
    document: InstanceDocument,
    visit: InstanceVisit,
    launch: ((String) -> Unit) -> Unit,
) {
    val handler = LocalUriHandler.current
    var mounted by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { mounted = false } }
    Column {
        MulberryButton(
            text = stringResource(if (failed) Res.string.instance_retry_browser else Res.string.instance_browser, host),
            onClick = { if (mounted && visit.active) launch(handler::openUri) },
            modifier = visit.control.testTag("instance-browser-${document.name}"),
            priority = ButtonPriority.Text,
            icon = AtlasIcon.MATERIAL_OPEN_IN_NEW,
        )
        if (failed) Text(
            stringResource(Res.string.instance_link_failed),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun plainContent(html: String): String = remember(html) { instanceText(html) }

@Composable
internal fun SectionStatus(
    component: InstanceComponent,
    model: Model,
    section: Section,
    visit: InstanceVisit = remember { InstanceVisit() },
) {
    val failure = model.errors[section]
    Column {
        if (section in model.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (failure != null) {
            val write = section == Section.ANNOUNCEMENTS && model.failedId != null
            val message = when (failure) {
                Failure.UNAUTHORIZED -> Res.string.instance_unauthorized
                Failure.RATE_LIMITED -> Res.string.instance_limited
                Failure.TEMPORARY -> if (write) Res.string.instance_write_failed else Res.string.instance_failed
            }
            Text(
                stringResource(message),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
            var mounted by remember { mutableStateOf(true) }
            DisposableEffect(Unit) { onDispose { mounted = false } }
            TextButton(
                onClick = {
                    if (mounted && visit.active) component.ifCurrent(model) {
                        visit.restore = section
                        if (write) visit.notice = model.failedId
                        if (write) component.onRetryWriteClick() else component.onRetryClick(section)
                    }
                },
                modifier = visit.control.testTag(if (write) "instance-retry-write" else "instance-retry-${section.name}"),
                enabled = !write || model.busyId == null,
            ) {
                Text(stringResource(if (write) Res.string.instance_check_change else Res.string.common_retry))
            }
        }
    }
}

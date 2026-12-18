package com.sedsoftware.tackle.compose.ui.instance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.instance_about
import tackle.shared.compose.generated.resources.instance_announcements
import tackle.shared.compose.generated.resources.instance_browser
import tackle.shared.compose.generated.resources.instance_collapse
import tackle.shared.compose.generated.resources.instance_description
import tackle.shared.compose.generated.resources.instance_expand
import tackle.shared.compose.generated.resources.instance_failed
import tackle.shared.compose.generated.resources.instance_limited
import tackle.shared.compose.generated.resources.instance_link_failed
import tackle.shared.compose.generated.resources.instance_missing
import tackle.shared.compose.generated.resources.instance_privacy
import tackle.shared.compose.generated.resources.instance_rules
import tackle.shared.compose.generated.resources.instance_terms
import tackle.shared.compose.generated.resources.instance_title
import tackle.shared.compose.generated.resources.instance_unauthorized
import tackle.shared.compose.generated.resources.instance_write_failed
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InstanceContent(component: InstanceComponent, modifier: Modifier = Modifier, announcementsInitially: Boolean = false) {
    val model by component.model.subscribeAsState()
    var announcements by rememberSaveable { mutableStateOf(announcementsInitially) }
    TackleScreenTemplate(
        modifier = modifier,
        titleResource = Res.string.instance_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBackClick,
        actions = {
            TackleAppBarButton(
                iconRes = Res.drawable.scheduled_refresh,
                contentDescriptionRes = Res.string.scheduled_refresh,
                enabled = model.loading.isEmpty() && model.busyId == null,
                onClick = component::refresh,
            )
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !announcements,
                    onClick = { announcements = false },
                    label = { Text(stringResource(Res.string.instance_about)) },
                    modifier = Modifier.testTag("instance-about"),
                )
                FilterChip(
                    selected = announcements,
                    onClick = { announcements = true },
                    label = { Text(stringResource(Res.string.instance_announcements)) },
                    modifier = Modifier.testTag("instance-announcements"),
                )
            }
            HorizontalDivider()
            val sections = rememberSaveableStateHolder()
            sections.SaveableStateProvider(announcements.toString()) {
                if (announcements) Announcements(component, model) else Overview(component, model)
            }
        }
    }
}

@Composable
private fun Overview(component: InstanceComponent, model: Model) {
    val info = model.info
    LazyColumn(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().testTag("instance-overview-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (info.title.isNotBlank()) {
                    Text(info.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                if (info.domain.isNotBlank()) {
                    Text(info.domain, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                }
                if (info.description.isNotBlank()) Text(info.description, Modifier.padding(top = 8.dp))
                SectionStatus(component, model, Section.INFO)
            }
        }
        if (info.rules.isNotEmpty()) {
            item {
                Text(
                    stringResource(Res.string.instance_rules),
                    Modifier.padding(top = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(info.rules.size) { index ->
                val rule = info.rules[index]
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${index + 1}.", color = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rule.text)
                        if (rule.hint.isNotBlank()) {
                            Text(rule.hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        items(Section.entries.filter { it.document != null }, key = { it.name }) { section ->
            Document(component, model, section, requireNotNull(section.document))
        }
    }
}

@Composable
private fun Document(component: InstanceComponent, model: Model, section: Section, document: InstanceDocument) {
    val config = model.info.config
    val (label, url) = when (document) {
        InstanceDocument.EXTENDED_DESCRIPTION -> Res.string.instance_description to config.aboutUrl
        InstanceDocument.PRIVACY_POLICY -> Res.string.instance_privacy to config.privacyPolicyUrl
        InstanceDocument.TERMS_OF_SERVICE -> Res.string.instance_terms to config.termsOfServiceUrl
    }
    val content = plainContent(model.documents[document].orEmpty())
    var expanded by rememberSaveable { mutableStateOf(false) }
    val action = stringResource(if (expanded) Res.string.instance_collapse else Res.string.instance_expand)
    val toggle = if (content.isBlank()) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = action) {
        expanded = !expanded
    }
    Column {
        HorizontalDivider()
        Row(
            Modifier.testTag("instance-document-${document.name}").fillMaxWidth().heightIn(min = 48.dp).then(toggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(label), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            if (content.isNotBlank()) {
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
        }
        SectionStatus(component, model, section)
        val host = documentHost(url)
        if (content.isNotBlank() && expanded) Text(content, Modifier.padding(bottom = 8.dp))
        if (host != null && (content.isBlank() || expanded)) BrowserLink(url, host)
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
private fun BrowserLink(url: String, host: String) {
    val handler = LocalUriHandler.current
    var failed by remember(url) { mutableStateOf(false) }
    Column {
        TextButton(onClick = { failed = runCatching { handler.openUri(url) }.isFailure }) {
            Icon(Icons.Default.OpenInNew, contentDescription = null)
            Text(stringResource(Res.string.instance_browser, host), Modifier.padding(start = 8.dp))
        }
        if (failed) Text(stringResource(Res.string.instance_link_failed), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun plainContent(html: String): String = remember(html) { instanceText(html) }

@Composable
internal fun SectionStatus(component: InstanceComponent, model: Model, section: Section) {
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
            TextButton(
                onClick = { if (write) component.onRetryWriteClick() else component.onRetryClick(section) },
                modifier = Modifier.testTag(if (write) "instance-retry-write" else "instance-retry-${section.name}"),
                enabled = !write || model.busyId == null,
            ) {
                Text(stringResource(Res.string.common_retry))
            }
        }
    }
}

package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.discovery_followed_tags
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun DiscoveryContent(component: DiscoveryComponent, pages: SaveableStateHolder) {
    val model by component.model.subscribeAsState()
    Column(Modifier.fillMaxSize()) {
        val section = model.section
        if (section !is Section.Link) DiscoveryNavigation(component, model)
        if (section == Section.Links) {
            LaunchedEffect(pages) { pages.removeState("link") }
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
                DiscoveryList(component, model)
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

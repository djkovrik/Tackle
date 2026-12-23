package com.sedsoftware.tackle.compose.ui.statuslist

import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.discover.TagHeader
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenDefaults
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.reactions.title
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.statuslist.StatusListComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.home_bookmarks
import tackle.shared.compose.generated.resources.home_favourites
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun StatusWrappedListContent(
    component: StatusListComponent,
    modifier: Modifier = Modifier,
    title: String = "",
    tag: DiscoveryComponent? = null,
) {
    val model: StatusListComponent.Model by component.model.subscribeAsState()

    val hashtag = model.timeline as? Timeline.HashTag
    if (tag != null && hashtag != null) {
        MulberryTheme {
            TackleScreenLayout(
                modifier = modifier,
                topBar = { TagHeader(tag, hashtag.hashtag, component::onBack) },
            ) { StatusListContent(component = component) }
        }
        return
    }

    TackleScreenTemplate(
        titleString = when (val timeline = model.timeline) {
            Timeline.Favourites -> stringResource(Res.string.home_favourites)
            Timeline.Bookmarks -> stringResource(Res.string.home_bookmarks)
            is Timeline.List -> title
            is Timeline.HashTag -> "#${timeline.hashtag}"
            is Timeline.Account -> timeline.tagged?.let { "#$it" } ?: stringResource(timeline.section.title())
            else -> ""
        },
        navigationDescription = stringResource(Res.string.status_content_description_back),
        navigationIcon = Res.drawable.editor_back,
        onNavigationClick = component::onBack,
        colors = TackleScreenDefaults.colors(
            headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier,
    ) {
        StatusListContent(component = component)
    }
}

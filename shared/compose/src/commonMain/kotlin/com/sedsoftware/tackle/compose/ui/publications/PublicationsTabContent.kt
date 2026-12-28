package com.sedsoftware.tackle.compose.ui.publications

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.publications.integration.PublicationsTabComponentPreview
import com.sedsoftware.tackle.publications.model.PublicationsScreenTab
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction.Scope
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
internal fun PublicationsTabContent(
    component: PublicationsTabComponent,
    modifier: Modifier = Modifier,
) {

    val stack by component.childStack.subscribeAsState()
    val activeTab = when (stack.active.instance) {
        is PublicationsTabComponent.Child.AllTimeline -> PublicationsScreenTab.ALL
        is PublicationsTabComponent.Child.LocalTimeline -> PublicationsScreenTab.LOCAL
        is PublicationsTabComponent.Child.RemoteTimeline -> PublicationsScreenTab.REMOTE
    }

    val surface = LocalMulberryScheme.current.surface
    TackleScreenLayout(
        modifier = modifier.consumeWindowInsets(WindowInsets.navigationBars),
        headerColor = surface,
        bodyColor = surface,
        topBar = { MulberryTheme { PublicationsTabs(activeTab, component) } },
    ) {
        ChildrenContent(component)
    }
}

@Composable
private fun ChildrenContent(
    component: PublicationsTabComponent,
    modifier: Modifier = Modifier,
) {
    Children(
        stack = component.childStack,
        animation = stackAnimation(animator = fade()),
        modifier = modifier,
    ) {
        val child = it.instance
        StatusListContent(
            component = child.component,
            onPublicFeedAction = { scope ->
                if (component.childStack.value.active.instance === child) {
                    when (scope) {
                        Scope.ALL -> component.onTrendingPostsClick()
                        Scope.LOCAL -> component.onRemoteTabClick()
                        Scope.REMOTE -> component.onLocalTabClick()
                    }
                }
            },
        )
    }
}

@Preview
@Composable
private fun PublicationsTabContentPreviewLight() {
    TackleScreenPreview {
        PublicationsTabContent(
            component = PublicationsTabComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1"),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2", reblogged = true),
                    StatusPreviewStubs.statusWithPollVotedExpired.copy(id = "3"),
                )
            )
        )
    }
}

@Preview
@Composable
private fun PublicationsTabContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        PublicationsTabContent(
            component = PublicationsTabComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1", favourited = true),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2"),
                    StatusPreviewStubs.statusWithPollNotVoted.copy(id = "3"),
                )
            )
        )
    }
}

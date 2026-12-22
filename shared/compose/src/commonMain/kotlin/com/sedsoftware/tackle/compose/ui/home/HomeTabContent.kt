package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.home_position_error

@Composable
internal fun HomeTabContent(
    component: HomeTabComponent,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val scroll = remember(list, density) { HomeScroll(list, density) }
    val showCreate by remember(scroll) { derivedStateOf { scroll.visible || scroll.atTop } }
    BoxWithConstraints(modifier.consumeWindowInsets(WindowInsets.navigationBars)) {
        val height = maxHeight
        val width = maxWidth
        TackleScreenLayout(
            headerColor = LocalMulberryScheme.current.surface,
            bodyColor = LocalMulberryScheme.current.surface,
            topBar = { MulberryTheme { HomeToolbar(component, width, height) } },
            floatingActionButton = { MulberryTheme { HomeCreateButton(showCreate, component::onNewPostClick) } },
        ) {
            val timeline = component.homeTimeline
            val model by timeline.model.subscribeAsState()
            Column {
                if (model.positionFailed) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(Res.string.home_position_error),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = timeline::onRetryPosition) { Text(stringResource(Res.string.common_retry)) }
                    }
                }
                StatusListContent(
                    component = timeline,
                    onFindPeople = component::onFindPeopleClick,
                    modifier = Modifier.padding(top = 16.dp),
                    lazyListState = list,
                    listModifier = Modifier.nestedScroll(scroll),
                    contentPadding = PaddingValues(bottom = CreateClearance),
                )
            }
        }
    }
}

@Preview
@Composable
private fun HomeTabContentPreviewLight() {
    TackleScreenPreview {
        HomeTabContent(
            component = HomeTabComponentPreview(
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
private fun HomeTabContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        HomeTabContent(
            component = HomeTabComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1", favourited = true),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2"),
                    StatusPreviewStubs.statusWithPollNotVoted.copy(id = "3"),
                )
            )
        )
    }
}

package com.sedsoftware.tackle.compose.custom.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTab
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabFocus
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryTypography
import com.sedsoftware.tackle.main.model.MainScreenTab
import org.jetbrains.compose.resources.stringResource

private val feedLimit = 640.dp
private val railThreshold = 600.dp
private val labelsThreshold = 840.dp

internal val MainScreenTab.atlas: AtlasTab
    get() = when (this) {
        MainScreenTab.HOME -> AtlasTab.HOME
        MainScreenTab.EXPLORE -> AtlasTab.EXPLORE
        MainScreenTab.PUBLICATIONS -> AtlasTab.PUBLICATIONS
        MainScreenTab.NOTIFICATIONS -> AtlasTab.NOTIFICATIONS
        MainScreenTab.PROFILE -> AtlasTab.PROFILE
    }

@Composable
internal fun AdaptiveNavigation(
    activeTab: MainScreenTab,
    onTabClick: (MainScreenTab) -> Unit,
    modifier: Modifier = Modifier,
    bars: WindowInsets = WindowInsets.navigationBars,
    ime: WindowInsets = WindowInsets.ime,
    content: @Composable () -> Unit,
) {
    // Reserve the physical inset here, before Home and Publications consume navigationBars.
    val safeSides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val shellInsets = bars.union(ime).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    BoxWithConstraints(
        modifier.background(LocalMulberryScheme.current.surface)
            .windowInsetsPadding(safeSides.union(shellInsets))
            .fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val rail = maxWidth >= railThreshold
        val bottom = !rail && ime.getBottom(LocalDensity.current) == 0
        val focus = remember { AtlasTabFocus() }
        // Capture the actual focused tab before removal clears focus, never the selection.
        val previous = remember(rail, bottom) { focus.current }
        LaunchedEffect(rail, bottom) {
            if ((rail || bottom) && previous != null) {
                // AtlasTabs subcomposes its targets during the next measure pass.
                withFrameNanos { }
                if (focus.current == null) focus.request(previous)
            }
        }
        val labels = MainScreenTab.entries.map { stringResource(it.atlas.label) }
        val style = mulberryTypography().labelLarge
        val expanded = maxWidth >= labelsThreshold && railLabelsFit(labels, style)
        val railWidth = when {
            expanded -> labelledRailWidth
            rail -> iconRailWidth
            else -> 0.dp
        }
        // Keep the Decompose outlet in a single slot across resizes and IME transitions.
        Row(Modifier.widthIn(max = feedLimit + railWidth).fillMaxSize()) {
            if (rail) {
                MulberryTheme {
                    MainRail(activeTab, onTabClick, labels, style, expanded, focus)
                }
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f).fillMaxSize().testTag("MainFeed")) { content() }
                if (bottom) {
                    BottomNavigationBar(activeTab, onTabClick, focus)
                }
            }
        }
    }
}

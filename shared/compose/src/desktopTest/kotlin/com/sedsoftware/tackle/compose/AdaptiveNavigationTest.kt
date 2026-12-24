@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.compose.custom.navigation.AdaptiveNavigation
import com.sedsoftware.tackle.compose.custom.navigation.railLabelsFit
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryTypography
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentPreview
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentPreview
import com.sedsoftware.tackle.publications.integration.PublicationsTabComponentPreview
import com.sedsoftware.tackle.statuslist.StatusListComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AdaptiveNavigationTest {
    @Test
    fun mountedHomeRetainsInteriorPostAndOffsetThroughEveryBreakpoint() = withLocale(Locale.ENGLISH) {
        val statuses = List(40) { index ->
            val text = "Anchor post $index"
            StatusPreviewStubs.status.copy(id = "$index", content = text, contentAsPlainText = text)
        }
        val preview = HomeTabComponentPreview(statuses)
        val markers = mutableListOf<String>()
        var refreshes = 0
        var disposals = 0
        val home = object : HomeTabComponent by preview {
            override val homeTimeline = object : StatusListComponent by preview.homeTimeline {
                override val model = object : Value<StatusListComponent.Model>() {
                    override val value = preview.homeTimeline.model.value.copy(loadMoreKey = 1L, lastItemId = "39")

                    override fun subscribe(observer: (StatusListComponent.Model) -> Unit): Cancellation {
                        observer(value)
                        return Cancellation { disposals++ }
                    }
                }

                override fun onPositionChanged(statusId: String) {
                    markers.add(statusId)
                }

                override fun onPullToRefresh() {
                    refreshes++
                }

                override fun onLoadMoreRequest() {
                    refreshes++
                }
            }
        }
        val component = MainComponentPreview(MainComponent.Child.HomeTab(home))
        val width = mutableIntStateOf(599)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { MainContent(component, Modifier.size(width.intValue.dp, 600.dp)) }
            }
        }
        onNodeWithTag("MainBottom").assertWidthIsEqualTo(599.dp)
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToIndex(15)
        val anchor = onNodeWithText("Anchor post 15", useUnmergedTree = true)
        val mountedList = list.fetchSemanticsNode().id
        val aligned = anchor.getUnclippedBoundsInRoot().top
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        val scrolled = anchor.getUnclippedBoundsInRoot().top
        assertTrue(scrolled < aligned)
        runOnIdle {
            assertEquals("15", markers.last())
            markers.clear()
        }
        for ((dp, rail, feed) in listOf(Triple(600, 72, 528), Triple(839, 72, 640), Triple(840, 208, 632), Triple(599, 0, 599))) {
            runOnIdle { width.intValue = dp }
            onNodeWithTag("MainFeed").assertWidthIsEqualTo(feed.dp)
            if (rail == 0) {
                onNodeWithTag("MainBottom").assertIsDisplayed()
                onNodeWithTag("MainRail").assertDoesNotExist()
            } else {
                onNodeWithTag("MainRail").assertWidthIsEqualTo(rail.dp)
                onNodeWithTag("MainBottom").assertDoesNotExist()
            }
            onNodeWithContentDescription("Home").assertIsSelected()
            anchor.assertIsDisplayed()
            assertEquals(mountedList, list.fetchSemanticsNode().id)
            onNodeWithText("Anchor post 14", useUnmergedTree = true).assertDoesNotExist()
            assertEquals(scrolled, anchor.getUnclippedBoundsInRoot().top, "Offset after resize to $dp dp")
            mainClock.advanceTimeBy(1000)
            runOnIdle {
                assertEquals(emptyList(), markers, "Markers after resize to $dp dp")
                assertEquals(0, disposals)
                assertEquals(0, refreshes)
            }
        }
        assertEquals(scrolled, anchor.getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(39)
        runOnIdle { assertEquals(1, refreshes) }
    }

    @Test
    fun resizingVideoAboveReadingPositionKeepsNextPostInPlace() = withLocale(Locale.ENGLISH) {
        val clip = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(
            type = MediaAttachmentType.VIDEO,
            previewUrl = "",
        )
        val statuses = List(20) { index ->
            val text = "Anchor post $index"
            StatusPreviewStubs.status.copy(
                id = "$index",
                content = text,
                contentAsPlainText = text,
                mediaAttachments = if (index == 5) listOf(clip) else emptyList(),
            )
        }
        val preview = HomeTabComponentPreview(statuses)
        val markers = mutableListOf<String>()
        val home = object : HomeTabComponent by preview {
            override val homeTimeline = object : StatusListComponent by preview.homeTimeline {
                override fun onPositionChanged(statusId: String) {
                    markers.add(statusId)
                }
            }
        }
        val component = MainComponentPreview(MainComponent.Child.HomeTab(home))
        val width = mutableIntStateOf(599)
        val height = mutableIntStateOf(600)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { MainContent(component, Modifier.size(width.intValue.dp, height.intValue.dp)) }
            }
        }
        val list = onNode(hasScrollToIndexAction())
        val mountedList = list.fetchSemanticsNode().id
        val anchor = onNodeWithText("Anchor post 6", useUnmergedTree = true)
        // The rail shrinks the preceding 16:9 video by 40 dp. A 10 dp tail can disappear entirely.
        for (tail in listOf(100, 10)) {
            list.performScrollToIndex(6)
            val aligned = anchor.getUnclippedBoundsInRoot().top
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -tail.toFloat()) }
            waitForIdle()
            mainClock.advanceTimeBy(1000)
            val target = aligned + tail.dp
            assertEquals(target, anchor.getUnclippedBoundsInRoot().top)
            runOnIdle { markers.clear() }
            for (dp in listOf(600, 599, 839, 840, 839, 599)) {
                runOnIdle { width.intValue = dp }
                waitForIdle()
                mainClock.advanceTimeBy(1000)
                val scenario = "Width $dp dp, previous post visible by $tail dp"
                assertEquals(mountedList, list.fetchSemanticsNode().id)
                assertEquals(target.value, anchor.getUnclippedBoundsInRoot().top.value, 1f, scenario)
                runOnIdle { assertEquals(emptyList(), markers, scenario) }
            }
        }

        // When the bottom bar returns, only the end of the anchored post is clipped.
        runOnIdle {
            width.intValue = 600
            height.intValue = 340
        }
        list.performScrollToIndex(6)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100f) }
        waitForIdle()
        val before = anchor.getUnclippedBoundsInRoot().top
        for (dp in listOf(599, 600)) {
            runOnIdle { width.intValue = dp }
            waitForIdle()
            assertEquals(before.value, anchor.getUnclippedBoundsInRoot().top.value, 1f, "Short window, width $dp")
        }
    }

    @Test
    fun oneLongTranslationChangesTheDecisionAtTheSameScale() = withLocale(Locale.ENGLISH) {
        var shortFits = false
        var longFits = false
        setContent {
            TackleTheme {
                val style = mulberryTypography().labelLarge
                val labels = listOf("Home", "Explore", "Publications", "Notifications", "Profile")
                shortFits = railLabelsFit(labels, style)
                longFits = railLabelsFit(labels.dropLast(1) + "A deliberately long localized profile title", style)
            }
        }
        runOnIdle { assertTrue(shortFits && !longFits) }
    }

    @Test
    fun englishRailMeasuresLabels() = checkLabels(Locale.ENGLISH, "Notifications", 2f)

    @Test
    fun russianRailMeasuresLabels() = checkLabels(Locale.forLanguageTag("ru"), "Уведомления", 1.6f)

    private fun checkLabels(locale: Locale, label: String, large: Float) = withLocale(locale) {
        val scale = mutableFloatStateOf(1f)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale.floatValue)) {
                TackleTheme {
                    AdaptiveNavigation(MainScreenTab.NOTIFICATIONS, {}, Modifier.size(960.dp, 600.dp)) {}
                }
            }
        }
        val translations = if (locale == Locale.ENGLISH) {
            listOf("Home", "Explore", "Publications", label, "Profile")
        } else {
            listOf("Главная", "Обзор", "Публикации", label, "Профиль")
        }
        for (factor in listOf(1f, 1.3f, 1.6f, 2f, 1f)) {
            runOnIdle { scale.floatValue = factor }
            val expected = if (factor >= large) 72 else 208
            onNodeWithTag("MainRail").assertWidthIsEqualTo(expected.dp)
                .assertLeftPositionInRootIsEqualTo(((960 - expected - 640) / 2).dp)
            onNodeWithTag("MainFeed").assertWidthIsEqualTo(640.dp)
            translations.forEach { name ->
                onNodeWithContentDescription(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, name == label))
            }
            onNodeWithContentDescription(label).assertIsSelected().assertHasClickAction().assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
    }

    @Test
    fun keyboardHidesOnlyBottomAndEachActionDispatchesOnce() = withLocale(Locale.ENGLISH) {
        val width = mutableIntStateOf(599)
        val keyboard = mutableIntStateOf(0)
        val selected = mutableStateOf(MainScreenTab.HOME)
        val clicks = mutableListOf<MainScreenTab>()
        setContent {
            TackleTheme {
                AdaptiveNavigation(
                    activeTab = selected.value,
                    onTabClick = {
                        selected.value = it
                        clicks.add(it)
                    },
                    modifier = Modifier.size(width.intValue.dp, 600.dp),
                    bars = WindowInsets(bottom = 24),
                    ime = WindowInsets(bottom = keyboard.intValue),
                ) {}
            }
        }
        onNodeWithContentDescription("Explore").performClick()
        runOnIdle { keyboard.intValue = 200 }
        onNodeWithTag("MainBottom").assertDoesNotExist()
        onNodeWithTag("MainFeed").assertHeightIsEqualTo(400.dp)
        runOnIdle { keyboard.intValue = 0 }
        onNodeWithTag("MainBottom").assertIsDisplayed()
        onNodeWithContentDescription("Explore").assertIsSelected()
        runOnIdle {
            keyboard.intValue = 200
            width.intValue = 600
        }
        onNodeWithContentDescription("Explore").assertIsSelected().requestFocus()
            .performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithContentDescription("Publications").assertIsSelected().assertIsFocused()
        runOnIdle { width.intValue = 840 }
        onNodeWithTag("MainRail").assertWidthIsEqualTo(208.dp)
        onNodeWithContentDescription("Notifications").performClick()
        runOnIdle { keyboard.intValue = 0 }
        onNodeWithTag("MainFeed").assertHeightIsEqualTo(576.dp)
        runOnIdle { width.intValue = 599 }
        onNodeWithContentDescription("Notifications").assertIsSelected()
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithContentDescription("Profile").assertIsSelected()
        onNodeWithContentDescription("Home").performClick()
        onNodeWithContentDescription("Home").assertIsSelected()
        runOnIdle {
            assertEquals(MainScreenTab.entries.drop(1) + MainScreenTab.HOME, clicks)
        }
    }

    @Test
    fun resizeTransfersOnlyNavigationFocusAcrossSafeWidthThreshold() = withLocale(Locale.ENGLISH) {
        val width = mutableIntStateOf(623)
        setContent {
            TackleTheme {
                AdaptiveNavigation(MainScreenTab.HOME, {}, Modifier.size(width.intValue.dp, 600.dp), bars = WindowInsets(left = 24)) {
                    Box(Modifier.size(80.dp).testTag("Search").focusable())
                }
            }
        }
        onNodeWithTag("MainBottom").assertWidthIsEqualTo(599.dp)
        onNodeWithContentDescription("Explore").requestFocus().assertIsFocused()
        runOnIdle { width.intValue = 624 }
        onNodeWithTag("MainRail").assertLeftPositionInRootIsEqualTo(24.dp)
        onAllNodes(isPopup()).assertCountEquals(1)
        onNodeWithContentDescription("Explore").assertIsFocused()
        runOnIdle { width.intValue = 623 }
        onAllNodes(isPopup()).assertCountEquals(0)
        onNodeWithContentDescription("Explore").assertIsFocused()
        onNodeWithTag("Search").requestFocus()
        for (dp in listOf(624, 623)) {
            runOnIdle { width.intValue = dp }
            onNodeWithTag("Search").assertIsFocused()
        }
    }

    @Test
    fun realOutletsFollowTheSameSelectionOnAllWidths() = withLocale(Locale.ENGLISH) {
        val routes = listOf(
            "Home" to MainComponent.Child.HomeTab(HomeTabComponentPreview(emptyList())),
            "Explore" to MainComponent.Child.ExploreTab(ExploreTabComponentPreview()),
            "Publications" to MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview()),
            "Notifications" to MainComponent.Child.NotificationsTab(NotificationsTabComponentPreview()),
            "Profile" to MainComponent.Child.ProfileTab(ProfileTabComponentPreview()),
        )
        val width = mutableIntStateOf(599)
        val route = mutableStateOf(MainComponentPreview(routes.first().second))
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme {
                    key(route.value) {
                        MainContent(route.value, Modifier.size(width.intValue.dp, 600.dp))
                    }
                }
            }
        }
        for ((label, child) in routes) {
            runOnIdle { route.value = MainComponentPreview(child) }
            for (dp in listOf(599, 600, 840, 599)) {
                runOnIdle { width.intValue = dp }
                onNodeWithContentDescription(label).assertIsSelected()
            }
        }
    }

    private fun withLocale(locale: Locale, block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(1024f, 768f), density = Density(1f)) { block() }
        } finally {
            Locale.setDefault(original)
        }
    }
}

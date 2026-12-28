@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.publications.PublicationsTabContent
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.publications.integration.PublicationsTabComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

class PublicationsTabsTest {
    @Test
    fun russianLargeText() = checkTabs(Locale.forLanguageTag("ru"), "Публикации", "Все", "Локальные", "Внешние")

    @Test
    fun englishLargeText() = checkTabs(Locale.ENGLISH, "Publications", "All", "Local", "Remote")

    private fun checkTabs(locale: Locale, title: String, all: String, local: String, remote: String) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(520f, 640f), density = Density(1f, 1.6f)) {
                val component = Tabs()
                val width = mutableStateOf(520.dp)
                val scale = mutableFloatStateOf(1f)
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, scale.floatValue)) {
                        TackleScreenPreview { Box { PublicationsTabContent(component, Modifier.width(width.value)) } }
                    }
                }
                onNodeWithText(title).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                    .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.GetTextLayoutResult))
                onNodeWithText(all).assertIsSelected()
                // No focus movement or scrollTo in this path. Selection itself must reveal the tab.
                runOnIdle { component.onRemoteTabClick() }
                onNodeWithText(remote).assertIsSelected()
                runOnIdle { width.value = 320.dp }
                assertVisibleTab(remote, 320)
                runOnIdle { scale.floatValue = 1.6f }
                assertVisibleTab(remote, 320)
                runOnIdle { width.value = 200.dp }
                assertVisibleTab(remote)
                assertTrue(onNodeWithText(all).getUnclippedBoundsInRoot().left < 0.dp)
                runOnIdle { component.onAllTabClick() }
                assertVisibleTab(all)
                assertTrue(onNodeWithText(remote).getUnclippedBoundsInRoot().right > 200.dp)
                onNodeWithText(all).requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
                assertVisibleTab(local)
                onNodeWithText(local).assertIsFocused().performKeyInput { pressKey(Key.MoveEnd) }
                assertVisibleTab(remote)
                onNodeWithText(remote).assertIsFocused().performKeyInput { pressKey(Key.MoveHome) }
                assertVisibleTab(all)
                onNodeWithText(all).assertIsFocused().performKeyInput { pressKey(Key.Tab) }
                onNodeWithText(local).assertIsFocused().performKeyInput { pressKey(Key.Enter) }
                assertVisibleTab(local)
                onNodeWithText(local).assertIsFocused().performKeyInput {
                    keyDown(Key.ShiftLeft)
                    pressKey(Key.Tab)
                    keyUp(Key.ShiftLeft)
                }
                onNodeWithText(all).assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
                assertVisibleTab(remote)
                onNodeWithText(remote).assertIsFocused()
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun ComposeUiTest.assertVisibleTab(label: String, width: Int = 200) {
        val bounds = onNodeWithText(label).assertIsDisplayed().assertIsSelected().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 0.dp && bounds.right <= width.dp && bounds.top == 0.dp, "$label $bounds")
    }

    private class Tabs : PublicationsTabComponent {
        private val all = PublicationsTabComponentPreview().childStack.value
        private val local = PublicationsTabComponentPreview(local = true).childStack.value
        private val remote = PublicationsTabComponentPreview(local = false).childStack.value
        override val childStack = MutableValue<ChildStack<*, PublicationsTabComponent.Child>>(all)
        override fun onAllTabClick() { childStack.value = all }
        override fun onLocalTabClick() { childStack.value = local }
        override fun onTrendingPostsClick() = Unit
        override fun onRemoteTabClick() { childStack.value = remote }
    }
}

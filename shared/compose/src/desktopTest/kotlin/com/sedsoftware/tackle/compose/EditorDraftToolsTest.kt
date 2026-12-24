@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.Instance
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

class EditorDraftToolsTest : PostCommandsFixture() {
    private lateinit var cache: MutableStateFlow<Instance>

    override fun cachedInstances(instance: Instance): MutableStateFlow<Instance> {
        val polls = Instance.Config.Polls(4, 50, 300, 86400)
        cache = MutableStateFlow(instance.copy(config = instance.config.copy(polls = polls)))
        return cache
    }

    private fun editable(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

    @Test
    fun toolbarAndWindowCloseProtectTheSameDraftWithoutStackingDecisions() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        val selection = TextRange(5, 8)
        field.performTextInput("Тест 123")
        field.performTextInputSelection(selection)
        onNodeWithContentDescription("Close screen").performClick()
        val staleDiscard = onNodeWithTag("edit:discard").action()
        onNodeWithTag("edit:stay").assertIsFocused().key(Key.Enter)
        field.assertIsFocused().assert(editable("Тест 123"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, selection))
        runOnIdle { root.onBack() }
        onNodeWithTag("edit:stay").assertIsFocused()
        runOnIdle { root.windowClose.request { error("Draft discarded without confirmation") } }
        onNodeWithTag("edit:stay").assertDoesNotExist()
        onNodeWithText("Stay").assertIsFocused().performClick()
        field.assert(editable("Тест 123"))
        runOnIdle { root.onBack() }
        runOnIdle { staleDiscard() }
        onNodeWithTag("edit:discard").performClick()
        field.assertDoesNotExist()
        onNodeWithContentDescription("Write a post").assertIsDisplayed()
    }

    @Test
    fun incompletePollWithoutBodySurvivesCancellationInRussian() = mounted(locale = Locale.forLanguageTag("ru"), dark = true) {
        onNodeWithContentDescription("Написать пост").performClick()
        onNodeWithTag("editor:tool:POLL").performClick()
        val first = onNodeWithTag("poll:option:0")
        first.performTextInput("Один")
        onNodeWithContentDescription("Закрыть экран").performClick()
        onNodeWithTag("edit:stay").assertIsFocused().key(Key.Escape)
        first.assertIsFocused().assert(editable("Один"))
        onNodeWithTag("poll:option:1").assert(editable(""))
    }

    @Test
    fun warningCancellationConfirmationAndClearKeepFocusAndPrivacy() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        val tool = onNodeWithTag("editor:tool:WARNING")
        tool.requestFocus().key(Key.Enter)
        val input = onNodeWithTag("warning:input")
        input.performTextInput("Finale")
        tool.performClick()
        val obsolete = onNodeWithTag("warning:disable").action()
        onNodeWithTag("warning:keep").assertIsFocused().key(Key.Escape)
        tool.assertIsFocused()
        input.assert(editable("Finale"))
        tool.performClick()
        runOnIdle { obsolete() }
        onNodeWithTag("warning:disable").performClick()
        input.assertDoesNotExist()
        onNodeWithText("Finale").assertDoesNotExist()
        tool.assertIsFocused().key(Key.Enter)
        input.assert(editable("Finale"))
        onNodeWithTag("warning:clear").assertHeightIsAtLeast(48.dp).performClick()
        input.assertIsFocused().assert(editable(""))
        tool.performClick()
        onNodeWithTag("warning:keep").assertDoesNotExist()
        runOnIdle { root.windowClose.request {} }
        onNodeWithText("Stay").assertDoesNotExist()
    }

    @Test
    fun liveReductionKeepsFourEditableChoicesAndDisablesStaleAdd() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:input").performTextInput("When?")
        val tool = onNodeWithTag("editor:tool:POLL")
        val obsolete = tool.action()
        tool.performClick()
        runOnIdle { obsolete() }
        onNodeWithContentDescription("Attach file").assertIsNotEnabled()
        val add = onNodeWithTag("poll:add")
        val staleAdd = add.action()
        repeat(2) { add.performClick() }
        onNodeWithTag("poll:option:3").assertIsFocused()
        repeat(4) { onNodeWithTag("poll:option:$it").performTextInput("Day $it") }
        onNodeWithText("Publish").assertIsEnabled()
        runOnIdle {
            val config = cache.value.config
            cache.value = cache.value.copy(config = config.copy(polls = config.polls.copy(maxOptions = 3)))
            staleAdd()
        }
        onNodeWithTag("poll:count").assertTextEquals("4 / 3")
        repeat(4) { onNodeWithTag("poll:option:$it").assert(editable("Day $it")) }
        add.assertIsNotEnabled()
        onNodeWithTag("poll:issue").performScrollTo().assertIsDisplayed()
        onNodeWithText("Publish").assertIsNotEnabled()
        tool.performClick()
        onNodeWithText("Publish").assertIsEnabled()
        tool.performClick()
        onNodeWithTag("poll:remove:2").performClick()
        onNodeWithTag("poll:option:2").assertIsFocused().assert(editable("Day 3"))
        onNodeWithText("Publish").assertIsEnabled()
    }

    @Test
    fun narrowSettingsCancelAndRestoreThroughTheRealToolbar() {
        for (ru in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = ru) {
                onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                val warning = onNodeWithTag("editor:tool:WARNING")
                warning.performClick()
                val input = onNodeWithTag("warning:input").performScrollTo().assertHeightIsAtLeast(48.dp)
                val hint = onNodeWithTag("warning:guidance")
                for (whitespace in listOf("", "   ")) {
                    if (whitespace.isNotEmpty()) input.performTextInput(whitespace)
                    val area = input.getUnclippedBoundsInRoot()
                    val guidance = hint.assertIsDisplayed().getUnclippedBoundsInRoot()
                    assertTrue(guidance.top >= area.bottom && guidance.left >= 0.dp && guidance.right <= 320.dp)
                    assertTrue(area.left >= 0.dp && area.right <= 320.dp)
                }
                input.performTextInput("Спойлеры к последней серии")
                hint.assertDoesNotExist()
                warning.performClick()
                onNodeWithTag("warning:keep").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
                onNodeWithTag("warning:clear").performScrollTo().performClick()
                warning.performClick()
                val tool = onNodeWithTag("editor:tool:POLL")
                tool.performClick()
                for (tag in listOf("poll:option:0", "poll:option:1", "poll:add", "poll:summary")) {
                    val control = onNodeWithTag(tag).performScrollTo().assertHeightIsAtLeast(48.dp)
                    val bounds = control.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp && bounds.top >= 0.dp && bounds.bottom <= 640.dp)
                }
                val summary = onNodeWithTag("poll:summary")
                summary.performScrollTo().requestFocus().key(Key.Enter)
                val duration = onNodeWithTag("poll:duration")
                duration.assertIsFocused()
                val multiple = onNodeWithTag("poll:multiple")
                multiple.performScrollTo().performClick().assertIsOn()
                onNodeWithTag("poll:cancel").performScrollTo().performClick()
                summary.assertIsFocused().key(Key.Enter)
                multiple.assertIsOff()
                duration.performScrollTo().performClick()
                onNodeWithTag("poll:duration:ONE_DAY").performScrollTo().performClick()
                for (tag in listOf("poll:multiple", "poll:hidden", "poll:done")) {
                    val control = onNodeWithTag(tag).performScrollTo().assertHeightIsAtLeast(48.dp)
                    val bounds = control.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    control.performClick()
                }
                tool.performClick()
                tool.performClick()
                summary.performScrollTo().performClick()
                multiple.assertIsOn()
                onNodeWithTag("poll:hidden").assertIsOn()
                duration.performClick()
                onNodeWithTag("poll:duration:ONE_DAY").performScrollTo().assertIsSelected()
            }
        }
    }
}

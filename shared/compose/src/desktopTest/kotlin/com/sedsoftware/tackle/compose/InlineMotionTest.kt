@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.preview.readers
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.editor.DraftFocus
import com.sedsoftware.tackle.compose.ui.editor.child.poll.EditorPollContent
import com.sedsoftware.tackle.compose.ui.notifications.AlertRequestsContent
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.integration.EditorPollComponentPreview
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.integration.AlertRequestsComponentPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InlineMotionTest {
    @Test
    fun addedChoiceReceivesFocusBeforeExpansionEnds() = runSkikoComposeUiTest(
        size = Size(440f, 900f), density = Density(1f),
    ) {
        val initial = listOf(PollChoiceOption("1", "Park"), PollChoiceOption("2", "Cafe"))
        val preview = EditorPollComponentPreview(options = initial, insertionAvailable = true)
        val component = object : EditorPollComponent by preview {
            override fun onAddPollOptionClick() {
                val state = model as MutableValue<EditorPollComponent.Model>
                state.value = state.value.copy(options = initial + PollChoiceOption("3", ""), deletionAvailable = true)
            }
        }
        val focus = DraftFocus()
        setContent {
            CompositionLocalProvider(LocalReduceMotion provides false) {
                TackleTheme(systemIsDark = false) {
                    MulberryTheme { EditorPollContent(component, component.model.subscribeAsState().value, focus) }
                }
            }
        }
        val add = onNodeWithTag("poll:add")
        val before = add.getUnclippedBoundsInRoot().top
        mainClock.autoAdvance = false
        add.performClick()
        mainClock.advanceTimeBy(64)
        val middle = add.getUnclippedBoundsInRoot().top
        onNodeWithTag("poll:option:2").assertIsFocused()
        mainClock.advanceTimeBy(210)
        assertTrue(before < middle && middle < add.getUnclippedBoundsInRoot().top)
        onNodeWithTag("poll:option:2").assertIsFocused()
    }

    @Test
    fun panelEntersOnceAndDisappearsImmediatelyOnCancel() = runSkikoComposeUiTest(
        size = Size(440f, 900f), density = Density(1f),
    ) {
        val queue = listOf(AlertRequest("a", readers.first(), 4), AlertRequest("b", readers.last(), 1))
        val component = AlertRequestsComponentPreview(AlertRequestsComponent.Model(items = queue))
        val state = component.model as MutableValue<AlertRequestsComponent.Model>
        setContent {
            CompositionLocalProvider(LocalReduceMotion provides false, LocalInspectionMode provides true) {
                TackleTheme(systemIsDark = false) { AlertRequestsContent(component) {} }
            }
        }
        val cancel = onNodeWithTag("alerts-select-cancel")
        cancel.assertDoesNotExist()
        mainClock.autoAdvance = false
        state.value = state.value.copy(selecting = true, selected = setOf("a"))
        mainClock.advanceTimeBy(48)
        val entering = cancel.getUnclippedBoundsInRoot().top
        mainClock.advanceTimeBy(210)
        val end = cancel.getUnclippedBoundsInRoot()
        assertTrue(entering > end.top)
        state.value = state.value.copy(selected = setOf("a", "b"))
        mainClock.advanceTimeBy(48)
        assertEquals(end, cancel.getUnclippedBoundsInRoot())
        state.value = state.value.copy(selecting = false, selected = emptySet())
        mainClock.advanceTimeByFrame()
        cancel.assertDoesNotExist()
    }
}

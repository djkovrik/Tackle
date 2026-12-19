package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.main.model.StatusAction
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

private const val UPDATED_MINUTES = 4

@OptIn(ExperimentalTestApi::class)
class PostActionsTest {
    @Test
    fun namedActionsDispatchAndUpdateInTheSameRow() = runComposeUiTest {
        val source = StatusPreviewStubs.status.copy(
            createdAtShort = ShortDateUnit.Minutes(3),
            repliesCount = 0,
            reblogged = false,
            favourited = false,
        )
        val preview = StatusComponentPreview(source)
        val row = MutableValue(preview.model.value)
        val actions = mutableListOf<StatusAction>()
        val component = object : StatusComponent by preview {
            override val model = row
            override fun onStatusAction(action: StatusAction) {
                actions.add(action)
            }
        }
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    TackleTheme { StatusContent(component) }
                }
            }
            onNodeWithText("3min", useUnmergedTree = true).assertExists()
            onNodeWithContentDescription("Reply").performClick()
            onNodeWithContentDescription("Boost").performClick()
            onNodeWithContentDescription("Add to favourites").performClick()
            onNodeWithContentDescription("Share").performClick()
            runOnIdle {
                assertEquals(listOf(StatusAction.REPLY, StatusAction.REBLOG, StatusAction.FAVOURITE, StatusAction.SHARE), actions)
                row.value = row.value.copy(
                    status = source.copy(createdAtShort = ShortDateUnit.Minutes(UPDATED_MINUTES), reblogged = true, favourited = true)
                )
            }
            onNodeWithText("${UPDATED_MINUTES}min", useUnmergedTree = true).assertExists()
            onNodeWithContentDescription("Undo boost").assertExists()
            onNodeWithContentDescription("Remove from favourites").assertExists()
            runOnIdle { row.value = row.value.copy(status = source, reblogAvailable = false) }
            onNodeWithContentDescription("Boost").assertIsNotEnabled()
        } finally {
            Locale.setDefault(locale)
        }
    }
}

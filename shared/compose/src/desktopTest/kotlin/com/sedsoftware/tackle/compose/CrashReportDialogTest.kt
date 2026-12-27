package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.preferences.CrashReportDialog
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CrashReportDialogTest {

    @Test
    fun focusAndDismissalNeverApproveSending() = runComposeUiTest {
        val decisions = mutableListOf<String>()
        setContent {
            TackleTheme { CrashReportDialog({ decisions.add("delete") }, { decisions.add("send") }) }
        }

        val delete = onNodeWithTag("crash.delete").assertIsFocused()
        assertEquals(emptyList(), decisions)
        delete.performKeyInput { pressKey(Key.Escape) }
        assertEquals(listOf("delete"), decisions)
    }

    @Test
    fun sendRequiresItsOwnButton() = runComposeUiTest {
        val decisions = mutableListOf<String>()
        setContent {
            TackleTheme { CrashReportDialog({ decisions.add("delete") }, { decisions.add("send") }) }
        }

        onNodeWithTag("crash.send").performClick()
        assertEquals(listOf("send"), decisions)
    }
}

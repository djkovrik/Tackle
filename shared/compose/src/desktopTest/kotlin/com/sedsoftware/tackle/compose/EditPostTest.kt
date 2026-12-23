@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

class EditPostTest : PostCommandsFixture() {
    private val writes = mutableListOf<StatusUpdate>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getStatusSource(id: String) = StatusSource(id, "Original text", "")

        override suspend fun updateStatus(id: String, edit: StatusUpdate): Status {
            assertEquals(own.id, id)
            writes += edit
            response.await()
            return rows.single { it.id == id }.copy(
                content = edit.text, contentAsPlainText = edit.text, sensitive = edit.sensitive, spoilerText = edit.spoilerText,
            )
        }
    }

    private fun ComposeUiTest.open(ru: Boolean = false) {
        onAllNodesWithContentDescription(if (ru) "Действия с публикацией" else "Post actions")[0]
            .performScrollTo().performClick()
        onNodeWithText(if (ru) "Редактировать" else "Edit").performClick()
        onNodeWithTag("edit:body").assertTextEquals("Original text")
        onNodeWithTag("edit:save").assertIsNotEnabled()
    }

    @Test
    fun failedSaveRetainsSelectionAndRetryWritesOnceDespiteRepeatedEnter() = mounted { root ->
        open()
        val body = onNodeWithTag("edit:body")
        body.requestFocus().performTextInputSelection(TextRange(3))
        body.performTextInput("!")
        val save = onNodeWithTag("edit:save")
        save.requestFocus().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Enter)
        }
        save.assertIsNotEnabled()
        onNodeWithTag("edit:back").assertIsNotEnabled()
        runOnIdle {
            assertEquals("Ori!ginal text", writes.single().text)
            response.completeExceptionally(IllegalStateException("Offline"))
        }
        body.assertTextEquals("Ori!ginal text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(4)))
        onNodeWithText("Changes could not be saved.", substring = true).assertIsDisplayed()
        runOnIdle { response = CompletableDeferred() }
        val repeatSave = save.assertIsEnabled().action()
        runOnIdle {
            repeatSave()
            repeatSave()
            assertEquals(List(2) { StatusUpdate("Ori!ginal text", "", false, emptyList(), language = "en") }, writes)
            response.complete(Unit)
        }
        onNodeWithTag("edit:body").assertDoesNotExist()
        runOnIdle {
            assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
            val feed = root.timeline().items.value.items
            assertEquals("Ori!ginal text", feed.single { it.id == own.id }.contentAsPlainText)
            assertEquals("Ori!ginal text", feed.single { it.id == boost.id }.reblog?.contentAsPlainText)
        }
    }

    @Test
    fun immutableSummaryAndWarningAreIndependentOfSensitivity() {
        val image = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(description = "Old bridge")
        rows = listOf(own.copy(mediaAttachments = listOf(image)))
        mounted {
            open()
            onNodeWithText("Old bridge", substring = true).assertDoesNotExist()
            onNodeWithTag("edit:summary").requestFocus().key(Key.Enter)
            onNodeWithText("Old bridge", substring = true).assertIsDisplayed()
            onNodeWithTag("edit:save").assertIsNotEnabled()
            onNodeWithTag("edit:add").performClick()
            onNodeWithTag("warning:input").assertIsFocused().performTextInput("Finale")
            onNodeWithTag("edit:sensitive").assertIsOff().performClick()
            onNodeWithTag("warning:clear").performClick()
            onNodeWithTag("edit:body").assertIsFocused().performTextReplacement("")
            onNodeWithTag("edit:sensitive").assertIsOn()
            onNodeWithTag("edit:save").assertIsEnabled().performClick()
            runOnIdle {
                assertEquals(StatusUpdate("", "", true, listOf(image.id), language = "en"), writes.single())
                response.complete(Unit)
            }
        }
    }

    @Test
    fun closedPollAllowsInspectionAndCleanBackWithoutEdits() {
        rows = listOf(own.copy(poll = StatusPreviewStubs.statusWithPollNotVotedExpired.poll))
        mounted {
            open()
            onNodeWithTag("edit:sensitive").assertIsNotEnabled()
            onNodeWithTag("edit:summary").performClick()
            onNodeWithText("Option 2", substring = true).assertIsDisplayed()
            onNodeWithTag("edit:body").requestFocus()
                .performSemanticsAction(SemanticsActions.SetSelection) { it(0, 3, false) }
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(0, 3)))
                .key(Key.Escape)
            onNodeWithTag("edit:stay").assertDoesNotExist()
            onNodeWithTag("edit:body").assertDoesNotExist()
            runOnIdle { assertTrue(writes.isEmpty()) }
        }
    }

    @Test
    fun narrowKeyboardExitGuardsInvalidDraftAndRejectsObsoleteConfirmation() {
        rows = listOf(own)
        for (ru in listOf(false, true)) {
            for (dark in listOf(false, true)) {
                val keyboard = mutableStateOf(false)
                mounted(
                    sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark,
                    wrap = { content -> Box(Modifier.padding(bottom = if (keyboard.value) 224.dp else 0.dp)) { content() } },
                ) { root ->
                    open(ru)
                    runOnIdle { keyboard.value = true }
                    val body = onNodeWithTag("edit:body")
                    body.performTextReplacement("")
                    val save = onNodeWithTag("edit:save")
                    save.assertIsNotEnabled()
                    val text = "я".repeat(501)
                    body.performTextReplacement(text)
                    val bounds = save.assertIsDisplayed().assertIsNotEnabled().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp && bounds.bottom <= 416.dp)
                    body.requestFocus().key(Key.Escape)
                    val stale = onNodeWithTag("edit:discard").action()
                    onNodeWithTag("edit:stay").assertIsFocused().key(Key.Escape)
                    body.assertTextEquals(text)
                    runOnIdle { root.windowClose.request { error("Unsaved edit") } }
                    onNodeWithText(if (ru) "Остаться" else "Stay").assertIsFocused().performClick()
                    body.assertTextEquals(text).performTextReplacement("OK")
                    save.assertIsEnabled()
                    onNodeWithTag("edit:back").performClick()
                    runOnIdle { stale() }
                    onNodeWithTag("edit:discard").performScrollTo().assertIsDisplayed().performClick()
                    body.assertDoesNotExist()
                    runOnIdle { assertTrue(writes.isEmpty()) }
                }
            }
        }
    }
}

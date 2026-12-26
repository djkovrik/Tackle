@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.FinishComposingTextCommand
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.editor.content.CaretPosition
import com.sedsoftware.tackle.compose.ui.editor.content.acceptsHintKeys
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation

class EditorInputToolsTest : PostCommandsFixture() {
    override val mainDispatcher = Dispatchers.Main.immediate
    override val editorEmojis = listOf(
        CustomEmoji("cat", "", "", true, "Pets"),
        CustomEmoji("moon", "", "", true, "Sky"),
    )

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val parent = super.authorizedApi(default)
        return object : AuthorizedApi by parent {
            override suspend fun search(bundle: SearchRequestBundle) = Search(
                accounts = listOf("photo.example", "social.example", "hike.example", "work.example").map { domain ->
                    other.account.copy(username = "mira", acct = "mira@$domain", avatarStatic = "")
                },
                statuses = emptyList(),
                hashtags = listOf(HashTag("горы", "", emptyList(), false, false, true, false)),
            )
        }
    }

    private fun ComposeUiTest.awaitHints() {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("editor:hint:0")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun selection(start: Int, end: Int = start) =
        SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(start, end))

    @Test
    fun desktopNavigationKeepsFocusAndOnlyEnterChangesTheDraft() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        val draft = "🌿 @miles,  "
        field.performTextInput(draft)
        field.performTextInputSelection(TextRange(6))
        awaitHints()
        field.key(Key.DirectionDown)
        onNodeWithTag("editor:hint:1").assertIsSelected()
        field.assertIsFocused().assertTextEquals(draft).assert(selection(6)).key(Key.DirectionUp)
        onNodeWithTag("editor:hint:0").assertIsSelected()
        field.key(Key.Escape)
        onNodeWithTag("editor:hints").assertDoesNotExist()
        field.assertIsFocused().assertTextEquals(draft).assert(selection(6))
        field.key(Key.DirectionLeft)
        field.assert(selection(5)).key(Key.DirectionRight)
        awaitHints()
        field.key(Key.DirectionDown)
        field.key(Key.Enter)
        val body = "🌿 @mira@social.example"
        field.assertIsFocused().assertTextEquals("$body,  ").assert(selection(body.length))
        onNodeWithTag("editor:hints").assertDoesNotExist()
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun composingImeOwnsTheFieldUntilCommitWithUnchangedTextAndCaret() {
        for (mobile in listOf(false, true)) checkComposition(mobile)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun checkComposition(mobile: Boolean) {
        lateinit var ime: PlatformTextInputMethodRequest
        val capture = PlatformTextInputInterceptor { request, _ ->
            ime = request
            awaitCancellation()
        }
        mounted(sheet = mobile, wrap = { InterceptPlatformTextInput(capture, it) }) { root ->
            onNodeWithContentDescription("Write a post").performClick()
            val field = onNodeWithTag("editor:input")
            field.requestFocus()
            val editor = runOnIdle {
                ime.onEditCommand(listOf(SetComposingTextCommand("@mi", 1)))
                (root.childStack.value.active.instance as RootComponent.Child.Editor).component
            }
            waitUntil(timeoutMillis = 5_000) { editor.model.value.suggestions.isNotEmpty() }
            field.assertTextEquals("@mi").assert(selection(3))
            onNodeWithTag("editor:hints").assertDoesNotExist()
            onNodeWithTag("editor:hint:0").assertDoesNotExist()
            runOnIdle {
                assertEquals(TextRange(0, 3), ime.value().composition)
                ime.onEditCommand(listOf(FinishComposingTextCommand()))
            }
            awaitHints()
            field.assertTextEquals("@mi").assert(selection(3))
            if (mobile) onNodeWithTag("editor:hint:0").performClick() else field.key(Key.Enter)
            field.assertTextEquals("@mira@photo.example")
            runOnIdle { assertEquals(null, ime.value().composition) }
        }
    }

    @Test
    fun selectAllShortcutGoesToTheFieldWhileThePopupIsOpen() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        field.performTextInput("@mi")
        awaitHints()
        field.performKeyInput {
            keyDown(Key.CtrlLeft)
            pressKey(Key.A)
            keyUp(Key.CtrlLeft)
        }
        field.assertIsFocused().assertTextEquals("@mi").assert(selection(0, 3))
        onNodeWithTag("editor:hints").assertDoesNotExist()
    }

    @Test
    fun desktopLimitRejectsTheWholeHintAndKeepsTheInsertionPoint() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        val draft = "@mi " + "x".repeat(496)
        field.performTextInput(draft)
        field.performTextInputSelection(TextRange(3))
        awaitHints()
        field.key(Key.Enter)
        field.assertTextEquals(draft).assert(selection(3))
        onNodeWithTag("editor:remaining").assertTextEquals("0")
        field.key(Key.Escape)
        field.assertIsFocused().assertTextEquals(draft)
    }

    @Test
    fun narrowMobileRowsAndStripsReplaceOnlyTheTrigger() {
        for (ru in listOf(false, true)) for (night in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = night) {
                onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                val field = onNodeWithTag("editor:input")
                for ((word, replacement) in listOf("@mi" to "@mira@photo.example", "#го" to "#горы", ":mo" to ":moon:")) {
                    field.performTextReplacement(word)
                    field.performTextInputSelection(TextRange(word.length))
                    awaitHints()
                    val first = onNodeWithTag("editor:hint:0")
                    first.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
                    field.assertTextEquals(replacement).assert(selection(replacement.length))
                }
            }
        }
    }

    @Test
    fun panelRejectsPartialReplacementAtTheLimitAndReturnsToTheSameSelection() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        val text = "a🌿" + "x".repeat(498)
        field.performTextInput(text)
        field.performTextInputSelection(TextRange(1, 3))
        onNodeWithTag("editor:tool:EMOJIS").performClick()
        onNodeWithTag("editor:emoji:cat").performClick()
        onNodeWithTag("editor:remaining").assertTextEquals("0")
        onNodeWithTag("editor:emoji:keyboard").performClick()
        field.assertIsFocused().assertTextEquals(text).assert(selection(1, 3))
    }

    @Test
    fun panelSwitchKeepsCategoryAndSelectionAcrossSearchAndNestedBack() = mounted(sheet = true) { root ->
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        field.performTextInput("a🌿b")
        field.performTextInputSelection(TextRange(1, 3))
        val toggle = onNodeWithTag("editor:tool:EMOJIS")
        toggle.requestFocus().key(Key.Enter)
        onNodeWithTag("editor:emoji:category:Sky").performClick()
        onNodeWithTag("editor:emoji:search").performClick()
        val query = onNodeWithTag("editor:emoji:query")
        query.assertIsFocused().performTextInput(":CAT:")
        onNodeWithTag("editor:emoji:cat").assertIsDisplayed()
        query.key(Key.Escape)
        query.assertDoesNotExist()
        onNodeWithTag("editor:emoji:category:Sky").assertIsSelected()
        runOnIdle { root.onBack() }
        field.assertIsFocused().assertTextEquals("a🌿b").assert(selection(1, 3))
        toggle.performClick()
        onNodeWithTag("editor:emoji:category:Sky").assertIsSelected()
        repeat(2) { onNodeWithTag("editor:emoji:moon").assertHeightIsAtLeast(48.dp).performClick() }
        onNodeWithTag("editor:emoji:keyboard").performClick()
        field.assertIsFocused().assertTextEquals("a:moon::moon:b").assert(selection(13))
    }

    @Test
    fun compositionAndSelectionKeepHardwareKeysAndPopupStaysInsideWindow() {
        val value = TextFieldValue("@mi", TextRange(3), TextRange(1, 3))
        assertFalse(value.acceptsHintKeys())
        assertFalse(value.copy(selection = TextRange(1, 3), composition = null).acceptsHintKeys())
        assertTrue(value.copy(composition = null).acceptsHintKeys())
        val provider = CaretPosition(Rect(200f, 70f, 201f, 90f), 2)
        val anchor = IntRect(100, 400, 320, 500)
        assertEquals(IntOffset(80, 348), provider.calculatePosition(anchor, IntSize(320, 500), LayoutDirection.Ltr, IntSize(240, 120)))
        assertEquals(IntOffset.Zero, provider.calculatePosition(anchor, IntSize(20, 20), LayoutDirection.Rtl, IntSize(240, 120)))
    }
}

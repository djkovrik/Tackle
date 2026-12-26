@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

class EditorAudienceTest : PostCommandsFixture() {
    override val savedPreferences = UserPreferences(visibility = StatusVisibility.PUBLIC)

    @Test
    fun nestedPolicyRestoresFocusAndPreservesQuietDraftAndSelection() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        field.performTextInput("Weekend plans")
        field.performTextInputSelection(TextRange(1, 5))
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(1, 5)))
        val audience = onNodeWithTag("editor:audience")
        audience.performClick()
        onNodeWithTag("editor:visibility:PUBLIC").assertIsFocused().assertIsSelected()
        val quiet = onNodeWithTag("editor:visibility:UNLISTED")
        quiet.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).performClick()
        val policy = onNodeWithTag("editor:policy")
        policy.performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithTag("editor:policy:null").assertIsFocused().assertIsSelected()
        val followers = onNodeWithTag("editor:policy:followers")
        followers.requestFocus().key(Key.Enter)
        val obsolete = onNodeWithTag("editor:policy:public").action()
        followers.assertIsSelected().key(Key.Escape)
        quiet.assertIsSelected()
        policy.assertIsFocused().key(Key.Enter)
        followers.assertIsSelected().assertIsFocused()
        runOnIdle { obsolete() }
        followers.assertIsSelected()
        onNodeWithContentDescription("Back to audience").performClick()
        policy.assertIsFocused().key(Key.Back)
        audience.assertIsFocused()
        onNodeWithText("Quoting · followers").assertIsDisplayed()
        field.assertTextEquals("Weekend plans")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(1, 5)))
        runOnIdle { root.windowClose.request { error("Draft must remain open") } }
        onNodeWithText("Stay").assertIsFocused().performClick()
        field.assertTextEquals("Weekend plans")
    }

    @Test
    fun unsupportedServerOffersNoPolicy() = withSession(version = 6) {
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:audience").performClick()
        onNodeWithTag("editor:visibility:PUBLIC").assertIsSelected()
        onNodeWithTag("editor:policy").assertDoesNotExist()
        onNodeWithContentDescription("Cancel").performClick()
        onNodeWithTag("editor:audience").assertIsFocused()
    }

    @Test
    fun audienceAndRuleFitNarrowEditorAndKeepOverLimitText() {
        for (ru in listOf(true, false)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = ru) {
                onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                val draft = "я".repeat(501)
                val field = onNodeWithTag("editor:input")
                field.performTextInput(draft)
                onNodeWithTag("editor:audience").performClick()
                for (value in listOf("PRIVATE", "DIRECT", "UNLISTED", "PUBLIC")) {
                    val item = onNodeWithTag("editor:visibility:$value")
                    item.performScrollTo().assertHeightIsAtLeast(48.dp).performClick().assertIsSelected()
                    val bounds = item.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    val policy = onNodeWithTag("editor:policy")
                    if (value == "PRIVATE" || value == "DIRECT") {
                        policy.assertDoesNotExist()
                    } else {
                        policy.performScrollTo().performClick()
                        for (rule in listOf("public", "followers", "nobody", "null")) {
                            onNodeWithTag("editor:policy:$rule").performScrollTo().performClick().assertIsSelected()
                        }
                        onNodeWithContentDescription(if (ru) "Отмена" else "Cancel").performClick()
                        item.assertIsSelected()
                    }
                }
                onNodeWithContentDescription(if (ru) "Отмена" else "Cancel").performClick()
                field.assertTextEquals(draft)
                onNodeWithText(if (ru) "Опубликовать" else "Publish").assertIsNotEnabled()
                onNodeWithTag("editor:remaining").assertTextEquals("-1")
            }
        }
    }

    @Test
    fun deniedQuotePermissionOffersNoEditorAction() {
        rows = listOf(other.copy(quoteApproval = QuoteApproval(currentUser = "denied")))
        mounted {
            trigger().performScrollTo().performClick()
            onNodeWithText("Quotes").assertExists()
            onNodeWithText("Quote").assertDoesNotExist()
            onNodeWithText("Request to quote").assertDoesNotExist()
            onNodeWithTag("editor:input").assertDoesNotExist()
        }
    }

    @Test
    fun manualQuoteShowsOnlyAddressAndApprovalAndDisablesMediaPollAndDirect() {
        val address = "alexandra_photography@social.community.photographers.example"
        rows = listOf(other.copy(account = other.account.copy(acct = address), quoteApproval = QuoteApproval(currentUser = "manual")))
        mounted(sheet = true, dark = true) {
            trigger().performScrollTo().performClick()
            onNodeWithText("Request to quote").performScrollTo().performClick()
            onNodeWithText("Another post").assertDoesNotExist()
            val bounds = onNodeWithText("@$address").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
            onNodeWithText("Requires author approval").assertIsDisplayed()
            onNodeWithContentDescription("Attach file").assertIsNotEnabled()
            onNodeWithContentDescription("Poll").assertIsNotEnabled()
            onNodeWithTag("editor:audience").performClick()
            onNodeWithTag("editor:visibility:DIRECT").assertDoesNotExist()
            onNodeWithTag("editor:visibility:PRIVATE").performScrollTo().performClick()
            onNodeWithTag("editor:policy").assertDoesNotExist()
        }
    }
}

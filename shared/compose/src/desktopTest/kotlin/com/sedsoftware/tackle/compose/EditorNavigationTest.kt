@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.api.TackleSettings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.root.RootComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EditorNavigationTest : NavigationTestSession() {
    override fun testSettings(instance: Instance, own: Account): TackleSettings =
        object : TackleSettings by super.testSettings(instance, own) {
            override var domainNormalized = "https://social.example.org:8443"
            override var domainShort = "social.example.org:8443"
        }

    override val credentials = Credentials("1", "test", "mira_photography_and_travel")
    private val submissions = mutableListOf<NewStatusBundle>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun sendStatus(bundle: NewStatusBundle): Status {
            submissions += bundle
            return StatusPreviewStubs.status.copy(id = "83", contentAsPlainText = bundle.status)
        }
    }

    @Test
    fun fullAddressOpensAndDismissesWithoutLosingInput() = withSession {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        field.performTextInput("Morning ride")
        val address = "@mira_photography_and_travel@example.org"
        val author = onNodeWithContentDescription("Author address $address")
        author.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText(address).assertIsDisplayed()
        val close = onNodeWithContentDescription("Close author address")
        close.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        onNodeWithText(address).assertDoesNotExist()
        author.assertIsFocused().performClick()
        close.performClick()
        onNodeWithText(address).assertDoesNotExist()
        field.assertTextEquals("Morning ride")
    }

    @Test
    fun middleInsertionKeepsSelectionAndFullPasteUntilCorrectedThenPublishesExactlyOnce() = withSession {
        onNodeWithContentDescription("Write a post").performClick()
        val field = onNodeWithTag("editor:input")
        val counter = onNodeWithTag("editor:remaining")
        val publish = onNodeWithText("Publish")
        publish.assertIsNotEnabled()
        val body = "a".repeat(449)
        field.performTextInput(body)
        counter.assertTextEquals("51")
        field.performTextInput("🌿")
        counter.assertTextEquals("50")
        val exact = body + "🌿" + "z".repeat(50)
        field.performTextInput("z".repeat(50))
        counter.assertTextEquals("0")
        publish.assertIsEnabled()
        field.performTextInputSelection(TextRange(1))
        field.performTextInput("🌙")
        field.assertTextEquals("a🌙" + exact.drop(1))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(3)))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Remove 1 character"))
        counter.assertTextEquals("-1")
        publish.assertIsNotEnabled()
        val pasted = "Draft line\n".repeat(100) + "🌿"
        field.performTextReplacement(pasted)
        field.assertTextEquals(pasted)
        counter.assertTextEquals("-601")
        publish.assertIsNotEnabled()
        runOnIdle { assertTrue(submissions.isEmpty()) }
        field.performTextReplacement(exact)
        counter.assertTextEquals("0")
        publish.assertIsEnabled().performClick()
        runOnIdle { assertEquals(exact, submissions.single().status) }
    }

    @Test
    fun dirtyInvalidDraftSurvivesStayAndActionRemainsVisibleAboveKeyboard() {
        for (ru in listOf(false, true)) {
            narrowEditor(ru) { root ->
                val publish = onNodeWithText(if (ru) "Опубликовать" else "Publish")
                val field = onNodeWithTag("editor:input")
                val draft = "я".repeat(501)
                field.performTextInput(draft)
                val bounds = publish.assertIsDisplayed().assertIsNotEnabled().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                val counter = onNodeWithTag("editor:remaining").assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(counter.right <= 320.dp && counter.bottom <= 416.dp)
                runOnIdle { root.windowClose.request { error("Invalid drafts require confirmation") } }
                onNodeWithText(if (ru) "Остаться" else "Stay").assertIsFocused().performClick()
                field.assertTextEquals(draft)
                field.performTextReplacement("Hello")
                publish.assertIsDisplayed().assertIsEnabled()
            }
        }
    }

    private fun narrowEditor(ru: Boolean, block: ComposeUiTest.(RootComponent) -> Unit) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            // 640 dp viewport minus a 224 dp software keyboard.
            runSkikoComposeUiTest(size = Size(320f, 416f), density = Density(1f, 1.6f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle).also { lifecycle.resume() } }
                try {
                    val settings = FileKitDialogSettings.createDefault()
                    setContent {
                        CompositionLocalProvider(LocalInspectionMode provides true, LocalFileKitDialogSettings provides settings) {
                            TackleTheme(systemIsDark = ru) { RootContent(root) }
                        }
                    }
                    onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                    block(root)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}

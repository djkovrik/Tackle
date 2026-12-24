@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.root.RootComponent
import kotlinx.coroutines.flow.flowOf
import java.util.Base64
import java.util.Locale
import com.sedsoftware.tackle.root.WindowClose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DirectMessageEditorTest : PostCommandsFixture() {
    private val completion = kotlinx.coroutines.CompletableDeferred<Unit>()
    private val posts = mutableListOf<NewStatusBundle>()

    override fun cachedInstances(instance: Instance) = flowOf(
        instance.copy(
            config = instance.config.copy(
                statuses = Instance.Config.Statuses(maxCharacters = 500, maxMediaAttachments = 4),
                mediaAttachments = Instance.Config.MediaAttachments(imageSizeLimit = 4096, supportedMimeTypes = listOf("image/png")),
            )
        )
    )

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun conversations(maxId: String?) = ConversationPage(emptyList(), null)

        override suspend fun sendStatus(bundle: NewStatusBundle) = own.copy(visibility = bundle.visibility).also { posts += bundle; completion.await() }

        override suspend fun sendFile(
            file: PlatformFileWrapper,
            onUpload: (Float) -> Unit,
            thumbnail: PlatformFileWrapper?,
            description: String?,
            focus: String?,
            onAccepted: (String) -> Unit,
        ) = MediaAttachment("lake", MediaAttachmentType.IMAGE, "", "", "", "@alt", "", null)
    }

    @Test
    fun uploadedMediaCannotReplaceTheLastMentionOrReviveAnEarlierSend() = mounted { root ->
        openHomeSection("Inbox")
        onNodeWithText("No direct messages yet.").assertIsDisplayed()
        onNodeWithContentDescription("New message").performClick()
        onNodeWithTag("editor:audience").assertHasNoClickAction()
        val field = onNodeWithTag("editor:input")
        val body = "See you @jo! @JO@example.org"
        field.performTextInput(body)
        onNodeWithTag("editor:tool:WARNING").performClick()
        onNodeWithTag("warning:input").performTextInput("Spoiler @warning")
        val bytes = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
        val file = PlatformFileWrapper("lake.png", "png", "", "image/png", bytes.size.toLong(), "68 B") { bytes }
        val editor = (root.childStack.value.active.instance as RootComponent.Child.Editor).component
        runOnIdle { editor.attachments.onWrappedFilesSelect(listOf(file)) }
        waitUntil { editor.attachments.model.value.attachments.singleOrNull()?.serverCopy?.id == "lake" }
        val send = onNodeWithContentDescription("Send")
        runOnIdle { root.windowClose.request { error("lost direct message") } }
        onNodeWithText("Your unsent direct message and its attachments will be lost.").assertIsDisplayed()
        onNodeWithText("Stay").assertIsFocused().performClick()
        val stale = send.assertIsEnabled().action()
        onNodeWithText("To · 1").performScrollTo().performClick()
        onNodeWithText("@jo").assertIsDisplayed()
        onNodeWithTag("editor:recipients").performClick()
        onNodeWithText("@jo").assertDoesNotExist()
        onNodeWithText("Everyone you mention will see this message. There’s no end-to-end encryption.").assertIsDisplayed()
        runOnIdle { root.onBack() }
        onNodeWithTag("edit:stay").assertIsFocused().performClick()
        onNodeWithText("Spoiler @warning").performScrollTo().assertIsDisplayed()
        for (part in listOf("https://example.org/#@alex", "@@alex", "@alex@", "name++@example.org", "name!@example.org")) {
            field.performScrollTo().performTextReplacement("@jo private $part")
            send.assertIsNotEnabled()
            runOnIdle { stale() }
        }
        assertTrue(posts.isEmpty())
        field.performScrollTo().performTextReplacement("jo@example.org https://example.org/#@link")
        send.assertIsNotEnabled()
        onNodeWithTag("editor:recipients").assertDoesNotExist()
        runOnIdle { stale() }
        field.performTextReplacement(body)
        runOnIdle { stale() }
        assertTrue(posts.isEmpty())
        send.assertIsEnabled().performClick()
        waitUntil { posts.isNotEmpty() }
        runOnIdle {
            root.onBack()
            assertEquals(editor, (root.childStack.value.active.instance as RootComponent.Child.Editor).component)
            assertEquals(null, editor.discardRequest.value.request)
            repeat(2) { root.windowClose.request { error("pending send") } }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            completion.complete(Unit)
        }
        onNodeWithText("Inbox").assertIsDisplayed()
        runOnIdle { assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value) }
        val post = posts.single()
        assertEquals(body, post.status)
        assertEquals(StatusVisibility.DIRECT, post.visibility)
        assertEquals("Spoiler @warning", post.spoilerText)
        assertEquals(listOf("lake"), post.mediaIds)
    }

    @Test
    fun keyboardRevealsWholeAddressesInBothLanguagesAndThemes() {
        val long = "@alexandra_photography@community.northern-coast.example"
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
                onNodeWithContentDescription(if (ru) "Меню главной ленты" else "Home menu").performClick()
                onNodeWithText(if (ru) "Входящие" else "Inbox").performScrollTo().performClick()
                onNodeWithContentDescription(if (ru) "Новое сообщение" else "New message").performClick()
                onNodeWithTag("editor:input").performScrollTo().performTextInput("@jo $long @Jo!")
                val summary = onNodeWithTag("editor:recipients")
                summary.performScrollTo().assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                val state = if (ru) "Развёрнуто" else "Expanded"
                summary.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))
                val bounds = onNodeWithText(long).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                summary.performScrollTo().requestFocus().key(Key.Enter)
                onNodeWithText(long).assertDoesNotExist()
                onNodeWithText(if (ru) "Кому · 2" else "To · 2").assertIsDisplayed()
                assertTrue(posts.isEmpty())
            }
        }
    }
}

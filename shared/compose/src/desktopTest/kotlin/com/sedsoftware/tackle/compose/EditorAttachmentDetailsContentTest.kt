@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.waitUntilDoesNotExist
import kotlin.test.assertTrue
import javax.imageio.ImageIO
import java.nio.file.Files
import java.awt.image.BufferedImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.test.hasTestTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.media.WithAudioLifecycle
import com.sedsoftware.tackle.compose.ui.editor.child.details.EditorAttachmentDetailsContent
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class EditorAttachmentDetailsContentTest {
    @Test
    fun decodedPixelsDefineTheSelectableFrameWithoutMetadata() {
        for ((width, height) in listOf(400 to 200, 200 to 400)) {
            withPhoto { file ->
                ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", file)
                runSkikoComposeUiTest(size = Size(320f, 720f)) {
                    val details = Details(url = file.toPath().toUri().toString())
                    details.model.value = details.model.value.copy(params = details.model.value.params.copy(width = 0, height = 0, ratio = 1f))
                    setContent { WithAudioLifecycle { TackleTheme { EditorAttachmentDetailsContent(details) } } }
                    waitUntilExactlyOneExists(hasTestTag("details:focus"), 5000)
                    onNodeWithTag("details:focus").performClick()
                    val point = onNodeWithTag("details:point")
                    val bounds = point.fetchSemanticsNode().boundsInRoot
                    assertEquals(width.toFloat() / height, bounds.width / bounds.height, 0.02f)
                    onRoot().performTouchInput {
                        down(if (width > height) bounds.topCenter.copy(y = bounds.top - 4f) else bounds.centerLeft.copy(x = bounds.left - 4f))
                        up()
                    }
                    runOnIdle { assertEquals(0f to 0f, details.model.value.focus) }
                    point.performTouchInput { down(topLeft); up() }
                    runOnIdle { assertEquals(-1f to 1f, details.model.value.focus) }
                    point.performTouchInput { down(bottomRight); up() }
                    runOnIdle {
                        val focus = details.model.value.focus
                        assertTrue(focus.first > 0.97f && focus.second < -0.97f)
                    }
                }
            }
        }
    }

    @Test
    fun nonBlankBrokenPhotoKeepsOnlyDescription() = withPhoto { file ->
        file.writeText("not a PNG")
        runSkikoComposeUiTest {
            val details = Details(url = file.toPath().toUri().toString())
            setContent { WithAudioLifecycle { TackleTheme { EditorAttachmentDetailsContent(details) } } }
            waitUntilDoesNotExist(hasTestTag("details:preview"), 5000)
            onNodeWithTag("details:focus").assertDoesNotExist()
            onNodeWithTag("details:point").assertDoesNotExist()
            onNodeWithTag("details:alt").performTextInput("Still editable")
            onNodeWithTag("details:save").performClick()
            runOnIdle {
                assertEquals(listOf("Still editable"), details.saves)
                assertEquals(0f to 0f, details.model.value.focus)
            }
        }
    }

    private fun withPhoto(block: (java.io.File) -> Unit) {
        val file = Files.createTempFile("editor-focus", ".png").toFile()
        try {
            block(file)
        } finally {
            file.delete()
        }
    }

    @Test
    fun focusAndAltRemainEditableAfterFailureInBothLocales() {
        val previous = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))) {
                Locale.setDefault(locale)
                editAtNarrowWidth()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun editAtNarrowWidth() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f, 1.6f)) {
        val details = Details()
        setContent {
            TackleTheme {
                EditorAttachmentDetailsContent(details) { Box(Modifier.fillMaxSize()) }
            }
        }
        val alt = onNodeWithTag("details:alt")
        val save = onNodeWithTag("details:save")
        save.assertIsNotEnabled()
        alt.performScrollTo().performTextInput("Мост • Bridge")
        onNodeWithTag("details:focus").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        val point = onNodeWithTag("details:point")
        point.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        runOnIdle { assertEquals(0f to 0.02f, details.model.value.focus) }
        point.performTouchInput {
            down(topLeft)
            up()
        }
        runOnIdle { assertEquals(-1f to 1f, details.model.value.focus) }
        onNodeWithTag("details:reset").performScrollTo().performClick()
        runOnIdle { assertEquals(0f to 0f, details.model.value.focus) }
        onNodeWithTag("details:describe").performScrollTo().performClick()
        alt.assertIsFocused()
        save.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        save.assertIsNotEnabled()
        onNodeWithTag("details:back").assertIsNotEnabled()
        alt.assertIsNotEnabled()
        runOnIdle {
            details.model.value = details.model.value.copy(loading = false, saving = false, saveFailed = true)
        }
        onNodeWithTag("details:error").performScrollTo().assertIsDisplayed()
        alt.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Мост • Bridge")))
        save.assertIsEnabled().performClick()
        runOnIdle { assertEquals(listOf("Мост • Bridge", "Мост • Bridge"), details.saves) }
    }

    @Test
    fun replacementLeavesFocusModeAndNeverOffersFocusWithoutAFrame() = runSkikoComposeUiTest {
        val current = mutableStateOf(Details())
        setContent {
            TackleTheme { EditorAttachmentDetailsContent(current.value) { Box(Modifier.fillMaxSize()) } }
        }
        onNodeWithTag("details:focus").performClick()
        onNodeWithTag("details:point").assertIsFocused()
        for (replacement in listOf(Details(MediaAttachmentType.AUDIO), Details(MediaAttachmentType.VIDEO, ""))) {
            runOnIdle { current.value = replacement }
            onNodeWithTag("details:point").assertDoesNotExist()
            onNodeWithTag("details:focus").assertDoesNotExist()
            onNodeWithTag("details:preview").assertDoesNotExist()
            onNodeWithTag("details:alt").performTextInput("Birdsong")
            runOnIdle { assertEquals("Birdsong", replacement.model.value.description) }
        }
    }

    private class Details(type: MediaAttachmentType = MediaAttachmentType.IMAGE, url: String = "local") :
        EditorAttachmentDetailsComponent by EditorAttachmentDetailsComponentPreview() {
        override val model = MutableValue(
            EditorAttachmentDetailsComponentPreview(type = type, url = url, updatingAvailable = false).model.value
        )
        val saves = mutableListOf<String>()

        override fun onAttachmentDescriptionInput(text: String) {
            model.value = model.value.copy(description = text, dataChanged = true)
        }

        override fun onAttachmentFocusInput(x: Float, y: Float) {
            model.value = model.value.copy(focus = x to y, dataChanged = true)
        }

        override fun onUpdateButtonClick() {
            saves += model.value.description
            model.value = model.value.copy(loading = true, saving = true, saveFailed = false)
        }
    }
}

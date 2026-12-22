@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.content.StatusPreviewCard
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatusPreviewCardTest {
    private val host = "trails.example"
    private val path = "/new%20routes/%2F"
    private val card = checkNotNull(StatusPreviewStubs.statusWithPreviewCardLink.card).copy(
        url = "https://Trails.example:8443$path?q=a%26b+c&view=2#map",
        providerName = "provider.example",
        providerUrl = "https://provider.example/other",
        title = "By the lake",
        image = "https://images.example/cover",
        blurhash = "LEHV6nWB2yk8pyo0adR*.7kCMdnj",
    )

    @Test
    fun coverTextPaddingAndEnterOpenOnlyTheOriginalUrl() = render {
        val events = mutableListOf<String>()
        val preview = StatusComponentPreview(StatusPreviewStubs.status.copy(card = card))
        val row = object : StatusComponent by preview {
            override fun onUrlClick(url: String) { events += url }
            override fun onStatusClick(quoted: Boolean) { events += "thread" }
        }
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
            }
        }
        val link = onNodeWithText(host).assertHasClickAction().assertIsDisplayed()
        onNodeWithText(card.providerName, useUnmergedTree = true).assertDoesNotExist()
        link.performTouchInput { click(Offset(48f, center.y)) }
        mainClock.advanceTimeBy(600)
        onNodeWithText(card.title, useUnmergedTree = true).performTouchInput { click() }
        mainClock.advanceTimeBy(600)
        link.performTouchInput { click(Offset(width - 3f, center.y)) }
        mainClock.advanceTimeBy(600)
        link.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(List(4) { card.url }, events) }
    }

    @Test
    fun sensitivePostRestoresTheFullTextWidthWhenMediaIsHiddenAgain() = render {
        val preview = StatusComponentPreview(StatusPreviewStubs.status.copy(card = card, sensitive = true), mediaHiddenOverride = true)
        val row = object : StatusComponent by preview {
            override val model = MutableValue(preview.model.value)
            override fun onMediaHiddenChange(hidden: Boolean) {
                model.value = model.value.copy(mediaHiddenOverride = hidden)
            }
        }
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
            }
        }
        val title = onNodeWithText(card.title, useUnmergedTree = true)
        assertEquals(24.dp, title.assertIsDisplayed().getUnclippedBoundsInRoot().left)
        onNodeWithText("Show media").performTouchInput { click() }
        assertEquals(116.dp, title.assertIsDisplayed().getUnclippedBoundsInRoot().left)
        onNodeWithText("Hide media").performTouchInput { click() }
        assertEquals(24.dp, title.assertIsDisplayed().getUnclippedBoundsInRoot().left)
    }

    @Test
    fun noMediaToggleForBlurhashAloneOrAnInvalidCard() = render {
        val preview = StatusComponentPreview(StatusPreviewStubs.status.copy(sensitive = true), mediaHiddenOverride = true)
        val row = object : StatusComponent by preview {
            override val model = MutableValue(preview.model.value)
        }
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { TackleTheme { StatusContent(row) } }
        }
        for (value in listOf(card.copy(image = ""), card.copy(url = "https://trails.example/<bad>"))) {
            runOnIdle { row.model.value = row.model.value.copy(status = row.model.value.status.copy(card = value)) }
            onNodeWithText("Show media").assertDoesNotExist()
            onNodeWithText("Hide media").assertDoesNotExist()
            if (value.image.isEmpty()) onNodeWithText(card.title).assertIsDisplayed() else onNodeWithText(card.title).assertDoesNotExist()
        }
    }

    @Test
    fun hiddenAndMissingCoversNeverComposeAnImageOrReserveItsSpace() = render {
        val requests = mutableListOf<String>()
        val show = mutableStateOf(false)
        val preview = mutableStateOf(card)
        setContent {
            TackleTheme {
                MulberryTheme {
                    StatusPreviewCard(preview.value, {}, Modifier.width(288.dp), show.value) { model, modifier ->
                        SideEffect { requests += model.image }
                        Box(modifier.testTag("cover"))
                    }
                }
            }
        }
        val title = onNodeWithText(card.title, useUnmergedTree = true)
        val image = onNodeWithTag("cover", useUnmergedTree = true)
        image.assertDoesNotExist()
        val full = title.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(8.dp, full.left)
        runOnIdle {
            assertTrue(requests.isEmpty())
            show.value = true
        }
        val bounds = image.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(80.dp, bounds.right - bounds.left)
        assertEquals(80.dp, bounds.bottom - bounds.top)
        assertEquals(bounds.right + 12.dp, title.getUnclippedBoundsInRoot().left)
        runOnIdle {
            assertEquals(setOf(card.image), requests.toSet())
            requests.clear()
            show.value = false
            preview.value = card.copy(image = "https://images.example/hidden")
        }
        image.assertDoesNotExist()
        assertEquals(full, title.getUnclippedBoundsInRoot())
        runOnIdle {
            preview.value = card.copy(image = "")
            show.value = true
        }
        image.assertDoesNotExist()
        assertEquals(full, title.getUnclippedBoundsInRoot())
        runOnIdle { assertTrue(requests.isEmpty()) }
    }

    @Test
    fun missingMetadataShowsPathAndInvalidDestinationsHaveNoAction() = render {
        val events = mutableListOf<String>()
        val preview = mutableStateOf(card.copy(title = "", authors = emptyList(), description = "", providerName = "", image = ""))
        setContent {
            TackleTheme {
                MulberryTheme { StatusPreviewCard(preview.value, { events += it }, Modifier.width(288.dp)) }
            }
        }
        onNodeWithText(path).assertIsDisplayed().performTouchInput { click() }
        runOnIdle { assertEquals(listOf(card.url), events) }
        val invalidUrls = listOf(
            "", "bad url", "https://", "https://host.example:99999", "javascript:alert(1)",
            "https://[abc]/", "https://host.example/%ZZ", "https://trails.example@other.example",
            "https://trails.example/<bad>", "file:///local", "ftp://trails.example", "https://[::ffff:300.0.0.1]/",
            "https://host.example/path|unsafe", "https://host.example:invalid/",
        )
        for (invalid in invalidUrls) {
            runOnIdle { preview.value = preview.value.copy(url = invalid) }
            onNode(hasClickAction()).assertDoesNotExist()
        }
    }

    @Test
    fun pathAndQueryDelimitersNeverReplaceTheAuthority() = render {
        val urls = listOf(
            "HTTPS://trails.example/@rider",
            "http://trails.example:8080/a?next=@other.example",
            "https://trails.example/?to=https://other.example/@rider#map",
        )
        val preview = mutableStateOf(card.copy(image = ""))
        val events = mutableListOf<String>()
        setContent {
            TackleTheme { MulberryTheme { StatusPreviewCard(preview.value, { events += it }) } }
        }
        for (url in urls) {
            runOnIdle { preview.value = preview.value.copy(url = url) }
            mainClock.advanceTimeBy(1000)
            onNodeWithText(host).assertIsDisplayed().performTouchInput { click() }
        }
        runOnIdle { assertEquals(urls, events) }
    }

    @Test
    fun narrowEnglish() = checkLayout(Locale.ENGLISH, "A long route along the river ")

    @Test
    fun narrowRussian() = checkLayout(Locale.forLanguageTag("ru"), "Длинная прогулка вдоль реки ")

    private fun checkLayout(locale: Locale, title: String) = render(locale) {
        val domain = "a-very-long-hostname.community.example"
        val preview = card.copy(url = "https://$domain/", title = title.repeat(5))
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme {
                    StatusContent(StatusComponentPreview(StatusPreviewStubs.status.copy(card = preview)), Modifier.width(320.dp))
                }
            }
        }
        val link = onNodeWithText(domain).assertIsDisplayed().getUnclippedBoundsInRoot()
        val address = onNodeWithText(domain, useUnmergedTree = true).assertIsDisplayed()
        val headline = onNodeWithText(preview.title, useUnmergedTree = true).assertIsDisplayed()
        val top = address.getUnclippedBoundsInRoot()
        val bottom = headline.getUnclippedBoundsInRoot()
        assertEquals(16.dp, link.left)
        assertEquals(304.dp, link.right)
        assertEquals(link.left + 100.dp, top.left)
        assertTrue(top.top >= link.top && top.right + 20.dp <= link.right - 12.dp)
        assertTrue(bottom.top >= top.bottom && bottom.bottom <= link.bottom && bottom.right <= link.right - 12.dp)
        assertTrue(link.top >= 0.dp && link.bottom <= 1024.dp)
        val hostLayout = address.layoutResult()
        assertTrue(hostLayout.lineCount > 1)
        assertFalse(hostLayout.hasVisualOverflow)
        val titleLayout = headline.layoutResult()
        assertEquals(3, titleLayout.lineCount)
        assertEquals(TextOverflow.Ellipsis, titleLayout.layoutInput.overflow)
        assertTrue(titleLayout.didOverflowHeight)
    }

    private fun SemanticsNodeInteraction.layoutResult(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun render(locale: Locale = Locale.ENGLISH, block: ComposeUiTest.() -> Unit) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(320f, 1024f), density = Density(1f, 1.6f)) { block() }
        } finally {
            Locale.setDefault(previous)
        }
    }
}

@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachmentFocus
import com.sedsoftware.tackle.domain.model.MediaAttachmentInfo
import com.sedsoftware.tackle.domain.model.MediaAttachmentMeta
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.ui.media.ImageViewerContent
import com.sedsoftware.tackle.compose.ui.media.viewerCanvas
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentPreview
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatusPhotosTest {
    private val widths = listOf(320, 360, 412)
    private val photos = (1..7).map {
        MediaAttachment("photo-$it", MediaAttachmentType.IMAGE, "https://photos.example/$it", "https://photos.example/small/$it", "", "", "", null)
    }

    @Test
    fun englishLayoutAndInput() = matrix(Locale.ENGLISH)

    @Test
    fun russianLayoutAndInput() = matrix(Locale.forLanguageTag("ru"))

    private fun matrix(locale: Locale) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            for (width in widths) {
                runSkikoComposeUiTest(size = Size(width.toFloat(), 640f), density = Density(1f, 1.6f)) {
                    checkMosaics(width, locale.language == "ru")
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun ComposeUiTest.checkMosaics(width: Int, russian: Boolean) {
        val items = mutableStateOf(photos.take(2))
        val requests = mutableSetOf<String>()
        val opened = mutableListOf<String>()
        var reads = 0
        setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalImageRequestObserver provides { requests.add(it) },
                LocalImagePainter provides { ColorPainter(Color.White) },
            ) {
                TackleTheme {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        StatusAttachment(
                            items.value, false, false, { opened.add(it.id) }, {}, {},
                            modifier = Modifier.testTag("frame"),
                            onGalleryAltClick = { reads++ },
                        )
                    }
                }
            }
        }
        onNodeWithText("ALT").assertDoesNotExist()
        for (count in listOf(2, 3, 4, 5, 7)) {
            runOnIdle {
                requests.clear()
                opened.clear()
                reads = 0
                items.value = photos.take(count).mapIndexed { i, item ->
                    item.copy(description = if (i == count - 1) "Coast" else "", previewUrl = "${item.previewUrl}/$count")
                }
            }
            mainClock.advanceTimeBy(600)
            val visible = minOf(count, 4)
            val tiles = (1..visible).map { number ->
                val position = if (russian) "Фото $number из $count." else "Photo $number of $count."
                val extra = if (russian) " Ещё фото: ${count - 4}." else " More photos: ${count - 4}."
                val name = position + (if (number == 4 && count > 4) extra else "") + (if (number == count) " Coast" else "")
                onNodeWithContentDescription(name).target()
            }
            val alt = onNodeWithText("ALT").target()
            onAllNodes(hasClickAction()).assertCountEquals(visible + 1)
            checkBounds(tiles, alt, width - 32)
            if (visible == 4) checkOverlay(tiles.last(), count > 4)
            if (count > 4) {
                onNodeWithText("+${count - 4}", useUnmergedTree = true).assertExists()
            }
            onNodeWithTag("frame").performTouchInput {
                click(Offset(center.x, 12f))
                if (count > 2) click(Offset(this.width - 16f, center.y))
            }
            runOnIdle {
                assertEquals(0, reads)
                assertTrue(opened.isEmpty())
            }
            tiles.first().requestFocus()
            tiles.forEach { it.assertIsFocused().performKeyInput { pressKey(Key.Tab) } }
            when (count) {
                5 -> alt.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
                7 -> alt.assertIsFocused().performKeyInput { pressKey(Key.Spacebar) }
                else -> alt.assertIsFocused().performTouchInput { click(Offset(2f, 2f)) }
            }
            runOnIdle {
                assertEquals(1, reads)
                assertTrue(opened.isEmpty())
                assertEquals(items.value.take(visible).map { it.previewUrl }.toSet(), requests)
            }
            tiles.forEach { it.performTouchInput { click() } }
            mainClock.advanceTimeBy(600)
            tiles.forEach { it.performTouchInput { click(Offset(this.width - 4f, center.y)) } }
            runOnIdle {
                assertEquals((photos.take(visible) + photos.take(visible)).map { it.id }, opened)
                assertEquals(1, reads)
            }
        }
    }

    private fun SemanticsNodeInteraction.target() =
        assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

    private fun ComposeUiTest.checkBounds(tiles: List<SemanticsNodeInteraction>, alt: SemanticsNodeInteraction, width: Int) {
        val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
        val badge = alt.fetchSemanticsNode().boundsInRoot
        assertEquals(width.toFloat(), frame.width)
        assertEquals((width / 1.6f).roundToInt().toFloat(), frame.height)
        assertEquals(frame.left, badge.left)
        assertEquals(frame.bottom, badge.bottom)
        val bounds = tiles.map { it.fetchSemanticsNode().boundsInRoot }
        val left = bounds.first()
        val right = bounds[1]
        assertEquals(4f, right.left - left.right)
        assertEquals(left.width, right.width)
        assertEquals(frame.topLeft, left.topLeft)
        assertEquals(frame.topRight, right.topRight)
        assertEquals(frame.bottomRight, bounds.last().bottomRight)
        if (bounds.size < 4) assertEquals(frame.bottomLeft, left.bottomLeft)
        if (bounds.size > 2) {
            assertEquals(4f, bounds.last().top - right.bottom)
            assertEquals(right.left, bounds.last().left)
            assertTrue(kotlin.math.abs(right.height - bounds.last().height) <= 1f)
        }
        if (bounds.size == 4) {
            assertEquals(frame.bottomLeft, bounds[2].bottomLeft)
            assertEquals(left.right, bounds[2].right)
            assertEquals(right.bottom, left.bottom)
            assertEquals(bounds.last().top, bounds[2].top)
        }
    }

    private fun checkOverlay(tile: SemanticsNodeInteraction, overflow: Boolean) {
        val pixels = tile.captureToImage().toPixelMap()
        val midX = pixels.width / 2
        val midY = pixels.height / 2
        for (x in listOf(8, pixels.width - 9)) {
            for (y in listOf(8, pixels.height - 9)) assertEquals(overflow, pixels[x, y].red < 0.6f)
        }
        assertTrue((midX - 20..midX + 20).any { x -> (midY - 15..midY + 15).any { y -> pixels[x, y].red > 0.85f } })
    }

    @Test
    fun actualCropRepositionsScaledPixelsOnResize() = runSkikoComposeUiTest(size = Size(440f, 640f), density = Density(1f)) {
        val width = mutableIntStateOf(320)
        val photo = mutableStateOf(single(400, null))
        val opened = mutableListOf<MediaAttachment>()
        setContent {
            val item = photo.value
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalImagePainter provides { Bands(requireNotNull(item.meta).width) },
            ) {
                TackleTheme {
                    StatusAttachment(
                        listOf(item), false, false, { opened.add(it) }, {}, {},
                        modifier = Modifier.width(width.intValue.dp).testTag("photo"),
                    )
                }
            }
        }
        val node = onNodeWithTag("photo")
        for ((focus, band) in listOf(1f to 2, null to 5, -1f to 7, 0.3f to 3, -4f to 7)) {
            runOnIdle { photo.value = single(400, focus) }
            for (size in widths) {
                runOnIdle { width.intValue = size }
                val pixels = node.captureToImage().toPixelMap()
                assertEquals(size, pixels.width)
                assertEquals(size * 5 / 4, pixels.height)
                assertEquals(band, (pixels[size / 2, pixels.height / 2 + 2].red * 10).roundToInt())
            }
        }
        for (sourceWidth in listOf(800, 900, 1000, 2000)) {
            runOnIdle { photo.value = single(sourceWidth, 1f) }
            val pixels = node.captureToImage().toPixelMap()
            assertEquals((pixels.width * 1000f / sourceWidth).roundToInt(), pixels.height)
            assertTrue(pixels[pixels.width / 2, 5].red < 0.05f)
            assertTrue(pixels[pixels.width / 2, pixels.height - 6].red > 0.85f)
        }
        node.performTouchInput { click() }
        runOnIdle { assertEquals(listOf(photo.value), opened) }
        mainClock.advanceTimeBy(1000)
    }

    @Test
    fun decodedFileUsesFocusWithoutInspection() = runSkikoComposeUiTest(size = Size(440f, 640f), density = Density(1f)) {
        val paths = listOf(400, 800, 2000).associateWith { sourceWidth ->
            bandsFile(sourceWidth)
        }
        try {
            val photo = mutableStateOf<MediaAttachment?>(null)
            setContent {
                val owner = androidx.compose.runtime.remember { TestAudioLifecycle() }
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    TackleTheme {
                        photo.value?.let {
                            StatusAttachment(listOf(it), false, false, {}, {}, {}, modifier = Modifier.width(320.dp).testTag("photo"))
                        }
                    }
                }
            }
            for ((w, focus) in listOf(400 to 1f, 400 to null, 400 to -1f, 800 to 1f, 2000 to -1f)) {
                val uri = paths.getValue(w).toPath().toUri().toString()
                runOnIdle { photo.value = single(w, focus).copy(url = uri, previewUrl = uri) }
                val node = onNodeWithTag("photo")
                waitUntil(timeoutMillis = 5000) {
                    val color = node.captureToImage().toPixelMap()[160, 5]
                    color.green < .05f && color.blue > .7f
                }
                val pixels = node.captureToImage().toPixelMap()
                val bands = listOf(5, pixels.height / 2 + 4, pixels.height - 6).map {
                    (pixels[160, it].red * 255 / 25).roundToInt()
                }
                assertEquals(when {
                    w >= 800 -> listOf(0, 5, 9)
                    focus == 1f -> listOf(0, 2, 4)
                    focus == -1f -> listOf(5, 7, 9)
                    else -> listOf(2, 5, 7)
                }, bands)
            }
        } finally {
            paths.values.forEach { it.delete() }
        }
    }

    private fun bandsFile(sourceWidth: Int): java.io.File {
        val path = java.io.File.createTempFile("bands-", ".png")
        val bitmap = java.awt.image.BufferedImage(sourceWidth, 1000, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val canvas = bitmap.createGraphics()
        repeat(10) {
            canvas.color = java.awt.Color(it * 25, 0, 200)
            canvas.fillRect(0, it * 100, sourceWidth, 100)
        }
        canvas.color = java.awt.Color.GREEN
        canvas.fillRect(0, 0, sourceWidth / 12, 1000)
        canvas.color = java.awt.Color.YELLOW
        canvas.fillRect(sourceWidth - sourceWidth / 12, 0, sourceWidth / 12, 1000)
        canvas.dispose()
        javax.imageio.ImageIO.write(bitmap, "png", path)
        return path
    }

    @Test
    fun retainedViewerStopsDrawingPhotoAfterExit() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        val viewer = ViewMediaComponentPreview(photos.first(), 0f)
        val state = mutableStateOf(EnterExitState.Visible)
        setContent {
            // Decompose can retain the outgoing child for a frame after the shared overlay disappears.
            val navigation = updateTransition(state.value)
            val scope = object : AnimatedVisibilityScope {
                override val transition = navigation
            }
            CompositionLocalProvider(
                LocalNavAnimatedVisibilityScope provides scope,
                LocalInspectionMode provides true,
                LocalImagePainter provides { ColorPainter(Color.Magenta) },
            ) {
                TackleTheme {
                    ImageViewerContent(viewer, Modifier.testTag("viewer"), initiallyVisible = false)
                }
            }
        }
        val node = onNodeWithTag("viewer")
        assertEquals(Color.Magenta, node.captureToImage().toPixelMap()[160, 320])
        runOnIdle { state.value = EnterExitState.PostExit }
        assertEquals(viewerCanvas, node.captureToImage().toPixelMap()[160, 320])
    }

    @Test
    @OptIn(ExperimentalSharedTransitionApi::class)
    fun viewerFitsBothEdgesAfterResize() = runSkikoComposeUiTest(size = Size(640f, 640f), density = Density(1f)) {
        val paths = listOf(400, 2000).associateWith(::bandsFile)
        val settings = FileKitDialogSettings.createDefault()
        val portrait = mutableStateOf(true)
        val dark = mutableStateOf(false)
        val width = mutableIntStateOf(400)
        try {
            setContent {
                TackleTheme(systemIsDark = dark.value) {
                    SharedTransitionLayout {
                        val shared = this
                        AnimatedVisibility(true) {
                            CompositionLocalProvider(
                                LocalLifecycleOwner provides androidx.compose.runtime.remember { TestAudioLifecycle() },
                                LocalSharedTransitionScope provides shared,
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalFileKitDialogSettings provides settings,
                            ) {
                                val size = if (portrait.value) Modifier.size(320.dp, 640.dp) else Modifier.size(640.dp, 320.dp)
                                val viewer = androidx.compose.runtime.remember(width.intValue) {
                                    val url = paths.getValue(width.intValue).toPath().toUri().toString()
                                    val item = single(width.intValue, 1f).copy(url = url, previewUrl = "", description = "")
                                    ViewMediaComponentPreview(item, 0f)
                                }
                                ImageViewerContent(viewer, size.testTag("viewer"))
                            }
                        }
                    }
                }
            }
            for (source in paths.keys) {
                for (vertical in listOf(true, false, true)) {
                    runOnIdle {
                        width.intValue = source
                        portrait.value = vertical
                        dark.value = !dark.value
                    }
                    checkOriginal(vertical)
                    onNodeWithText("ALT").assertDoesNotExist()
                    onNodeWithText("1 of 1").assertDoesNotExist()
                }
            }
        } finally {
            paths.values.forEach { it.delete() }
        }
    }

    private fun ComposeUiTest.checkOriginal(vertical: Boolean) {
        waitUntil(timeoutMillis = 5000) {
            val pixels = onNodeWithTag("viewer").captureToImage().toPixelMap()
            val bands = (0 until pixels.height).mapNotNull { y ->
                val color = pixels[pixels.width / 2, y]
                if (color.green < .05f && color.blue > .7f) (color.red * 255 / 25).roundToInt() else null
            }
            val middle = (0 until pixels.width).map { pixels[it, pixels.height / 2] }
            middle.contains(Color.Green) && middle.contains(Color.Yellow) &&
                pixels.width == (if (vertical) 320 else 640) && bands.distinct() == (0..9).toList() &&
                pixels[0, 0] == Color(0xFF0C0B0E)
        }
    }

    private fun single(width: Int, focus: Float?): MediaAttachment {
        val info = MediaAttachmentInfo(width, 1000, "", width / 1000f, "", 0f, 0L)
        return photos.first().copy(
            meta = MediaAttachmentMeta("", 0f, 0, "", width, 1000, info.aspect, "", "", "", info, info, focus?.let { MediaAttachmentFocus(0f, it) }),
        )
    }

    private class Bands(width: Int) : Painter() {
        override val intrinsicSize = Size(width.toFloat(), 1000f)
        override fun DrawScope.onDraw() {
            val step = size.height / 10
            repeat(10) { index ->
                drawRect(Color(index / 10f, 0f, 0f), Offset(0f, index * step), Size(size.width, step))
            }
        }
    }
}

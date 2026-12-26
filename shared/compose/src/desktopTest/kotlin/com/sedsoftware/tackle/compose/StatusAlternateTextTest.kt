@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.root.RootComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

abstract class StatusMediaScenario : NavigationTestSession() {
    protected val body = "Private finish line"
    protected val warning = "Race results"
    protected val mediaUrl = "https://photos.example/"
    protected val captions = mapOf(1 to "Blue flag", 3 to "Red jersey", 5 to "Silver medal")
    protected val photos = (1..5).map { number ->
        MediaAttachment(
            "photo-$number", MediaAttachmentType.IMAGE, "${mediaUrl}full/$number", "${mediaUrl}preview/$number",
            "", captions[number] ?: " ", "", null,
        )
    }
    protected var extraRows = 0
    protected val requests = mutableListOf<String>()
    protected val source = StatusPreviewStubs.status
    protected var post = source.copy(
        id = "42", url = "", uri = "", content = body, contentAsPlainText = body, text = "Raw private result", sensitive = true, spoilerText = warning,
        mediaAttachments = photos, editedAt = null, editedAtPretty = null,
        account = source.account.copy(
            id = "2", username = "lee", acct = "lee", displayName = "Lee", avatar = "https://avatars.example/2",
            avatarStatic = "", header = "", headerStatic = "", url = "", uri = "",
        ),
    )

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getPreferences() = savedPreferences
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(listOf(post) + List(extraRows) {
                post.copy(id = (100 + it).toString(), mediaAttachments = emptyList())
            }, null)
    }

    protected fun ComposeUiTest.assertClosed() {
        assertPrivate(captions.values + body + "ALT" + photos.map { it.id } + mediaUrl + post.text)
        runOnIdle { assertTrue(requests.isEmpty()) }
    }

    protected fun ComposeUiTest.assertPrivate(values: Collection<String>) {
        val leak = SemanticsMatcher("private content in text, description or action") { node ->
            node.config.any { entry -> values.any { entry.value.toString().contains(it) } }
        }
        for (unmerged in listOf(false, true)) onNode(leak, useUnmergedTree = unmerged).assertDoesNotExist()
    }

    protected fun SemanticsNodeInteraction.target() = assertIsDisplayed().assertHasClickAction()
        .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).requestFocus().assertIsFocused().getUnclippedBoundsInRoot()

    protected fun SemanticsNodeInteraction.clickAction() = checkNotNull(fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    protected fun RootComponent.main() = (childStack.value.active.instance as RootComponent.Child.Main).component

    protected fun RootComponent.row() = (main().childStack.value.active.instance as MainComponent.Child.HomeTab)
        .component.homeTimeline.items.let { it[it.value.items.single()] }

    protected fun render(
        locale: Locale,
        keeper: StateKeeperDispatcher = StateKeeperDispatcher(),
        dark: Boolean = false,
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(320f, 1280f), density = Density(1f, 1.6f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle, keeper).also { lifecycle.resume() } }
                val settings = FileKitDialogSettings.createDefault()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides androidx.compose.runtime.remember { TestAudioLifecycle() },
                            LocalInspectionMode provides true,
                            LocalFileKitDialogSettings provides settings,
                            LocalImageRequestObserver provides { url -> if (url.startsWith(mediaUrl)) requests += url },
                        ) { TackleTheme(systemIsDark = dark) { RootContent(root) } }
                    }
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

class AlternateSheetTest : StatusMediaScenario() {
    @Test
    fun clippedHomeInvokerKeepsItsPartialOffsetOnEscape() {
        extraRows = 8
        post = post.copy(spoilerText = "")
        render(Locale.ENGLISH) {
            val alt = onNodeWithText("ALT")
            val list = onNode(hasScrollToIndexAction())
            val top = list.getUnclippedBoundsInRoot().top
            val delta = (alt.getUnclippedBoundsInRoot().top - top).value + 12f
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta) }
            val clipped = alt.assertIsDisplayed().getUnclippedBoundsInRoot().top
            assertTrue(clipped < top)
            alt.performTouchInput { click() }
            onNodeWithTag("AlternateClose").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
            assertEquals(clipped, alt.assertIsFocused().getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun pageKeysReadToTheEndWithoutMovingHeaderOrRequestingHiddenThumbnails() {
        for (dark in listOf(false, true)) {
            for (ru in listOf(false, true)) {
                val long = if (ru) "Велосипедисты на мосту. " else "The riders cross the bridge. "
                post = post.copy(spoilerText = "", mediaAttachments = photos.mapIndexed { index, item ->
                    if (index == 0) item.copy(description = long.repeat(80)) else item
                })
                render(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) {
                    val alt = onNodeWithText("ALT")
                    alt.performClick()
                    val close = onNodeWithTag("AlternateClose").assertIsFocused()
                    val header = close.getUnclippedBoundsInRoot()
                    assertTrue(header.right <= 320.dp && header.left >= 0.dp)
                    val title = if (ru) "Описания фото" else "Photo descriptions"
                    onNodeWithText(title).assertIsDisplayed()
                    val last = onNodeWithText(captions.getValue(5), useUnmergedTree = true)
                    repeat(12) { close.performKeyInput { pressKey(Key.PageDown) } }
                    last.assertIsDisplayed()
                    assertEquals(header, close.getUnclippedBoundsInRoot())
                    repeat(12) { close.performKeyInput { pressKey(Key.PageUp) } }
                    onNodeWithContentDescription(if (ru) "Фото 1" else "Photo 1", useUnmergedTree = true).assertIsDisplayed()
                    close.performClick()
                    alt.assertIsFocused()
                    runOnIdle { assertTrue(requests.isEmpty()) }
                }
            }
        }
    }

    @Test
    fun distinctVideoButtonsInOnePostRestoreOnlyTheInvokingAttachment() {
        val clip = photos.first().copy(type = MediaAttachmentType.VIDEO, previewUrl = "", description = "Ferry")
        post = post.copy(spoilerText = "", sensitive = false, mediaAttachments = listOf(clip, clip.copy(id = "second")))
        render(Locale.ENGLISH) { root ->
            val controls = onAllNodesWithContentDescription("ALT · Read description")
            for (index in listOf(1, 0)) {
                controls[1 - index].requestFocus()
                controls[index].performScrollTo().performClick()
                onNodeWithText("Video description").assertIsDisplayed()
                onNodeWithText("Ferry").assertIsDisplayed()
                runOnIdle { root.onBack() }
                controls[index].assertIsFocused()
                controls[1 - index].assertIsNotFocused()
            }
        }
    }
}

class StatusAlternateTextTest : StatusMediaScenario() {
    @Test
    fun textGateAndHiddenGalleryEnglish() = checkGates(Locale.ENGLISH, "Show media", "Sensitive photos", "Photo")

    @Test
    fun textGateAndHiddenGalleryRussian() = checkGates(Locale.forLanguageTag("ru"), "Показать медиа", "Чувствительные фото", "Фото")

    private fun checkGates(locale: Locale, show: String, label: String, photo: String) = render(locale) { root ->
        val top = onNodeWithText("Lee", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot().top
        val row = runOnIdle { root.row() }
        assertClosed()
        onNodeWithText(warning).performClick()
        onNodeWithText(body, useUnmergedTree = true).assertIsDisplayed()
        assertPrivate(captions.values)
        assertEquals(top, onNodeWithText("Lee", useUnmergedTree = true).getUnclippedBoundsInRoot().top)
        val alt = onNodeWithText("ALT")
        val open = onNodeWithContentDescription(show)
        val left = alt.target()
        val right = open.target()
        val title = onNodeWithText(label, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(left.top >= title.bottom && right.top >= title.bottom)
        assertTrue(left.right <= right.left && right.right <= 320.dp)
        val stale = alt.clickAction()
        var opened = 0
        val subscription = runOnIdle { root.alternateTextDialog.subscribe { if (it.child != null) opened++ } }
        alt.performClick()
        for ((number, description) in captions) {
            onNodeWithContentDescription("$photo $number", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText(description, useUnmergedTree = true).assertIsDisplayed()
        }
        runOnIdle {
            val child = checkNotNull(root.alternateTextDialog.value.child).instance
            val payload = child.model.value.alternateText
            assertEquals(AlternateText.Source.MOSAIC, payload.source)
            assertEquals(captions.map { AlternateText.Description(it.key, it.value) }, payload.descriptions)
            assertTrue(row.model.value.hideMedia(savedPreferences))
            assertTrue(requests.isEmpty())
            child.onDismiss()
        }
        assertPrivate(captions.values)
        mainClock.advanceTimeBy(600)
        alt.assertIsFocused()
        assertEquals(top, onNodeWithText("Lee", useUnmergedTree = true).getUnclippedBoundsInRoot().top)
        val hide = onNodeWithText(warning).clickAction()
        mainClock.autoAdvance = false
        runOnUiThread {
            hide()
            stale()
            assertNull(root.alternateTextDialog.value.child)
        }
        mainClock.advanceTimeBy(32)
        assertClosed()
        runOnUiThread {
            assertSame(row, root.row())
            stale()
            row.onAlternateTextRequest(photos)
            assertNull(root.alternateTextDialog.value.child)
        }
        mainClock.autoAdvance = true
        assertClosed()
        runOnIdle {
            subscription.cancel()
            assertEquals(1, opened)
        }
    }

    @Test
    fun fifthOnlyAlsoWorksOnVisibleGalleryAndExplicitRevealStartsImageRequests() {
        post = post.copy(spoilerText = "", mediaAttachments = photos.map { if (it == photos.last()) it else it.copy(description = "") })
        render(Locale.ENGLISH) { root ->
            onNodeWithText("ALT").assertIsDisplayed()
            runOnIdle { assertTrue(requests.isEmpty()) }
            onNodeWithContentDescription("Show media").performClick()
            runOnIdle { assertTrue(photos.first().previewUrl in requests) }
            onNodeWithText("ALT").performClick()
            onNodeWithContentDescription("Photo 5", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Photo 1", useUnmergedTree = true).assertDoesNotExist()
            runOnIdle { checkNotNull(root.alternateTextDialog.value.child).instance.onDismiss() }
            onNodeWithContentDescription("Hide media").performClick()
            runOnIdle { assertTrue(root.row().model.value.hideMedia(savedPreferences)) }
        }
    }

    @Test
    fun singleAttachmentOpensWithoutANumberWhileTheImageStaysHidden() {
        post = post.copy(spoilerText = "", mediaAttachments = listOf(photos.last()))
        render(Locale.ENGLISH) { root ->
            onNodeWithText("ALT").performClick()
            onNodeWithText(captions.getValue(5), useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Photo description").assertIsDisplayed()
            onNodeWithContentDescription("Photo ", substring = true, useUnmergedTree = true).assertDoesNotExist()
            runOnIdle {
                val child = checkNotNull(root.alternateTextDialog.value.child).instance
                assertEquals(AlternateText(captions.getValue(5)), child.model.value.alternateText)
                assertTrue(requests.isEmpty())
                child.onDismiss()
            }
        }
    }

    @Test
    fun changedAndRemovedSourcesRejectOldRequests() {
        post = post.copy(spoilerText = "")
        render(Locale.ENGLISH) { root ->
            val stale = onNodeWithText("ALT").clickAction()
            val replacement = photos.map { it.copy(id = "new-${it.id}") }
            for (attachments in listOf(replacement, photos.map { it.copy(description = " ") }, emptyList())) {
                runOnIdle { root.main().updateStatus(post.copy(mediaAttachments = attachments)) }
                waitForIdle()
                runOnIdle {
                    val current = root.row()
                    assertEquals(attachments, current.model.value.status.mediaAttachments)
                    stale()
                    current.onAlternateTextRequest(photos)
                    assertNull(root.alternateTextDialog.value.child)
                    assertTrue(requests.isEmpty())
                }
                if (attachments != replacement) onNodeWithText("ALT").assertDoesNotExist()
            }
        }
    }

    @Test
    fun closingUserWarningBlocksPreviouslyRevealedTextAndDescriptions() {
        val filter = Filter("1", "Sports", emptyList(), null, FilterAction.WARN, emptyList(), emptyList())
        post = post.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        render(Locale.ENGLISH) { root ->
            assertClosed()
            onNodeWithText("Show").performClick()
            assertClosed()
            onNodeWithText(warning).performClick()
            val stale = onNodeWithText("ALT").clickAction()
            runOnIdle {
                root.row().onFilterToggle(FilterAction.WARN)
                stale()
                assertNull(root.alternateTextDialog.value.child)
            }
            assertClosed()
            runOnIdle {
                val hidden = filter.copy(filterAction = FilterAction.HIDE)
                root.main().updateStatus(post.copy(filtered = listOf(FilterResult(hidden, emptyList(), emptyList()))))
            }
            onNodeWithText("Sports", useUnmergedTree = true).assertDoesNotExist()
            runOnIdle {
                stale()
                assertNull(root.alternateTextDialog.value.child)
            }
            assertClosed()
        }
    }

    @Test
    fun openDescriptionsDisappearOnReplacementFilterAndDeletion() {
        post = post.copy(spoilerText = "")
        val hide = Filter("1", "Sports", emptyList(), null, FilterAction.HIDE, emptyList(), emptyList())
        val replaced = post.copy(mediaAttachments = photos.map { it.copy(description = "updated") })
        val filtered = post.copy(filtered = listOf(FilterResult(hide, emptyList(), emptyList())))
        for (change in listOf(replaced, filtered, null)) {
            render(Locale.ENGLISH) { root ->
                onNodeWithText("ALT").performClick()
                runOnIdle {
                    val old = checkNotNull(root.alternateTextDialog.value.child).instance
                    if (change == null) root.main().removeStatus(post.id) else root.main().updateStatus(change)
                    assertTrue(old.model.value.alternateText.descriptions.isEmpty())
                    assertNull(root.alternateTextDialog.value.child)
                }
                assertPrivate(captions.values)
            }
        }
    }

    @Test
    fun closedPostDoesNotExposeTranslatedOrOriginalContent() = runSkikoComposeUiTest {
        val translation = Translation("Translated private body", "en", "es", "Test")
        val preview = StatusComponentPreview(post, translation = translation, translationDisplayed = true)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { TackleTheme { StatusContent(preview) } }
        }
        onNodeWithText(warning).assertIsDisplayed()
        assertPrivate(captions.values + body + post.text + translation.content + photos.map { it.id } + mediaUrl + "ALT")
    }

    @Test
    fun restoringNavigationDoesNotReopenDescriptions() {
        val keeper = StateKeeperDispatcher()
        render(Locale.ENGLISH, keeper) { root ->
            onNodeWithText(warning).performClick()
            onNodeWithText("ALT").performClick()
            runOnIdle {
                checkNotNull(root.alternateTextDialog.value.child)
                val lifecycle = LifecycleRegistry()
                try {
                    val restored = createHomeRoot(lifecycle, StateKeeperDispatcher(keeper.save()))
                    lifecycle.resume()
                    assertNull(restored.alternateTextDialog.value.child)
                } finally {
                    lifecycle.destroy()
                }
            }
        }
    }

    @Test
    fun aHeldImageOrVideoClickCannotReopenHiddenMediaInTheSameFrame() {
        post = post.copy(mediaAttachments = photos.take(1))
        render(Locale.ENGLISH) { root ->
            onNodeWithText(warning).performClick()
            onNodeWithContentDescription("Show media").performClick()
            val open = onNodeWithContentDescription(captions.getValue(1)).clickAction()
            runOnIdle {
                val row = root.row()
                row.onMediaHiddenChange(true)
                open()
                assertSame(row, root.row())
                row.onMediaHiddenChange(false)
                row.onSpoilerExpandedChange(false)
                open()
                assertSame(row, root.row())
            }
            assertPrivate(captions.values + body)
        }
        val audio = photos.first().copy(id = "audio", type = MediaAttachmentType.AUDIO, description = "")
        for (kind in listOf(MediaAttachmentType.VIDEO, MediaAttachmentType.GIFV)) {
            val video = audio.copy(id = "video", type = kind)
            post = post.copy(spoilerText = "", mediaAttachments = listOf(audio, video))
            val label = if (kind == MediaAttachmentType.GIFV) "Open GIF" else "Play video"
            render(Locale.ENGLISH) { root ->
                onNodeWithContentDescription("Show media").performClick()
                val play = onNodeWithContentDescription(label).clickAction()
                val hide = onNodeWithText("Hide").clickAction()
                runOnIdle {
                    val row = root.row()
                    hide()
                    play()
                    assertSame(row, root.row())
                }
                onNodeWithContentDescription("Show media").assertExists()
                onNodeWithContentDescription(label).assertDoesNotExist()
            }
        }
    }

    @Test
    fun unknownFilesDoNotRenumberGalleryItems() {
        val file = photos.first().copy(type = MediaAttachmentType.UNKNOWN, description = "")
        val images = photos.drop(1).take(2).map { it.copy(description = "") }
        post = post.copy(mediaAttachments = listOf(file) + images, spoilerText = "", sensitive = false)
        render(Locale.ENGLISH) {
            onNodeWithContentDescription("Photo 2 of 3.", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Photo 3 of 3.", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Photo 1 of 3.", useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test
    fun fourthTileOpensCompleteViewerAndSwipesThroughOriginalsInOrder() {
        val all = photos + (6..7).map { number ->
            photos.first().copy(id = "photo-$number", previewUrl = "${mediaUrl}preview/$number", url = "${mediaUrl}full/$number", description = "")
        }
        post = post.copy(spoilerText = "", sensitive = false, mediaAttachments = all)
        render(Locale.ENGLISH) { root ->
            val fourth = onNodeWithContentDescription("Photo 4 of 7. More photos: 3.")
            fourth.assertIsDisplayed()
            runOnIdle { assertEquals(all.take(4).map { it.previewUrl }.toSet(), requests.toSet()) }
            onNodeWithText("ALT").performTouchInput { click() }
            runOnIdle {
                root.row()
                val sheet = checkNotNull(root.alternateTextDialog.value.child).instance
                assertEquals(captions.map { AlternateText.Description(it.key, it.value) }, sheet.model.value.alternateText.descriptions)
                assertEquals(all.take(4).map { it.previewUrl }.toSet(), requests.toSet())
                sheet.onDismiss()
            }
            mainClock.advanceTimeBy(600)
            fourth.performTouchInput { click() }
            val viewer = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.ViewImage).component }
            runOnIdle {
                assertEquals(3, viewer.model.value.selectedIndex)
                assertEquals(all, viewer.model.value.attachments)
                assertNull(root.alternateTextDialog.value.child)
            }
            for (index in (4..6) + (5 downTo 0)) {
                onRoot().performTouchInput {
                    if (index > viewer.model.value.selectedIndex) swipeLeft(durationMillis = 750L)
                    else swipeRight(durationMillis = 750L)
                }
                runOnIdle { assertEquals(index, viewer.model.value.selectedIndex) }
            }
            onNodeWithContentDescription("Close viewer").performClick()
            fourth.assertIsDisplayed()
        }
    }

    @Test
    fun singlePreviewOpensOriginalAndRetainsItsId() {
        val photo = photos.first()
        post = post.copy(spoilerText = "", sensitive = false, mediaAttachments = listOf(photo))
        render(Locale.ENGLISH) { root ->
            onNodeWithContentDescription(photo.description).performTouchInput { click() }
            runOnIdle {
                val viewer = (root.childStack.value.active.instance as RootComponent.Child.ViewImage).component
                assertEquals(listOf(photo), viewer.model.value.attachments)
                assertEquals(0, viewer.model.value.selectedIndex)
                assertEquals(setOf(photo.previewUrl), requests.toSet())
            }
        }
    }

    @Test
    fun mixedAttachmentsKeepSourceNumbersAndSeparateVideoDescription() {
        val video = photos.first().copy(id = "clip", type = MediaAttachmentType.VIDEO, description = "Video caption", previewUrl = "")
        val file = photos.first().copy(id = "file", type = MediaAttachmentType.UNKNOWN, description = "")
        val source = listOf(video, photos.first(), file) + photos.drop(1)
        post = post.copy(spoilerText = "", sensitive = false, mediaAttachments = source)
        render(Locale.ENGLISH) { root ->
            onNodeWithContentDescription("ALT · Read descriptions").performTouchInput { click() }
            runOnIdle {
                val sheet = checkNotNull(root.alternateTextDialog.value.child).instance
                assertEquals(listOf(2, 5, 7), sheet.model.value.alternateText.descriptions.map { it.number })
                sheet.onDismiss()
                root.row().onAlternateTextRequest(source, 0)
                val clip = checkNotNull(root.alternateTextDialog.value.child).instance
                assertEquals(AlternateText("Video caption"), clip.model.value.alternateText)
                clip.onDismiss()
            }
            mainClock.advanceTimeBy(600)
            onNodeWithContentDescription("Photo 6 of 7. More photos: 1.").performTouchInput { click() }
            runOnIdle {
                val viewer = (root.childStack.value.active.instance as RootComponent.Child.ViewImage).component
                assertEquals(photos, viewer.model.value.attachments)
                assertEquals(3, viewer.model.value.selectedIndex)
            }
        }
    }
}

class StatusVideoGateTest : StatusMediaScenario() {
    @Test
    fun videoAltAndFrameOpenSeparateDestinations() {
        for (kind in listOf(MediaAttachmentType.VIDEO, MediaAttachmentType.GIFV, MediaAttachmentType.GIF)) {
            val clip = photos.first().copy(id = "clip", type = kind, previewUrl = "", description = "Pier")
            post = post.copy(spoilerText = "", sensitive = false, mediaAttachments = listOf(clip))
            render(Locale.ENGLISH) { root ->
                val row = runOnIdle { root.row() }
                val alt = onNodeWithContentDescription("ALT · Read description")
                alt.target()
                alt.performTouchInput { click() }
                runOnIdle {
                    assertSame(row, root.row())
                    val sheet = checkNotNull(root.alternateTextDialog.value.child).instance
                    assertEquals(AlternateText("Pier"), sheet.model.value.alternateText)
                    sheet.onDismiss()
                }
                mainClock.advanceTimeBy(600)
                val action = if (kind == MediaAttachmentType.VIDEO) "Play video" else "Open GIF"
                val play = onNodeWithContentDescription("$action · Pier")
                play.target()
                play.performKeyInput { pressKey(Key.Enter) }
                runOnIdle {
                    assertNull(root.alternateTextDialog.value.child)
                    val screen = root.childStack.value.active.instance
                    val viewer = if (kind == MediaAttachmentType.GIF) {
                        (screen as RootComponent.Child.ViewImage).component
                    } else {
                        (screen as RootComponent.Child.ViewVideo).component
                    }
                    assertEquals(listOf(clip), viewer.model.value.attachments)
                    assertEquals(0, viewer.model.value.selectedIndex)
                }
            }
        }
    }

    @Test
    fun heldVideoActionsCannotBypassMediaOrSpoilerGate() {
        val clip = photos.first().copy(id = "clip", type = MediaAttachmentType.VIDEO)
        post = post.copy(mediaAttachments = listOf(clip))
        val label = "Play video · ${clip.description}"
        for (hideMedia in listOf(true, false)) {
            requests.clear()
            render(Locale.ENGLISH) { root ->
                onNodeWithText(warning).performClick()
                onNodeWithContentDescription(label).assertDoesNotExist()
                runOnIdle { assertTrue(requests.isEmpty()) }
                onNodeWithContentDescription("Show media").performClick()
                val play = onNodeWithContentDescription(label).clickAction()
                val alt = onNodeWithContentDescription("ALT · Read description").clickAction()
                runOnIdle {
                    assertTrue(clip.previewUrl in requests)
                    val row = root.row()
                    if (hideMedia) row.onMediaHiddenChange(true) else row.onSpoilerExpandedChange(false)
                    alt()
                    play()
                    assertNull(root.alternateTextDialog.value.child)
                    assertSame(row, root.row())
                }
                assertPrivate(listOf(clip.description, clip.previewUrl) + if (hideMedia) emptyList() else listOf(body))
                runOnIdle {
                    if (hideMedia) root.row().onMediaHiddenChange(false) else root.row().onSpoilerExpandedChange(true)
                }
                mainClock.advanceTimeBy(600)
                onNodeWithContentDescription(label).performClick()
                runOnIdle { assertTrue(root.childStack.value.active.instance is RootComponent.Child.ViewVideo) }
            }
        }
    }
}

class AlternateViewerInvalidationTest : StatusMediaScenario() {
    @Test
    fun restorationDropsViewerAndDescriptionButKeepsFeed() {
        val keeper = StateKeeperDispatcher()
        post = post.copy(sensitive = false, spoilerText = "")
        render(Locale.ENGLISH, keeper) { root ->
            runOnIdle { root.row().onAttachmentClick(photos.first()) }
            runOnIdle {
                val viewer = root.childStack.value.active.instance as RootComponent.Child.ViewImage
                viewer.component.onPhotoDescription(photos.first().id)
                checkNotNull(root.alternateTextDialog.value.child)
                val lifecycle = LifecycleRegistry()
                try {
                    val restored = createHomeRoot(lifecycle, StateKeeperDispatcher(keeper.save()))
                    lifecycle.resume()
                    assertNull(restored.alternateTextDialog.value.child)
                    assertTrue(restored.childStack.value.active.instance is RootComponent.Child.Main)
                } finally {
                    lifecycle.destroy()
                }
            }
        }
    }

    @Test
    fun photoIsInvalidatedByRevisionAndDeletion() = checkRevision(MediaAttachmentType.IMAGE)

    @Test
    fun videoIsInvalidatedByRevisionAndDeletion() = checkRevision(MediaAttachmentType.VIDEO)

    private fun checkRevision(type: MediaAttachmentType) {
        val item = photos.first().copy(type = type, description = "Retired caption")
        post = post.copy(sensitive = false, spoilerText = "", mediaAttachments = listOf(item))
        post = post.copy(quote = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "original"))
        val revoked = post.copy(quote = StatusQuote(QuoteState.REVOKED, quotedStatusId = "original"))
        for (change in listOf(null, post.copy(mediaAttachments = emptyList()), revoked)) {
            render(Locale.ENGLISH) { root ->
                val home = runOnIdle { root.main() }
                runOnIdle { root.row().onAttachmentClick(item) }
                val viewer = runOnIdle {
                    when (val child = root.childStack.value.active.instance) {
                        is RootComponent.Child.ViewImage -> child.component
                        is RootComponent.Child.ViewVideo -> child.component
                        else -> error("Viewer did not open")
                    }
                }
                val describe = {
                    if (type == MediaAttachmentType.IMAGE) viewer.onPhotoDescription(item.id) else viewer.onVideoDescription(item)
                }
                runOnIdle { describe() }
                onNodeWithText(item.description).assertExists()
                val sheet = runOnIdle { requireNotNull(root.alternateTextDialog.value.child).instance }
                runOnIdle { home.removeStatus("43") }
                onNodeWithText(item.description).assertExists()
                runOnIdle {
                    if (change == null) home.removeStatus(post.id) else home.updateStatus(change)
                }
                runOnIdle {
                    describe()
                    assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                    assertTrue(root.alternateTextDialog.value.child == null)
                }
                runOnIdle { assertTrue(sheet.model.value.alternateText.descriptions.isEmpty()) }
                // A quote-only change leaves the outer post's own accessible description intact.
                if (change === revoked) onNodeWithText(item.description).assertDoesNotExist()
                else assertPrivate(listOf(item.description))
            }
        }
    }
}

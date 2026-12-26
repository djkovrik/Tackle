@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.main.model.StatusAction
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatusLayoutTest : NavigationTestSession() {
    private val body = "Read #cycling with @rider"
    private val post = StatusPreviewStubs.status.copy(
        id = "37",
        account = StatusPreviewStubs.status.account.copy(id = "2", displayName = "Original", acct = "alex@example.org", avatar = ""),
        editedAt = null,
        editedAtPretty = null,
        content = body,
        contentAsPlainText = body,
        mentions = listOf(StatusMention("3", "rider", "", "rider"), StatusMention("4", "lee", "", "lee@example.org")),
    )

    private val requestedTags = mutableListOf<String>()
    private val requestedProfiles = mutableListOf<String>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getAccount(id: String) = post.account.copy(id = id, displayName = "Profile $id").also {
            requestedProfiles += id
        }

        override suspend fun getHashTagTimeline(
            hashTag: String, local: Boolean?, remote: Boolean?, onlyMedia: Boolean?,
            maxId: String?, sinceId: String?, minId: String?, limit: Int?,
        ): StatusPage {
            requestedTags += hashTag
            return StatusPage(emptyList(), null)
        }

        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?): StatusPage {
            val rich = "$body @rider@remote.example"
            val wrapper = post.copy(
                id = "42",
                account = post.account.copy(id = "5", displayName = "Sam", acct = "sam"),
                content = "",
                contentAsPlainText = "",
                reblog = post.copy(
                    inReplyToId = "36", inReplyToAccountId = "4", content = rich, contentAsPlainText = rich,
                    mentions = post.mentions + StatusMention("6", "rider", "", "rider@remote.example"),
                ),
            )
            return StatusPage(listOf(wrapper), null)
        }
    }

    @Test
    fun boostKeepsTheOriginalAuthorReplyAndMenuTarget() = withSession {
        assertOrder("Boosted by Sam", "Original", "Reply to @lee@example.org", "$body @rider@remote.example")
        onNodeWithText("Pinned", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("Post actions").requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Report post").performScrollTo().performClick()
        onNodeWithTag("report-list").performScrollToIndex(1)
        onNodeWithTag("report-posts").performClick()
        onNodeWithTag("report-list").performScrollToIndex(2)
        onNodeWithText("Original post #37").performScrollTo().assertIsOn()
    }

    @Test
    fun originalAuthorAndInlineLinksOpenTheirOwnRoutesInsideABoost() = withSession {
        onNodeWithText("Original").performClick()
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        assertEquals(listOf("2"), requestedProfiles)
        onNodeWithContentDescription("Close screen").performClick()
        val rich = "$body @rider@remote.example"
        for (word in listOf("#cycling", "@rider", "@rider@remote.example")) {
            val text = onNodeWithText(rich, useUnmergedTree = true)
            val layouts = mutableListOf<TextLayoutResult>()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val point = layouts.single().getBoundingBox(rich.indexOf(word) + 1).center
            text.performTouchInput { click(point) }
            if (word == "#cycling") {
                onNodeWithText(word).assertIsDisplayed()
                assertEquals(listOf("cycling"), requestedTags)
            } else {
                onNodeWithContentDescription("Profile actions").assertIsDisplayed()
                assertEquals(if (word == "@rider") listOf("2", "3") else listOf("2", "3", "6"), requestedProfiles)
            }
            onNodeWithText("Thread").assertDoesNotExist()
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithText("Boosted by Sam", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun ordinaryAndPinnedRowsDoNotInferTheRecipientFromTheFirstMention() = render {
        val row = RecordingRow()
        showPost(row)
        val author = onNodeWithText("Original", useUnmergedTree = true)
        onNodeWithText("Pinned", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Reply in thread", useUnmergedTree = true).assertDoesNotExist()
        val ordinaryTop = author.getUnclippedBoundsInRoot().top
        runOnIdle { row.model.value = row.model.value.copy(status = post.copy(pinned = true, inReplyToAccountId = "99")) }
        assertOrder("Pinned", "Original", "Reply in thread", body)
        assertTrue(author.getUnclippedBoundsInRoot().top > ordinaryTop)
        onNodeWithText("Reply to @rider", useUnmergedTree = true).assertDoesNotExist()
        runOnIdle { row.model.value = row.model.value.copy(status = post.copy(inReplyToId = "36")) }
        assertOrder("Original", "Reply in thread", body)
        assertEquals(ordinaryTop, author.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun conflictingAddressesAreNotShownAndSelfRepliesUseTheAuthor() = render {
        val row = RecordingRow()
        val conflicting = post.mentions + StatusMention("4", "someone", "", "someone@example.org")
        row.model.value = row.model.value.copy(status = post.copy(inReplyToAccountId = "4", mentions = conflicting))
        showPost(row)
        assertOrder("Original", "Reply in thread", body)
        runOnIdle { row.model.value = row.model.value.copy(status = post.copy(inReplyToAccountId = post.account.id)) }
        assertOrder("Original", "Reply to @alex@example.org", body)
    }

    @Test
    fun textHitsAndKeyboardActionsDoNotAlsoOpenTheThread() = render {
        val row = RecordingRow()
        showPost(row)
        onNodeWithText("Original").requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        val text = onNodeWithText(body, useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        for (word in listOf("#cycling", "@rider", "Read")) {
            val point = layouts.single().getBoundingBox(body.indexOf(word) + 1).center
            text.performTouchInput { click(point) }
        }
        onNodeWithContentDescription("Post actions").performClick()
        runOnIdle { assertEquals(listOf("author", "cycling", "@rider", "thread", "menu"), row.events) }
    }

    @Test
    fun tabFromAuthorReachesEachLinkInReadingOrder() = render {
        val row = RecordingRow()
        showPost(row)
        onNodeWithText("Original").requestFocus().assertIsFocused()
        for (link in listOf("#cycling", "@rider")) {
            onRoot().performKeyInput { pressKey(Key.Tab) }
            onRoot().performKeyInput { pressKey(Key.Enter) }
            runOnIdle { assertEquals(link.removePrefix("#"), row.events.lastOrNull()) }
        }
        runOnIdle { assertEquals(listOf("cycling", "@rider"), row.events) }
    }

    @Test
    fun warningsRemoveHiddenTargetsAndConsumeTaps() = render {
        val row = RecordingRow()
        val warning = Filter("1", "Sports", emptyList(), null, FilterAction.WARN, emptyList(), emptyList())
        val filter = FilterResult(warning, emptyList(), emptyList())
        row.model.value = row.model.value.copy(filters = listOf(filter))
        showPost(row)
        onNodeWithText(body, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("Post actions").assertDoesNotExist()
        onNodeWithText("Show").performTouchInput { click() }
        runOnIdle {
            row.model.value = row.model.value.copy(filters = emptyList(), status = post.copy(spoilerText = "Spoiler"))
        }
        onNodeWithText(body, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Spoiler", useUnmergedTree = true).performTouchInput { click() }
        runOnIdle {
            assertEquals(listOf("WARN", "expand"), row.events)
            val hidden = filter.copy(filter = warning.copy(filterAction = FilterAction.HIDE))
            row.model.value = row.model.value.copy(filters = listOf(hidden))
        }
        onNodeWithText("Original", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("Post actions").assertDoesNotExist()
    }

    @Test
    fun closedSpoilerDoesNotExposeTheRecipientEvenAfterReclosing() = render {
        val row = RecordingRow(StatusComponentPreview(post.copy(spoilerText = "Spoiler", inReplyToAccountId = "4")))
        showPost(row)
        for (expanded in listOf(false, true, false)) {
            for (unmerged in listOf(false, true)) {
                val recipient = onNodeWithText("lee@example.org", substring = true, useUnmergedTree = unmerged)
                if (expanded) {
                    recipient.assertExists()
                } else {
                    recipient.assertDoesNotExist()
                    onNodeWithText("Reply in thread", useUnmergedTree = unmerged).assertExists()
                }
            }
            if (expanded || row.events.isEmpty()) {
                mainClock.advanceTimeBy(1000)
                onNodeWithText("Spoiler", useUnmergedTree = true).performTouchInput { click() }
                waitForIdle()
            }
        }
    }

    @Test
    fun historyIsIndependentOfAuthorAndThread() = render {
        val row = RecordingRow(StatusComponentPreview(post.copy(editedAt = post.createdAt)))
        showPost(row)
        val edits = onNodeWithText("Edits").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        edits.performTouchInput { click() }
        onNodeWithText("Original").requestFocus().performKeyInput { pressKey(Key.Enter) }
        edits.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(listOf("history", "author", "history"), row.events) }
    }

    @Test
    fun tabRevealsWholeActionsInAScrollingPostAndEnterActivatesJustOne() = render {
        val row = RecordingRow(StatusComponentPreview(post.copy(
            repliesCount = Int.MAX_VALUE, reblogsCount = 1234567, favouritesCount = 99999,
        )))
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, 1.6f)) {
                TackleTheme {
                    StatusContent(row, Modifier.width(320.dp).height(164.dp).verticalScroll(rememberScrollState()))
                }
            }
        }
        val labels = listOf("Reply", "Boost", "Add to favourites", "Share", "Post actions")
        repeat(4) { onRoot().performKeyInput { pressKey(Key.Tab) } }
        for (label in labels) {
            onRoot().performKeyInput { pressKey(Key.Tab) }
            mainClock.advanceTimeBy(600)
            val bounds = onNodeWithContentDescription(label).assertIsFocused().getUnclippedBoundsInRoot()
            assertTrue(bounds.top >= 0.dp && bounds.bottom <= 164.dp && bounds.left >= 0.dp && bounds.right <= 320.dp, "$label $bounds")
            onRoot().performKeyInput { pressKey(Key.Enter) }
        }
        runOnIdle { assertEquals(listOf("REPLY", "REBLOG", "FAVOURITE", "SHARE", "menu"), row.events) }
    }

    @Test
    fun countChangesKeepTargetsAndFocusWhileAllThreeLabelsMoveTogether() = render {
        val source = post.copy(repliesCount = 0, reblogsCount = 0, favouritesCount = 0)
        val row = RecordingRow(StatusComponentPreview(source))
        val width = mutableStateOf(360.dp)
        val scale = mutableFloatStateOf(1f)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, scale.floatValue)) {
                TackleTheme { StatusContent(row, Modifier.width(width.value)) }
            }
        }
        val labels = listOf("Reply", "Boost", "Add to favourites", "Share", "Post actions")
        fun bounds() = labels.map { onNodeWithContentDescription(it).getUnclippedBoundsInRoot() }
        val initial = bounds()
        assertTrue(initial.all { it.bottom - it.top == 48.dp })
        assertTrue(initial.takeLast(2).all { it.right - it.left == 48.dp })
        onNodeWithText("0", useUnmergedTree = true).assertDoesNotExist()
        labels.take(3).forEach { label ->
            onNodeWithContentDescription(label).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        }
        val boost = onNodeWithContentDescription("Boost").requestFocus()
        val popular = source.copy(repliesCount = 128, reblogsCount = 1240, favouritesCount = 12600)
        runOnIdle { row.model.value = row.model.value.copy(status = popular) }
        assertEquals(initial, bounds())
        val texts = listOf("128", "1.2K", "12.6K")
        texts.forEachIndexed { index, text ->
            val label = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(label.top < initial[index].top + 24.dp)
        }
        for ((size, factor) in listOf(320.dp to 1f, 360.dp to 1.6f)) {
            runOnIdle {
                width.value = size
                scale.floatValue = factor
            }
            val stacked = bounds()
            texts.forEachIndexed { index, text ->
                val label = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue(label.top >= stacked[index].top + 34.dp)
            }
        }
        for (value in listOf(999, 1000, 999949, 999950, 999999, 1000000)) {
            runOnIdle { row.model.value = row.model.value.copy(status = popular.copy(reblogsCount = value)) }
            boost.assertIsFocused().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value.toString()))
            assertEquals(initial.map { it.left to it.right }, bounds().map { it.left to it.right })
        }
        onRoot().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(listOf("REBLOG"), row.events) }
    }

    @Test
    fun detailExposesExactNumbersEvenAtLargeScale() = render {
        val counts = listOf(Int.MAX_VALUE, 999950, 1234567)
        val row = StatusComponentPreview(
            post.copy(repliesCount = counts[0], reblogsCount = counts[1], favouritesCount = counts[2]),
            extendedInfo = true,
        )
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, 1.6f)) {
                TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
            }
        }
        counts.forEach { value ->
            val results = mutableListOf<TextLayoutResult>()
            onNodeWithText(value.toString(), useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> action(results) }
            assertFalse(results.single().hasVisualOverflow)
        }
    }

    @Test
    fun englishActionsFit() = render {
        checkActions("3d", listOf("2147.5M", "1.2M", "100K"), listOf("Reply", "Boost", "Add to favourites", "Share", "Post actions"))
    }

    @Test
    fun russianActionsFit() = render(Locale.forLanguageTag("ru")) {
        checkActions("3дн", listOf("2147,5М", "1,2М", "100К"), listOf("Ответить", "Сделать репост", "Добавить в избранное", "Поделиться", "Действия с публикацией"))
    }

    private fun ComposeUiTest.checkActions(time: String, compact: List<String>, labels: List<String>) {
        val counts = listOf(Int.MAX_VALUE, 1234567, 99999)
        val address = "a-very-long-local-username@long-community-name.example.org"
        val status = post.copy(
            account = post.account.copy(acct = address),
            repliesCount = counts[0], reblogsCount = counts[1], favouritesCount = counts[2],
            inReplyToAccountId = "3", mentions = listOf(StatusMention("3", "rider", "", address)),
        )
        val component = StatusComponentPreview(status, rebloggedBy = "Длинное имя автора · A very long display name")
        val width = mutableStateOf(320.dp)
        val scale = mutableFloatStateOf(1f)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, scale.floatValue)) {
                TackleTheme { StatusContent(component, Modifier.width(width.value)) }
            }
        }
        for (size in listOf(320, 360, 412)) {
            for (factor in listOf(1f, 1.6f)) {
                runOnIdle {
                    width.value = size.dp
                    scale.floatValue = factor
                }
                val handle = onNodeWithText("@$address", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
                val handleLayout = mutableListOf<TextLayoutResult>()
                onNodeWithText("@$address", useUnmergedTree = true)
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(handleLayout) }
                assertFalse(handleLayout.single().hasVisualOverflow)
                val date = onNodeWithText(time, useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(handle.left >= 64.dp && handle.right <= date.left && date.right <= size.dp)
                val buttons = labels.mapIndexed { index, label ->
                    val node = onNodeWithContentDescription(label).assertIsDisplayed().assertHasClickAction()
                        .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                    counts.getOrNull(index)?.let {
                        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, it.toString()))
                        val visible = compact[index]
                        val wrapped = visible.dropLast(1) + "\n" + visible.last()
                        node.assert(!hasText(visible)).assert(!hasText(wrapped))
                        val results = mutableListOf<TextLayoutResult>()
                        onNode(hasText(visible) or hasText(wrapped), useUnmergedTree = true).assertIsDisplayed()
                            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> action(results) }
                        assertFalse(results.single().hasVisualOverflow, "$size / $factor / $it")
                    }
                    node.getUnclippedBoundsInRoot()
                }
                assertTrue(buttons.first().left >= 0.dp && buttons.last().right <= size.dp)
                assertTrue(buttons.zipWithNext().all { (a, b) -> a.right <= b.left && a.top < b.bottom && b.top < a.bottom })
                val text = onNodeWithText(body, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertEquals(16.dp, text.left)
                assertTrue(text.bottom <= buttons.minOf { it.top })
            }
        }
    }

    private fun ComposeUiTest.assertOrder(vararg labels: String) {
        val bounds = labels.map { onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot() }
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.bottom <= b.top })
    }

    private inner class RecordingRow(
        preview: StatusComponentPreview = StatusComponentPreview(post),
    ) : StatusComponent by preview {
        override val model = MutableValue(preview.model.value)
        val events = mutableListOf<String>()
        override fun onStatusAction(action: StatusAction) { events += action.name }
        override fun onHistoryClick() { events += "history" }
        override fun onAuthorClick() { events += "author" }
        override fun onHashTagClick(hashTag: String) { events += hashTag }
        override fun onMentionClick(mention: String) { events += mention }
        override fun onStatusClick(quoted: Boolean) { events += "thread" }
        override fun onMenuRequest(visible: Boolean) {
            if (visible) events += "menu"
        }
        override fun onFilterToggle(action: FilterAction) { events += action.name }
        override fun onSpoilerExpandedChange(expanded: Boolean) {
            model.value = model.value.copy(spoilerExpandedOverride = expanded)
            if (expanded) events += "expand"
        }
    }
}

class SpoilerMotionTest {
    private class SpoilerRow(
        preview: StatusComponentPreview = StatusComponentPreview(
            StatusPreviewStubs.status.copy(spoilerText = "Spoiler", content = "Read #cycling", contentAsPlainText = "Read #cycling")
        ),
    ) : StatusComponent by preview {
        override val model = MutableValue(preview.model.value)
        override fun onSpoilerExpandedChange(expanded: Boolean) {
            model.value = model.value.copy(spoilerExpandedOverride = expanded)
        }
    }

    @Test
    fun spoilerClipsTranslatedBodyWhileRetiringItsSemanticsAndReversesInPlace() = render {
        val row = SpoilerRow()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalReduceMotion provides false) {
                TackleTheme { StatusContent(row) }
            }
        }
        val toggle = onNodeWithText("Spoiler")
        fun actionsTop() = onNodeWithContentDescription("Reply").getUnclippedBoundsInRoot().top
        val closed = actionsTop()
        toggle.requestFocus()
        mainClock.autoAdvance = false
        toggle.performClick()
        mainClock.advanceTimeBy(80)
        val opening = actionsTop()
        mainClock.advanceTimeBy(200)
        assertTrue(closed < opening && opening < actionsTop())
        row.model.value = row.model.value.copy(translationInProgress = true)
        mainClock.advanceTimeBy(80)
        val translated = "Un texto con #enlace"
        row.model.value = row.model.value.copy(
            translationInProgress = false,
            translation = Translation(translated, "en", "es", "Test provider"),
            translationDisplayed = true,
        )
        mainClock.advanceTimeBy(250)
        val open = actionsTop()
        onNodeWithText(translated, useUnmergedTree = true).assertIsDisplayed()
        toggle.performClick()
        mainClock.advanceTimeBy(64)
        toggle.assertIsFocused()
        onNodeWithText(translated, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Test provider", substring = true, useUnmergedTree = true).assertDoesNotExist()
        val closing = actionsTop()
        assertTrue(closed < closing && closing < open)
        toggle.performClick()
        mainClock.advanceTimeBy(240)
        assertEquals(open, actionsTop())
        toggle.performClick()
        mainClock.advanceTimeBy(240)
        assertEquals(closed, actionsTop())
    }

    @Test
    fun lateTranslationNeverRevealsSpoilerOrSurvivesFilter() = render {
        val row = SpoilerRow()
        val longText = "Long story ".repeat(300)
        row.model.value = row.model.value.copy(
            spoilerExpandedOverride = true,
            translationInProgress = true,
            status = row.model.value.status.copy(content = longText, contentAsPlainText = longText),
        )
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalReduceMotion provides false) {
                TackleTheme { StatusContent(row, Modifier.verticalScroll(rememberScrollState())) }
            }
        }
        mainClock.autoAdvance = false
        onNodeWithText("Spoiler").performClick()
        mainClock.advanceTimeByFrame()
        row.model.value = row.model.value.copy(
            translationInProgress = false, translationDisplayed = true,
            translation = Translation("Private translation", "en", "es", "Test"),
        )
        mainClock.advanceTimeBy(32)
        onNodeWithText("Long story", substring = true, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Private translation", useUnmergedTree = true).assertDoesNotExist()
        val filter = Filter("1", "Sports", emptyList(), null, FilterAction.HIDE, emptyList(), emptyList())
        row.model.value = row.model.value.copy(filters = listOf(FilterResult(filter, emptyList(), emptyList())))
        mainClock.advanceTimeByFrame()
        onNodeWithText("Spoiler", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("Reply").assertDoesNotExist()
    }
}

class PostMetadataTest {
    private val post = StatusPreviewStubs.status.copy(editedAt = null, editedAtPretty = null)

    @Test
    fun compactHeaderCentersBothLinesOnAvatarRegardlessOfHistoryAndBookmark() = render {
        val status = mutableStateOf(post)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { StatusContent(StatusComponentPreview(status.value)) }
            }
        }
        fun bounds(label: String) = onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
        for (edited in listOf(false, true)) {
            for (bookmarked in listOf(false, true)) {
                runOnIdle { status.value = post.copy(editedAt = post.createdAt.takeIf { edited }, bookmarked = bookmarked) }
                val avatar = onNodeWithTag("status-avatar", useUnmergedTree = true).getUnclippedBoundsInRoot()
                val name = bounds(post.account.displayName)
                val address = bounds("@${post.account.acct}")
                val time = bounds("3d")
                assertTrue(address.top - name.bottom in 0.dp..2.dp)
                val centerDelta = (name.top - avatar.top + address.bottom - avatar.bottom) / 2f
                assertTrue(kotlin.math.abs(centerDelta.value) <= 2f, "Text center offset $centerDelta")
                assertTrue(name.top >= avatar.top - 1.dp && address.bottom <= avatar.bottom + 1.dp)
                assertTrue(kotlin.math.abs((address.top - time.top).value) <= 2f)
                if (edited) {
                    val label = bounds("Edits")
                    assertTrue(time.top - label.bottom in 0.dp..3.dp, "$label vs $time")
                    if (!bookmarked) assertEquals(label.right, time.right)
                }
            }
        }
    }

    @Test
    fun bookmarkFollowsEditsAndSitsAboveTime() = render {
        showPost(StatusComponentPreview(post.copy(editedAt = post.createdAt, bookmarked = true)))
        val edits = onNodeWithText("Edits").getUnclippedBoundsInRoot()
        val icon = onNodeWithContentDescription("Bookmarked", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val time = onNodeWithText("3d", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(edits.right <= icon.left && edits.right - edits.left >= 48.dp)
        assertTrue(icon.bottom <= time.top)
        assertTrue(kotlin.math.abs((icon.left + icon.right - time.left - time.right).value) <= 1f)
    }

    @Test
    fun bookmarkCentersAboveLongTimeWithoutEdits() {
        for (ru in listOf(false, true)) render(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
            val row = StatusComponentPreview(post.copy(bookmarked = true, createdAtShort = ShortDateUnit.Now))
            setContent {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, 1.6f)) {
                    TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
                }
            }
            val icon = onNodeWithContentDescription(if (ru) "В закладках" else "Bookmarked", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val time = onNodeWithText(if (ru) "сейчас" else "now", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(icon.bottom <= time.top)
            assertTrue(kotlin.math.abs((icon.left + icon.right - time.left - time.right).value) <= 1f)
        }
    }

    @Test
    fun longNameAndEditsFitBesideBookmarkedLongTime() {
        for (ru in listOf(false, true)) render(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
            val name = "Очень длинное имя автора · Another very long display name"
            val row = StatusComponentPreview(post.copy(
                account = post.account.copy(displayName = name), bookmarked = true,
                editedAt = post.createdAt, createdAtShort = ShortDateUnit.Now,
            ))
            setContent {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(1f, 1.6f)) {
                    TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
                }
            }
            val results = mutableListOf<TextLayoutResult>()
            onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertFalse(results.single().hasVisualOverflow)
            val edits = onNodeWithText(if (ru) "Правки" else "Edits").assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
            val icon = onNodeWithContentDescription(if (ru) "В закладках" else "Bookmarked", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val time = onNodeWithText(if (ru) "сейчас" else "now", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(edits.right <= icon.left)
            assertTrue(icon.bottom <= time.top)
            assertTrue(kotlin.math.abs((icon.left + icon.right - time.left - time.right).value) <= 1f)
        }
    }
}

private fun ComposeUiTest.showPost(row: StatusComponent) {
    setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) { TackleTheme { StatusContent(row) } }
    }
}

private fun render(locale: Locale = Locale.ENGLISH, block: ComposeUiTest.() -> Unit) {
    val previous = Locale.getDefault()
    try {
        Locale.setDefault(locale)
        runSkikoComposeUiTest(size = Size(480f, 1024f), density = Density(1f)) { block() }
    } finally {
        Locale.setDefault(previous)
    }
}

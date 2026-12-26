@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.PollOption
import com.sedsoftware.tackle.domain.model.TranslatedPoll
import com.sedsoftware.tackle.domain.model.TranslatedPollOption
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatusPollTest {
    private val source = StatusPreviewStubs.statusWithPollNotVoted
    private val poll = checkNotNull(source.poll).copy(
        options = listOf(PollOption("North", 3), PollOption("South", 9)),
        multiple = false, votesCount = 12, votersCount = null, emojis = emptyList(),
    )
    private val results = poll.copy(voted = true, ownVotes = listOf(0))
    private val loading = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)
    private val own = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Your choice")
    private val submissions = mutableListOf<List<Int>>()
    private var immediateResult: Poll? = null
    private var confirmation: ((Poll) -> Unit)? = null
    private var refreshes = 0
    private val preview = StatusComponentPreview(
        source.copy(poll = poll, content = "", contentAsPlainText = "", account = source.account.copy(avatar = "")),
    )
    private val component = object : StatusComponent by preview {
        override val model = MutableValue(preview.model.value)

        override fun onStatusClick(quoted: Boolean) = error("Poll interaction opened the post")

        override fun onPollSelect(index: Int, multiselect: Boolean) {
            val current = checkNotNull(model.value.status.poll)
            assertEquals(current.multiple, multiselect)
            val choices = when {
                !multiselect -> listOf(index)
                index in current.ownVotes -> current.ownVotes - index
                else -> current.ownVotes + index
            }
            update(current.copy(ownVotes = choices))
        }

        override fun onVoteClick() {
            submissions += checkNotNull(model.value.status.poll).ownVotes
            model.value = model.value.copy(pollInProgress = true, pollSubmitting = true, pollFailed = false)
            immediateResult?.let {
                update(it)
                confirmation?.invoke(it)
            }
        }

        override fun observeVote(observer: (Poll) -> Unit): Cancellation {
            confirmation = observer
            return Cancellation { confirmation = null }
        }

        override fun onRefreshPollClick() {
            refreshes++
            model.value = model.value.copy(pollInProgress = true, pollFailed = false)
        }

        fun update(value: Poll, failed: Boolean = false) {
            model.value = model.value.copy(
                status = model.value.status.copy(poll = value),
                pollInProgress = false, pollSubmitting = false, pollFailed = failed,
            )
        }
    }

    @Test
    fun immediateVoteShowsNumbersBeforeBothFillsFinish() = render(reduced = false) {
        immediateResult = results
        onNodeWithText("North").performClick()
        mainClock.autoAdvance = false
        onNodeWithText("Vote").performClick()
        mainClock.advanceTimeByFrame()
        onNodeWithText("North").assert(own and hasText("25%"))
        onNodeWithText("South").assert(hasText("75%"))
        val start = filledWidths()
        mainClock.advanceTimeBy(64)
        val middle = filledWidths()
        mainClock.advanceTimeBy(240)
        val end = filledWidths()
        for (i in end.indices) {
            assertTrue(start[i] < middle[i] && middle[i] < end[i], "Fill changed from $start through $middle to $end")
        }
        runOnIdle { component.update(results.copy(ownVotes = listOf(1))) }
        mainClock.advanceTimeByFrame()
        assertEquals(end, filledWidths())
    }

    @Test
    fun retryAfterMountingDuringSubmissionGetsItsOwnConfirmation() {
        component.model.value = component.model.value.copy(pollSubmitting = true, pollInProgress = true)
        render(reduced = false) {
            waitForIdle()
            runOnIdle { component.update(poll, failed = true) }
            onNodeWithText("North").performClick()
            immediateResult = results
            mainClock.autoAdvance = false
            onNodeWithText("Vote").performClick()
            mainClock.advanceTimeByFrame()
            val first = filledWidths()
            mainClock.advanceTimeBy(320)
            assertTrue(filledWidths().first() > first.first())
        }
    }

    @Test
    fun reducedMotionAndSynchronizedUpdatesHaveFinalFillsImmediately() {
        for (reduced in listOf(true, false)) {
            component.update(poll)
            render(reduced = reduced) {
                onNodeWithText("North").performClick()
                mainClock.autoAdvance = false
                if (reduced) {
                    immediateResult = results
                    onNodeWithText("Vote").performClick()
                } else {
                    runOnIdle { component.update(results) }
                }
                mainClock.advanceTimeByFrame()
                val first = filledWidths()
                assertTrue(first.first() > 0 && first.last() > first.first())
                mainClock.advanceTimeBy(320)
                assertEquals(first, filledWidths())
            }
        }
    }

    private fun ComposeUiTest.filledWidths(): List<Int> = listOf("North", "South").map { title ->
        val pixels = onNodeWithText(title).captureToImage().toPixelMap()
        // Sample above the labels, clear of the rounded corners and the outline.
        (16 until pixels.width - 16).count { pixels[it, 4] != pixels[pixels.width - 16, 4] }
    }

    @Test
    fun bothPollChoiceKindsKeepRippleInsideTheBorderedRow() = render {
        for (multiple in listOf(false, true)) {
            runOnIdle { component.update(poll.copy(multiple = multiple)) }
            val option = onNodeWithText(if (multiple) "South" else "North")
            val idle = option.captureToImage().toPixelMap()
            mainClock.autoAdvance = false
            option.performTouchInput { down(center) }
            mainClock.advanceTimeBy(500)
            val held = option.captureToImage().toPixelMap()
            option.performTouchInput { up() }
            mainClock.autoAdvance = true
            val x = idle.width / 2
            assertTrue(idle[x, idle.height / 2] != held[x, idle.height / 2])
            assertEquals(idle[x, 0], held[x, 0])
            assertEquals(idle[x, idle.height - 1], held[x, idle.height - 1])
            mainClock.advanceTimeBy(500)
        }
    }

    @Test
    fun radioRowsOwnTheirEntireHitAreaAndOnlyVoteSubmits() = render {
        val first = onNodeWithText("North")
        val second = onNodeWithText("South")
        val button = onNodeWithText("Vote")
        button.assertIsNotEnabled()
        val upper = first.assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val lower = second.assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertTrue(upper.bottom <= lower.top)
        first.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .performTouchInput { click(Offset(center.x, height - 1f)) }
        first.assertIsSelected()
        second.performTouchInput { click(Offset(center.x, 1f)) }
        first.assertIsNotSelected()
        second.assertIsSelected()
        first.requestFocus().performKeyInput { pressKey(Key.Spacebar) }
        first.assertIsSelected()
        second.requestFocus().performKeyInput { pressKey(Key.Enter) }
        second.assertIsSelected()
        runOnIdle { assertTrue(submissions.isEmpty()) }
        button.requestFocus().performKeyInput { keyDown(Key.Spacebar) }
        first.requestFocus().performKeyInput { keyUp(Key.Spacebar) }
        runOnIdle { assertTrue(submissions.isEmpty()) }
        button.requestFocus().performKeyInput { pressKey(Key.Enter) }
        button.assertIsNotEnabled().assert(loading).performTouchInput { click() }
        button.performKeyInput { pressKey(Key.Enter) }
        first.assertIsNotEnabled().performTouchInput { click() }
        onNodeWithText("Refresh poll").assertIsNotEnabled()
        runOnIdle {
            assertEquals(listOf(listOf(1)), submissions)
            component.update(checkNotNull(component.model.value.status.poll), failed = true)
        }
        onNodeWithText("Could not update poll. Try again.").assertIsDisplayed()
        second.assertIsSelected()
        button.assertIsEnabled().requestFocus().performKeyInput { pressKey(Key.Spacebar) }
        runOnIdle { assertEquals(listOf(listOf(1), listOf(1)), submissions) }
    }

    @Test
    fun deadlineClosesMountedBallotWithoutMarkingTheDraftAsConfirmed() = render {
        runOnIdle {
            component.update(poll.copy(ownVotes = listOf(0), expiresAtEpochMillis = System.currentTimeMillis() + 10_000))
        }
        onNodeWithText("Vote").assertIsEnabled()
        mainClock.advanceTimeBy(10_100L)
        onNodeWithText("Vote").assertDoesNotExist()
        onNodeWithText("Poll completed").assertIsDisplayed()
        onNodeWithText("North").assert(!own).assert(!hasClickAction()).assert(hasText("25%"))
        runOnIdle { assertTrue(submissions.isEmpty()) }
    }

    @Test
    fun malformedDraftCannotBeSubmitted() = render {
        for (invalid in listOf(
            poll.copy(ownVotes = listOf(-1)),
            poll.copy(ownVotes = listOf(0, 1)),
            poll.copy(multiple = true, ownVotes = listOf(1, 1)),
            poll.copy(multiple = true, ownVotes = listOf(2)),
        )) {
            runOnIdle { component.update(invalid) }
            onNodeWithText("Vote").assertIsNotEnabled().performTouchInput { click() }
        }
        runOnIdle { assertTrue(submissions.isEmpty()) }
    }

    @Test
    fun checkboxMarkLabelAndKeyboardToggleIndependently() = render {
        runOnIdle { component.update(poll.copy(multiple = true)) }
        val first = onNodeWithText("North")
        val second = onNodeWithText("South")
        first.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .performTouchInput { click(Offset(20f, center.y)) }
        onNodeWithText("South", useUnmergedTree = true).performTouchInput { click() }
        first.assertIsOn()
        second.assertIsOn()
        first.requestFocus().performKeyInput { pressKey(Key.Spacebar) }
        first.assertIsOff()
        second.assertIsOn()
        first.performKeyInput { pressKey(Key.Enter) }
        first.assertIsOn()
        runOnIdle { assertTrue(submissions.isEmpty()) }
        val vote = onNodeWithText("Vote")
        vote.performTouchInput { click() }
        vote.assert(loading).performTouchInput { click() }
        runOnIdle { assertEquals(listOf(listOf(1, 0)), submissions) }
    }

    @Test
    fun resultsGroupExactNumbersWithTheirLabelAndMarkOnlyMyNonLeadingChoice() = render {
        runOnIdle { component.update(results) }
        onNodeWithText("Vote").assertDoesNotExist()
        val upper = onNodeWithText("North").assert(own).assert(!hasClickAction())
            .assert(hasText("25%") and hasText("3")).assertHeightIsAtLeast(40.dp).getUnclippedBoundsInRoot()
        val lower = onNodeWithText("South").assert(!own).assert(!hasClickAction())
            .assert(hasText("75%") and hasText("9")).assertHeightIsAtLeast(40.dp).getUnclippedBoundsInRoot()
        assertEquals(4.dp, lower.top - upper.bottom)
        listOf("25%", "3", "75%", "9", "Votes: 12").forEach { onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed() }
        val refresh = onNodeWithText("Refresh poll")
        refresh.performClick()
        refresh.assert(loading).assertIsNotEnabled().performTouchInput { click() }
        runOnIdle {
            assertEquals(1, refreshes)
            component.update(results, failed = true)
        }
        onNodeWithText("North").assert(own)
        refresh.assertIsEnabled().performClick()
        runOnIdle {
            assertEquals(2, refreshes)
            component.update(poll.copy(expired = true, options = listOf(PollOption("North", 6), PollOption("South", 6))))
        }
        onNodeWithText("Vote").assertDoesNotExist()
        for (label in listOf("North", "South")) {
            onNodeWithText(label).assert(!own).assert(hasText("50%") and hasText("6"))
        }
    }

    @Test
    fun multipleUsesParticipantsAndNeverInfersMissingVoters() = render {
        val multi = results.copy(
            multiple = true, votersCount = 5, votesCount = 7,
            options = listOf(PollOption("North", 3), PollOption("South", 4)),
        )
        runOnIdle { component.update(multi) }
        onNodeWithText("Voters: 5 · Votes: 7").assertIsDisplayed()
        onNodeWithText("North").assert(hasText("60%") and hasText("3"))
        onNodeWithText("South").assert(hasText("80%") and hasText("4"))
        runOnIdle { component.update(multi.copy(votersCount = null)) }
        onNodeWithText("Votes: 7").assertIsDisplayed()
        onNodeWithText("Voters:", substring = true).assertDoesNotExist()
        onNodeWithText("%", substring = true).assertDoesNotExist()
        onNodeWithText("North").assert(hasText("3"))
        onNodeWithText("South").assert(hasText("4"))
    }

    @Test
    fun missingSingleTotalDoesNotBecomeZeroOrTheSumOfOptions() = render {
        runOnIdle { component.update(results.copy(votesCount = null)) }
        onNodeWithText("Votes:", substring = true).assertDoesNotExist()
        onNodeWithText("%", substring = true).assertDoesNotExist()
        onNodeWithText("North").assert(hasText("3"))
        onNodeWithText("South").assert(hasText("9"))
    }

    @Test
    fun knownZeroIsDistinctFromHiddenOrMissingCounts() = render {
        val empty = poll.copy(expired = true, votesCount = 0, options = listOf(PollOption("North", 0), PollOption("South", 0)))
        runOnIdle { component.update(empty) }
        for (label in listOf("North", "South")) {
            onNodeWithText(label).assert(hasText("0%") and hasText("0")).assert(!own)
        }
        val missing = results.copy(options = listOf(PollOption("North", null), PollOption("South", 9)))
        for (hidden in listOf(results.copy(hideTotals = true), missing)) {
            runOnIdle { component.update(hidden) }
            onNodeWithText("Results hidden").assertIsDisplayed()
            onNodeWithText("North").assert(own)
            for (text in listOf("0", "3", "9", "Votes: 12")) {
                onNodeWithText(text, useUnmergedTree = true).assertDoesNotExist()
            }
            onNodeWithText("%", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun englishTranslationWraps() = render(scale = 1.6f) {
        checkTranslation("I would prefer a morning ride through the forest with a longer stop by the river")
    }

    @Test
    fun russianTranslationWraps() = render(Locale.forLanguageTag("ru"), scale = 1.6f) {
        checkTranslation("Я предпочитаю утреннюю поездку по лесу с долгой остановкой на берегу реки")
    }

    private fun ComposeUiTest.checkTranslation(title: String) {
        val options = listOf(TranslatedPollOption(title), TranslatedPollOption("Other"))
        val translation = Translation("", "es", Locale.getDefault().language, "Test", poll = TranslatedPoll(poll.id, options))
        val unrelated = translation.copy(poll = TranslatedPoll("other", options))
        runOnIdle { component.model.value = component.model.value.copy(translation = unrelated, translationDisplayed = true) }
        onNodeWithText(title).assertDoesNotExist()
        onNodeWithText(poll.options.first().title).assertIsDisplayed()
        runOnIdle { component.model.value = component.model.value.copy(translation = translation, translationDisplayed = true) }
        for (state in listOf(poll, results)) {
            runOnIdle { component.update(state) }
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(title, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.single().lineCount > 1)
            assertFalse(layouts.single().hasVisualOverflow)
            val frame = onNodeWithText(title).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(frame.left >= 0.dp && frame.right <= 320.dp && frame.bottom - frame.top > 48.dp)
            assertTrue(frame.bottom <= onNodeWithText("Other").getUnclippedBoundsInRoot().top)
        }
    }

    private fun render(locale: Locale = Locale.ENGLISH, scale: Float = 1f, reduced: Boolean = true, block: ComposeUiTest.() -> Unit) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(320f, 1600f), density = Density(1f)) {
                setContent {
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalDensity provides Density(1f, scale),
                        LocalReduceMotion provides reduced,
                    ) {
                        TackleTheme { StatusContent(component, Modifier.width(320.dp)) }
                    }
                }
                block()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}

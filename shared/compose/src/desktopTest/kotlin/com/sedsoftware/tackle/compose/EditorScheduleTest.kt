@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleFields
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleSelector
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Status
import java.util.Locale
import com.sedsoftware.tackle.root.WindowClose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

class EditorScheduleTest : PostCommandsFixture() {
    private val scheduled = mutableListOf<NewStatusBundle>()
    private val immediate = mutableListOf<NewStatusBundle>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun sendStatusScheduled(bundle: NewStatusBundle): ScheduledStatus {
            scheduled += bundle
            error("Offline")
        }

        override suspend fun sendStatus(bundle: NewStatusBundle): Status {
            immediate += bundle
            error("Offline")
        }
    }

    @Test
    fun unappliedScheduleProtectsEvenAnEmptyEditor() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:tool:SCHEDULE").performClick()
        onNodeWithTag("schedule:time").performTextReplacement("bad")
        runOnIdle { root.windowClose.request { error("lost schedule") } }
        onNodeWithText("Stay").assertIsFocused().performClick()
        onNodeWithTag("schedule:cancel").performScrollTo().performClick()
        var exits = 0
        runOnIdle {
            root.windowClose.request { exits++ }
            assertEquals(1, exits)
            assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value)
            assertTrue(immediate.isEmpty() && scheduled.isEmpty())
        }
    }

    @Test
    fun staleActionsNeverSwitchPublicationModeAndOnlyIdenticalRetriesReuseTheKey() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:input").performTextInput("Draft")
        val publish = onNodeWithContentDescription("Publish").action()
        val tool = onNodeWithTag("editor:tool:SCHEDULE")
        val apply = onNodeWithTag("schedule:apply")
        val tomorrow = onNodeWithTag("schedule:tomorrow")
        val edit = onNodeWithTag("schedule:edit")
        val schedule = onNodeWithContentDescription("Schedule")
        val time = onNodeWithTag("schedule:time")
        tool.performClick()
        tomorrow.performClick()
        apply.performScrollTo().performClick()
        val original = schedule.action()
        runOnIdle { publish() }
        edit.performClick()
        time.performTextReplacement("11:37")
        apply.performScrollTo().performClick()
        val replacement = schedule.action()
        runOnIdle { original() }
        onNodeWithTag("schedule:reset").performClick()
        runOnIdle { replacement() }
        runOnIdle {
            assertTrue(immediate.isEmpty())
            assertTrue(scheduled.isEmpty())
        }
        tool.performClick()
        tomorrow.performClick()
        apply.performScrollTo().performClick()
        repeat(2) {
            schedule.assertIsEnabled().performClick()
            waitForIdle()
        }
        edit.performClick()
        time.performTextReplacement("11:37")
        apply.performScrollTo().performClick()
        schedule.performClick()
        runOnIdle {
            assertTrue(immediate.isEmpty())
            assertEquals(3, scheduled.size)
            val (first, retry, changed) = scheduled
            assertEquals(first, retry)
            assertEquals(first.idempotencyKey, retry.idempotencyKey)
            assertNotEquals(first.scheduledAt, changed.scheduledAt)
            assertEquals(first.copy(scheduledAt = changed.scheduledAt), changed)
            assertNotEquals(first.idempotencyKey, changed.idempotencyKey)
        }
    }

    @Test
    fun keyboardReachesTheClippedSundayColumnWithoutReducingTargets() = runComposeUiTest {
        var result: LocalDateTime? = null
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                TackleTheme {
                    Box(Modifier.width(320.dp)) {
                        ScheduleSelector(
                            ScheduleFields(LocalDate.parse("2026-12-25"), "09:27"), TimeZone.UTC,
                            "Apply", {}, { result = it }, fixedNow = Instant.parse("2026-12-25T08:00:00Z"),
                            calendarInitiallyOpen = true,
                        )
                    }
                }
            }
        }
        onNodeWithTag("schedule:2026-12-25").requestFocus().key(Key.Tab)
        onNodeWithTag("schedule:2026-12-26").assertIsFocused().key(Key.Tab)
        onNodeWithTag("schedule:2026-12-27").assertIsFocused()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).key(Key.Enter)
        onNodeWithTag("schedule:date").assertIsFocused()
        onNodeWithTag("schedule:apply").performScrollTo().performClick()
        runOnIdle { assertEquals(LocalDateTime.parse("2026-12-27T09:27"), result) }
    }

    @Test
    fun defaultsAndPresetsCrossTheLocalYearBoundary() {
        val now = Instant.parse("2026-12-31T14:55:00Z")
        val zone = TimeZone.of("Asia/Tokyo")
        val tomorrow = LocalDate.parse("2027-01-01")
        assertEquals(ScheduleFields(tomorrow, "00:10"), ScheduleFields.initial(now, zone, null))
        assertEquals(ScheduleFields(tomorrow, "00:55"), ScheduleFields.hour(now, zone))
        assertEquals(ScheduleFields(tomorrow, "09:00"), ScheduleFields.tomorrow(now, zone))
        assertEquals(ScheduleFields(LocalDate.parse("2026-12-31"), "15:10"), ScheduleFields.initial(now, TimeZone.UTC, null))
        assertEquals(ScheduleFields(tomorrow, "00:55"), ScheduleFields.initial(now, zone, Instant.parse("2026-12-31T15:55:00Z")))
        for (invalid in listOf("", "24:00", "09:60", "9:", "090", "00:00:00")) {
            assertNull(ScheduleFields(tomorrow, invalid).local())
        }
    }

    @Test
    fun calendarAndTimeAreIndependentAndRespectTheFiveMinuteBoundary() = runComposeUiTest {
        val now = Instant.parse("2026-12-30T23:55:00Z")
        var result: LocalDateTime? = null
        setContent {
            TackleTheme {
                ScheduleSelector(
                    ScheduleFields(LocalDate.parse("2026-12-30"), "23:58"), TimeZone.UTC,
                    "Apply", {}, { result = it }, fixedNow = now,
                )
            }
        }
        val apply = onNodeWithTag("schedule:apply")
        apply.assertIsNotEnabled()
        onNodeWithTag("schedule:date").performClick()
        onNodeWithTag("schedule:2026-12-29").assertIsNotEnabled()
        onNodeWithTag("schedule:2026-12-31").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("schedule:date").assertIsFocused()
        val time = onNodeWithTag("schedule:time")
        time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("23:58")))
        time.performTextReplacement("00:00")
        apply.performScrollTo().assertIsEnabled().performClick()
        runOnIdle { assertEquals(LocalDateTime.parse("2026-12-31T00:00"), result) }
    }

    @Test
    fun narrowSheetIsEditableAndRestoresFocusAcrossApplyCancelAndReset() {
        for (ru in listOf(true, false)) {
            for (dark in listOf(true, false)) {
                mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) {
                    onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                    val field = onNodeWithTag("editor:input")
                    field.performTextInput("Draft")
                    val tool = onNodeWithTag("editor:tool:SCHEDULE")
                    tool.requestFocus().key(Key.Enter)
                    val date = onNodeWithTag("schedule:date")
                    date.assertIsFocused().assertHeightIsAtLeast(48.dp)
                        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                    val time = onNodeWithTag("schedule:time")
                    time.performTextReplacement("24:01")
                    time.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
                    val apply = onNodeWithTag("schedule:apply")
                    apply.performScrollTo().assertIsNotEnabled()
                    onNodeWithTag("schedule:tomorrow").performScrollTo().performClick()
                    time.performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("09:00")))
                    time.performTextReplacement("09:27")
                    date.performScrollTo().performClick()
                    onNodeWithContentDescription(if (ru) "Следующий месяц" else "Next month")
                        .performScrollTo().performClick()
                    val day = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date + DatePeriod(days = 1)
                    val first = LocalDate(day.year, day.monthNumber, 1) + DatePeriod(months = 1)
                    val sunday = first + DatePeriod(days = 6 - first.dayOfWeek.ordinal)
                    val cell = onNodeWithTag("schedule:$sunday").performScrollTo()
                    cell.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                    val bounds = cell.fetchSemanticsNode().boundsInRoot
                    assertTrue(bounds.width >= 48 && bounds.height >= 48, bounds.toString())
                    cell.performTouchInput { click() }
                    date.assertIsFocused()
                    time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("09:27")))
                    apply.performScrollTo().assertIsEnabled().assertIsDisplayed().performClick()
                    val edit = onNodeWithTag("schedule:edit")
                    edit.assertIsFocused().assertHeightIsAtLeast(48.dp)
                    onNodeWithContentDescription(if (ru) "Запланировать" else "Schedule").assertIsDisplayed()
                    edit.performClick()
                    time.performTextReplacement("10:30")
                    onNodeWithTag("schedule:cancel").performScrollTo().performClick()
                    edit.assertIsFocused().key(Key.Enter)
                    time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("09:27")))
                    time.requestFocus().key(Key.Escape)
                    edit.assertIsFocused()
                    onNodeWithTag("schedule:reset").assertHeightIsAtLeast(48.dp).performClick()
                    edit.assertDoesNotExist()
                    tool.assertIsFocused()
                    onNodeWithContentDescription(if (ru) "Опубликовать" else "Publish").assertIsDisplayed()
                    field.assertTextEquals("Draft")
                }
            }
        }
    }

    @Test
    fun backClosesTheSheetBeforeTheEditorAndAnOldApplyCannotChangeIt() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        val trigger = onNodeWithTag("editor:tool:SCHEDULE")
        trigger.performClick()
        onNodeWithTag("schedule:tomorrow").performClick()
        val stale = onNodeWithTag("schedule:apply").action()
        val date = onNodeWithTag("schedule:date")
        date.performClick()
        date.requestFocus().key(Key.Back)
        trigger.assertIsFocused().performClick()
        runOnIdle { stale() }
        date.assertIsFocused()
        onNodeWithTag("schedule:tomorrow").performClick()
        onNodeWithTag("schedule:apply").performScrollTo().performClick()
        runOnIdle { root.windowClose.request { error("Schedule alone makes the editor dirty") } }
        onNodeWithText("Stay").assertIsFocused().performClick()
    }
}

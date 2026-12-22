package com.sedsoftware.tackle.editor.integration

import kotlinx.coroutines.flow.MutableStateFlow
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent.Draft
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.domain.model.Instance
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class EditorLimitTest : EditorTestSession() {

    @Test
    fun liveReductionBlocksCurrentDraftAndRecoveryKeepsItsSelection() = runTest {
        val cache = MutableStateFlow(Instances.instanceInfo)
        everySuspend { database.getCachedInstanceInfo() } returns cache
        val editor = createEditor(null, direct = true)
        editor.onTextInput("@jo test", 6 to 1)
        for (limit in listOf(7, 8)) {
            val config = Instances.instanceConfig.copy(statuses = Instance.Config.Statuses(maxCharacters = limit))
            cache.value = Instances.instanceInfo.copy(config = config)
            assertThat(editor.model.value.statusCharactersLeft).isEqualTo(limit - 8)
            assertThat(editor.model.value.statusTextSelection).isEqualTo(6 to 1)
            assertThat(editor.header.model.value.sendButtonAvailable).isEqualTo(limit == 8)
            editor.onSendButtonClick()
            verifySuspend(exactly(if (limit == 8) 1 else 0)) { api.sendStatus(any()) }
        }
    }

    @Test
    fun closeDecisionUsesTheDraftEvenWhenSendingIsUnavailable() {
        assertThat(component.draftForClose {}).isEqualTo(Draft.Clean)
        component.onTextInput(" ".repeat(501), 1 to 1)
        assertThat(component.draftForClose {}).isEqualTo(Draft.Changed)
        component.onTextInput("", 0 to 0)
        assertThat(component.draftForClose {}).isEqualTo(Draft.Clean)
        component.onWarningButtonClick()
        component.warning.onTextInput("Draft")
        component.onWarningButtonClick()
        assertThat(component.draftForClose {}).isEqualTo(Draft.Changed)
        component.warning.resolveDisable(requireNotNull(component.warning.model.value.disableRequest), false)
        component.warning.onClearTextInput()
        assertThat(component.draftForClose {}).isEqualTo(Draft.Clean)
    }

    @Test
    fun lateLimitRecountsUnmodifiedInputAndRoundsWarningThresholdUp() = runTest {
        val ready = CompletableDeferred<Unit>()
        val config = Instances.instanceConfig
        val small = config.copy(statuses = Instance.Config.Statuses(maxCharacters = 11))
        everySuspend { database.getCachedInstanceInfo() } returns flow {
            ready.await()
            emit(Instances.instanceInfo.copy(config = small))
        }
        val editor = createEditor(null, direct = true)
        val text = "@jo " + "😀".repeat(8)
        val selection = text.length to 4
        editor.onTextInput(text, selection)
        assertThat(editor.model.value.statusCharactersLimit).isEqualTo(-1)
        assertThat(editor.model.value.statusCharactersNearLimit).isFalse()
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        ready.complete(Unit)
        assertThat(editor.model.value.statusCharactersLimit).isEqualTo(11)
        assertThat(editor.model.value.statusCharactersLeft).isEqualTo(-1)
        assertThat(editor.model.value.statusText).isEqualTo(text)
        assertThat(editor.model.value.statusTextSelection).isEqualTo(selection)
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }

        for (left in listOf(3, 2, 0)) {
            val revised = "@jo " + "😀".repeat(7 - left)
            editor.onTextInput(revised, revised.length to revised.length)
            assertThat(editor.model.value.statusCharactersLeft).isEqualTo(left)
            assertThat(editor.model.value.statusCharactersNearLimit).isEqualTo(left <= 2)
            assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        }
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.status == text.dropLast(2) }) }
    }

    @Test
    fun scheduledQuoteKeepsTargetAndScheduleAcrossLimitRecovery() = runTest {
        val config = Instances.instanceConfig
        val large = config.copy(mastodonApiVersion = 7, statuses = Instance.Config.Statuses(maxCharacters = 5000))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = large))
        val target = QuoteTarget("42", "alex", StatusVisibility.PUBLIC, manual = false)
        val editor = createEditor(null, quoteTarget = target)
        editor.onScheduleDateSelect(4_102_444_800_000L)
        editor.onScheduleTimeSelect(12, 0, true)
        for (left in listOf(51, 50, -1, 0)) {
            val text = "ж".repeat(5000 - left)
            editor.onTextInput(text, text.length to text.length)
            assertThat(editor.model.value.statusCharactersLeft).isEqualTo(left)
            assertThat(editor.model.value.statusCharactersNearLimit).isEqualTo(left in 0..50)
            assertThat(editor.header.model.value.sendButtonAvailable).isEqualTo(left >= 0)
            if (left < 0) {
                editor.onSendButtonClick()
                verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
            }
        }
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(1)) {
            api.sendStatusScheduled(matching { it.quotedStatusId == target.id && it.status == "ж".repeat(5000) })
        }
    }

    @Test
    fun visibleWarningCountsAgainstBodyLimitAndPollSurvivesCorrection() = runTest {
        val text = "x".repeat(Instances.instanceConfig.statuses.maxCharacters)
        component.onTextInput(text, text.length to text.length)
        component.onPollButtonClick()
        val options = component.poll.model.value.options
        component.poll.onTextInput(options.first().id, "Yes")
        component.poll.onTextInput(options.last().id, "No")
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.onWarningButtonClick()
        component.warning.onTextInput("⚠️")
        assertThat(component.model.value.statusCharactersLeft).isEqualTo(-1)
        assertThat(component.header.model.value.sendButtonAvailable).isFalse()
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        component.onWarningButtonClick()
        component.warning.resolveDisable(requireNotNull(component.warning.model.value.disableRequest), true)
        assertThat(component.model.value.statusCharactersLeft).isEqualTo(0)
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.onWarningButtonClick()
        val corrected = text.dropLast(1)
        component.onTextInput(corrected, corrected.length to corrected.length)
        assertThat(component.model.value.statusCharactersLeft).isEqualTo(0)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == corrected && it.spoilerText == "⚠️" && it.pollOptions == listOf("Yes", "No")
            })
        }
    }
}

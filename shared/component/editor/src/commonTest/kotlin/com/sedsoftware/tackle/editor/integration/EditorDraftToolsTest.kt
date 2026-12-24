package com.sedsoftware.tackle.editor.integration

import com.arkivanov.decompose.childContext
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.stubs.EditorComponentSettingsStub
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EditorDraftToolsTest : EditorTestSession() {
    private val cache = MutableStateFlow(Instances.instanceInfo)
    private val config = Instances.instanceConfig
    private val choices = listOf("Monday", "Tuesday", "Wednesday", "Thursday")
    private val photo = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }

    private fun editor(settings: EditorComponentSettingsStub = EditorComponentSettingsStub()): EditorComponent {
        everySuspend { database.getCachedInstanceInfo() } returns cache
        return EditorComponentDefault(
            context.childContext("draft"), storeFactory, api, database, settings, tools, testDispatchers, {},
        )
    }

    private fun EditorComponent.fillPoll() {
        onTextInput("When?", 5 to 5)
        onPollButtonClick()
        repeat(2) { poll.onAddPollOptionClick() }
        poll.model.value.options.forEachIndexed { i, option -> poll.onTextInput(option.id, choices[i]) }
        poll.onDurationSelect(PollDuration.ONE_DAY)
        poll.onMultiselectEnable(true)
        poll.onHideTotalsEnable(true)
        assertTrue(header.model.value.sendButtonAvailable)
    }

    private fun reduceLimit() {
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = config.polls.copy(maxOptions = 3)))
    }

    @Test
    fun systemBackProtectsSelectionAndRejectsAnEarlierDiscardAfterStay() = runTest {
        component.onTextInput("Тест 123", 5 to 8)
        assertTrue(systemBack.back())
        val old = assertNotNull(component.discardRequest.value.request)
        assertTrue(systemBack.back())
        assertEquals(null, component.discardRequest.value.request)
        assertEquals("Тест 123", editorActiveModel.statusText)
        assertEquals(5 to 8, editorActiveModel.statusTextSelection)

        component.onBackButtonClick()
        val current = assertNotNull(component.discardRequest.value.request)
        component.resolveDiscard(old, true)
        assertEquals(current, component.discardRequest.value.request)
        assertTrue(componentOutput.isEmpty())
        repeat(2) { component.resolveDiscard(current, true) }
        assertEquals(listOf(ComponentOutput.StatusEditor.BackButtonClicked), componentOutput.toList())
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun backDismissesEachNestedDecisionBeforeAskingToDiscardThePost() = runTest {
        component.onWarningButtonClick()
        component.warning.onTextInput("Warning")
        component.onWarningButtonClick()
        assertNotNull(warningActiveModel.disableRequest)
        assertTrue(systemBack.back())
        assertEquals(null, warningActiveModel.disableRequest)
        assertTrue(warningActiveModel.warningContentVisible)
        assertEquals(null, component.discardRequest.value.request)

        component.onPollButtonClick()
        component.poll.onDurationPickerRequest(true)
        assertTrue(pollActiveModel.durationPickerVisible)
        assertTrue(systemBack.back())
        assertFalse(pollActiveModel.durationPickerVisible)
        assertEquals(null, component.discardRequest.value.request)
        assertTrue(systemBack.back())
        assertNotNull(component.discardRequest.value.request)
        assertTrue(componentOutput.isEmpty())
    }

    @Test
    fun attachmentAloneRequiresConfirmationAndStayKeepsIt() = runTest {
        component.attachments.onWrappedFilesSelect(listOf(photo))
        val attached = attachmentsActiveModel.attachments.single()
        component.onBackButtonClick()
        component.resolveDiscard(assertNotNull(component.discardRequest.value.request), false)
        assertEquals(attached, attachmentsActiveModel.attachments.single())
        assertTrue(componentOutput.isEmpty())
    }

    @Test
    fun replyCanLeaveImmediatelyAfterRestoringOriginalRecipients() = runTest {
        val reply = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PUBLIC))
        val original = reply.model.value.statusText
        reply.onTextInput(original + "Hi", original.length + 2 to original.length + 2)
        reply.onBackButtonClick()
        reply.resolveDiscard(assertNotNull(reply.discardRequest.value.request), false)
        assertTrue(componentOutput.isEmpty())
        reply.onTextInput(original, original.length to original.length)
        reply.onBackButtonClick()
        assertEquals(listOf(ComponentOutput.StatusEditor.BackButtonClicked), componentOutput.toList())
    }

    @Test
    fun quoteDismissesAudienceBeforeProtectingTheDraft() = runTest {
        val quote = quoteEditor(QuoteTarget("19", "alex", StatusVisibility.PUBLIC, manual = false))
        quote.onTextInput("Draft", 5 to 5)
        quote.header.onStatusVisibilityPickerRequest(true)
        assertTrue(quote.header.model.value.statusVisibilityPickerDisplayed)
        quote.onBackButtonClick()
        assertFalse(quote.header.model.value.statusVisibilityPickerDisplayed)
        assertEquals(null, quote.discardRequest.value.request)
        quote.onBackButtonClick()
        assertNotNull(quote.discardRequest.value.request)
        assertTrue(componentOutput.isEmpty())
    }

    @Test
    fun disabledPollTracksRealEditsAcrossDurationChanges() = runTest {
        val editor = editor()
        editor.onPollButtonClick()
        editor.onPollButtonClick()
        val limits = config.polls.copy(minExpiration = PollDuration.ONE_HOUR.seconds)
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = limits))
        assertEquals(PollDuration.ONE_HOUR, editor.poll.model.value.duration)
        assertEquals(EditorComponent.Draft.Clean, editor.draftForClose {})
        cache.value = Instances.instanceInfo
        assertEquals(PollDuration.ONE_HOUR, editor.poll.model.value.duration)
        assertEquals(EditorComponent.Draft.Clean, editor.draftForClose {})
        editor.onPollButtonClick()
        editor.poll.onDurationSelect(PollDuration.ONE_DAY)
        editor.onPollButtonClick()
        assertEquals(EditorComponent.Draft.Changed, editor.draftForClose {})
        editor.onPollButtonClick()
        editor.poll.onTextInput(editor.poll.model.value.options.first().id, "Morning")
        editor.poll.onHideTotalsEnable(true)
        editor.onPollButtonClick()
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = limits.copy(maxExpiration = limits.minExpiration)))
        assertEquals(EditorComponent.Draft.Changed, editor.draftForClose {})
        editor.onPollButtonClick()
        assertEquals("Morning", editor.poll.model.value.options.first().text)
        assertTrue(editor.poll.model.value.hideTotalsEnabled)
        assertEquals(PollDuration.ONE_HOUR, editor.poll.model.value.duration)
    }

    @Test
    fun disabledWarningDoesNotForceSensitivityOnOrdinaryMedia() = runTest {
        component.attachments.onWrappedFilesSelect(listOf(photo))
        component.onWarningButtonClick()
        component.warning.onTextInput("Private warning")
        component.onWarningButtonClick()
        component.warning.resolveDisable(assertNotNull(component.warning.model.value.disableRequest), true)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching { it.mediaIds.size == 1 && !it.sensitive && it.spoilerText.isEmpty() })
        }
    }

    @Test
    fun untouchedServerDefaultsDoNotCreateADraftAndBlankWarningIsExcluded() = runTest {
        val editor = editor()
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = config.polls.copy(minExpiration = 3600)))
        assertEquals(EditorComponent.Draft.Clean, editor.draftForClose {})
        editor.onTextInput("Plain", 5 to 5)
        editor.onWarningButtonClick()
        editor.warning.onTextInput("   ")
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { !it.sensitive && it.spoilerText.isEmpty() }) }
    }

    @Test
    fun reducedCountBlocksBothRoutesUntilExplicitCorrection() = runTest {
        val editor = editor()
        editor.fillPoll()
        val original = editor.poll.model.value
        reduceLimit()
        editor.poll.onAddPollOptionClick()
        val current = editor.poll.model.value
        assertEquals(3, current.maxOptions)
        assertEquals(choices, current.options.map { it.text })
        assertEquals(original.options, current.options)
        assertTrue(current.duration in current.availableDurations)
        assertFalse(current.insertionAvailable)
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.onSendButtonClick()
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        editor.poll.onDeletePollOptionClick(current.options.last().id)
        assertTrue(editor.header.model.value.sendButtonAvailable)
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(1)) {
            api.sendStatusScheduled(matching {
                it.pollOptions == choices.take(3) && it.pollAllowMultiple && it.pollHideTotals &&
                    it.pollExpiresIn == PollDuration.ONE_DAY.seconds && it.status == "When?" && it.mediaIds.isEmpty()
            })
        }
    }

    @Test
    fun disablingExcludesEveryPollFieldAndRetainsAllSettingsForThisDraft() = runTest {
        val editor = editor()
        editor.fillPoll()
        reduceLimit()
        val original = editor.poll.model.value
        editor.onPollButtonClick()
        editor.poll.onTextInput(original.options.first().id, "late")
        editor.poll.onDeletePollOptionClick(original.options.last().id)
        editor.poll.onMultiselectEnable(false)
        editor.poll.onHideTotalsEnable(false)
        editor.poll.onDurationSelect(PollDuration.ONE_HOUR)
        editor.onPollButtonClick()
        assertEquals(original, editor.poll.model.value)
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.onPollButtonClick()
        editor.onTextInput("", 0 to 0)
        assertEquals(EditorComponent.Draft.Changed, editor.draftForClose {})
        editor.onTextInput("Plain", 5 to 5)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == "Plain" && it.pollOptions.isEmpty() && it.pollExpiresIn == -1L && !it.pollAllowMultiple && !it.pollHideTotals
            })
        }
    }

    @Test
    fun unknownLateAndInvalidLimitsKeepInputAndSelectFirstAvailableDuration() = runTest {
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = Instance.Config.Polls()))
        val editor = editor()
        editor.onPollButtonClick()
        assertFalse(editor.poll.model.value.pollContentVisible)
        cache.value = Instances.instanceInfo
        editor.fillPoll()
        val first = editor.poll.model.value.options.first().id
        editor.poll.onTextInput(first, "  ")
        assertFalse(editor.header.model.value.sendButtonAvailable)
        val long = "🌲".repeat(51)
        editor.poll.onTextInput(first, long)
        assertEquals(long, editor.poll.model.value.options.first().text)
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.poll.onTextInput(first, "🌲".repeat(50))
        assertTrue(editor.header.model.value.sendButtonAvailable)
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = config.polls.copy(maxExpiration = 0)))
        assertTrue(editor.poll.model.value.availableDurations.isEmpty())
        assertEquals(PollDuration.NOT_SELECTED, editor.poll.model.value.duration)
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = config.polls.copy(maxExpiration = 3600)))
        editor.poll.onDurationSelect(PollDuration.SEVEN_DAYS)
        assertEquals(PollDuration.FIVE_MINUTES, editor.poll.model.value.duration)
        assertTrue(editor.header.model.value.sendButtonAvailable)
        editor.poll.onDurationSelect(PollDuration.ONE_HOUR)
        assertTrue(editor.header.model.value.sendButtonAvailable)
    }

    @Test
    fun staleFileAndPollRequestsCannotCombineMediaAndPoll() = runTest {
        component.fillPoll()
        assertFalse(component.canAcceptFiles)
        component.attachments.onWrappedFilesSelect(listOf(photo))
        verifySuspend(exactly(0)) { api.sendFile(any(), any(), onAccepted = any()) }
        component.onPollButtonClick()
        component.attachments.onWrappedFilesSelect(listOf(photo))
        component.onPollButtonClick()
        assertFalse(component.poll.model.value.pollContentVisible)
        assertEquals(choices, component.poll.model.value.options.map { it.text })
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.mediaIds.size == 1 && it.pollOptions.isEmpty() }) }
    }

    @Test
    fun confirmationCannotLeakTextOrOverrideMediaPreference() = runTest {
        val editor = editor(EditorComponentSettingsStub(UserPreferences(sensitive = true)))
        editor.attachments.onWrappedFilesSelect(listOf(photo))
        editor.onWarningButtonClick()
        editor.warning.onTextInput("Finale")
        editor.onWarningButtonClick()
        val first = assertNotNull(editor.warning.model.value.disableRequest)
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        editor.warning.resolveDisable(first, false)
        assertTrue(editor.warning.model.value.warningContentVisible)
        editor.onWarningButtonClick()
        editor.warning.resolveDisable(first, true)
        val second = assertNotNull(editor.warning.model.value.disableRequest)
        editor.warning.resolveDisable(second, true)
        editor.warning.onClearTextInput()
        editor.onWarningButtonClick()
        assertEquals("Finale", editor.warning.model.value.text)
        editor.onWarningButtonClick()
        editor.warning.resolveDisable(assertNotNull(editor.warning.model.value.disableRequest), true)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.sensitive && it.spoilerText.isEmpty() && it.mediaIds.size == 1 }) }
    }

    @Test
    fun staleSessionCannotChangeAnotherDraftOrSubmit() = runTest {
        val settings = EditorComponentSettingsStub()
        val old = editor(settings)
        old.fillPoll()
        old.onWarningButtonClick()
        old.warning.onTextInput("Secret")
        old.onWarningButtonClick()
        settings.currentSession = false
        old.warning.resolveDisable(assertNotNull(old.warning.model.value.disableRequest), true)
        old.onPollButtonClick()
        old.poll.onDeletePollOptionClick(old.poll.model.value.options.first().id)
        old.onSendButtonClick()
        assertTrue(old.warning.model.value.warningContentVisible)
        assertEquals(choices, old.poll.model.value.options.map { it.text })
        assertEquals(EditorComponent.Draft.Clean, component.draftForClose {})
        component.onWarningButtonClick()
        assertEquals("", component.warning.model.value.text)
        component.onPollButtonClick()
        assertEquals(listOf("", ""), component.poll.model.value.options.map { it.text })
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }
}

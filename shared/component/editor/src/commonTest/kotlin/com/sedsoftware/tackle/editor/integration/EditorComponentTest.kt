package com.sedsoftware.tackle.editor.integration

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.child
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Instance.Config.Statuses
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentDefault
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.editor.emojis.EditorEmojisComponent
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import com.sedsoftware.tackle.editor.integration.EditorComponentDefault.AttachmentDetailsConfig
import com.sedsoftware.tackle.editor.integration.attachments.EditorAttachmentDetailsComponentApi
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.stubs.EditorComponentSettingsStub
import com.sedsoftware.tackle.editor.stubs.EditorComponentToolsStub
import com.sedsoftware.tackle.editor.warning.EditorWarningComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal fun EditorComponent.onSendButtonClick() = onSendButtonClick(model.value.schedule, model.value.textRevision)

internal fun EditorComponent.scheduleTestPost() {
    openSchedule()
    applySchedule(checkNotNull(model.value.scheduleRequest), LocalDateTime.parse("2100-01-01T12:00"))
    checkNotNull(model.value.schedule)
}

class EditorComponentTest : EditorTestSession() {

    private val navigation = SlotNavigation<AttachmentDetailsConfig>()
    private val childComponentOutput: MutableList<ComponentOutput> = mutableListOf()

    @Test
    fun `component creation should initialize all available children`() = runTest {
        // given
        // when
        // then
        assertThat(editorActiveModel.statusText).isEmpty()
        assertThat(editorActiveModel.statusTextSelection).isEqualTo(0 to 0)
        assertThat(editorActiveModel.statusCharactersLeft).isEqualTo(Instances.instanceConfig.statuses.maxCharacters)

        assertThat(attachmentsActiveModel.attachmentsButtonAvailable).isTrue()
        assertThat(attachmentsActiveModel.attachmentsContentVisible).isFalse()

        assertThat(emojisActiveModel.emojisButtonAvailable).isTrue()
        assertThat(emojisActiveModel.emojisContentVisible).isFalse()

        assertThat(headerActiveModel.avatar).isNotEmpty()
        assertThat(headerActiveModel.nickname).isNotEmpty()

        assertThat(pollActiveModel.pollButtonAvailable).isTrue()
        assertThat(pollActiveModel.pollContentVisible).isFalse()

        assertThat(warningActiveModel.warningContentVisible).isFalse()
    }

    @Test
    fun `onTextInput should update editor text`() = runTest {
        // given
        val inputText = "Test tests"
        val inputSelection = inputText.length to inputText.length
        // when
        component.onTextInput(inputText, inputSelection)
        // then
        assertThat(editorActiveModel.statusText).isEqualTo(inputText)
        assertThat(editorActiveModel.statusTextSelection).isEqualTo(inputSelection)
        assertThat(editorActiveModel.statusCharactersLeft).isEqualTo(Instances.instanceConfig.statuses.maxCharacters - inputText.length)
    }

    @Test
    fun `onEmojiSelect should update editor text`() = runTest {
        // given
        val emoji = CustomEmoji(":cool:", "", "", true, "")
        // when
        component.onEmojiSelect(emoji)
        // then
        assertThat(editorActiveModel.statusText).contains(emoji.shortcode)
    }

    @Test
    fun unsupportedPollDurationsStillAllowTextPosts() = runTest {
        val config = Instances.instanceConfig
        listOf(900L to 1200L, 0L to 0L).forEach { (min, max) ->
            component.poll.updateInstanceConfig(config.copy(polls = config.polls.copy(minExpiration = min, maxExpiration = max)))
            assertThat(pollActiveModel.pollButtonAvailable).isFalse()
            component.onPollButtonClick()
            assertThat(pollActiveModel.pollContentVisible).isFalse()
        }
        component.onTextInput("Hello", 5 to 5)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.status == "Hello" && it.pollOptions.isEmpty() }) }
    }

    @Test
    fun `onPollButtonClick should display poll and update buttons`() = runTest {
        // given
        // when
        component.onPollButtonClick()
        // then
        assertThat(pollActiveModel.pollButtonAvailable).isTrue()
        assertThat(pollActiveModel.pollContentVisible).isTrue()
        assertThat(attachmentsActiveModel.attachmentsButtonAvailable).isFalse()
        // when
        component.onPollButtonClick()
        // then
        assertThat(pollActiveModel.pollButtonAvailable).isTrue()
        assertThat(pollActiveModel.pollContentVisible).isFalse()
        assertThat(attachmentsActiveModel.attachmentsButtonAvailable).isTrue()
    }

    @Test
    fun `onEmojisButtonClick should display emojis and update buttons`() = runTest {
        // given
        // when
        component.onEmojisButtonClick()
        // then
        assertThat(emojisActiveModel.emojisContentVisible).isTrue()
        // when
        component.onEmojisButtonClick()
        // then
        assertThat(emojisActiveModel.emojisContentVisible).isFalse()
    }

    @Test
    fun `onInputHintSelect updates input state`() = runTest {
        // given
        val inputText = "Some text and test #hash"
        val inputTextSelection = inputText.length to inputText.length
        val expectedText = "Some text and test #hashtag"
        // when
        component.onTextInput(inputText, inputTextSelection)
        component.onInputHintSelect(editorActiveModel.suggestions.single())
        // then
        assertThat(editorActiveModel.statusText).isEqualTo(expectedText)
    }

    @Test
    fun `onWarningButtonClick should display warning and update buttons`() = runTest {
        // given
        // when
        component.onWarningButtonClick()
        // then
        assertThat(warningActiveModel.warningContentVisible).isTrue()
        // when
        component.onWarningButtonClick()
        // then
        assertThat(warningActiveModel.warningContentVisible).isFalse()
    }

    @Test
    fun `selecting attachments should disable poll button`() = runTest {
        // Given
        val image = PlatformFileWrapper(
            name = "normal.jpg",
            extension = "jpg",
            path = "",
            mimeType = "image/jpeg",
            size = 12345L,
            sizeLabel = "",
            readBytes = { ByteArray(0) },
        )

        val files = listOf(
            image.copy(name = "test1.jpg"),
            image.copy(name = "test2.jpg"),
            image.copy(name = "test3.jpg"),
        )

        // when
        component.attachments.onWrappedFilesSelect(files)

        // then
        assertThat(attachmentsActiveModel.attachmentsContentVisible).isTrue()
        assertThat(pollActiveModel.pollButtonAvailable).isFalse()
    }

    @Test
    fun scheduleOnlyBecomesDirtyOnApplyAndResetRestoresCleanDraft() = runTest {
        component.onEmojisButtonClick()
        component.openSchedule()
        val first = checkNotNull(editorActiveModel.scheduleRequest)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        component.onBackButtonClick()
        assertThat(editorActiveModel.scheduleRequest).isEqualTo(null)
        assertThat(componentOutput.contains(ComponentOutput.StatusEditor.BackButtonClicked)).isFalse()
        assertThat(emojisActiveModel.emojisContentVisible).isTrue()
        component.onBackButtonClick()
        assertThat(emojisActiveModel.emojisContentVisible).isFalse()
        component.openSchedule()
        val request = checkNotNull(editorActiveModel.scheduleRequest)
        val local = LocalDateTime.parse("2100-01-01T12:15")
        component.applySchedule(first, local)
        assertThat(editorActiveModel.schedule).isEqualTo(null)
        component.applySchedule(request, local)
        val applied = checkNotNull(editorActiveModel.schedule)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Changed)
        component.resetSchedule(applied)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun cancelledTimePickerKeepsImmediatePublication() = runTest {
        component.onTextInput("Draft", 5 to 5)
        component.openSchedule()
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        component.onBackButtonClick()
        assertThat(editorActiveModel.schedule).isEqualTo(null)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
    }

    @Test
    fun cancelledTimePickerPreservesPreviousSchedule() = runTest {
        component.onTextInput("Draft", 2 to 4)
        component.header.onLocalePickerRequest(true)
        component.header.onLocaleSelect(AppLocale("French", "fr"))
        component.openSchedule()
        val request = checkNotNull(editorActiveModel.scheduleRequest)
        val local = LocalDateTime.parse("2100-01-01T12:15")
        val original = local.toInstant(request.zone)
        component.applySchedule(request, local)
        component.applySchedule(request, LocalDateTime.parse("2100-01-02T12:15"))
        component.openSchedule()
        component.onTextInput("Late input", 0 to 0)
        component.dismissSchedule(checkNotNull(editorActiveModel.scheduleRequest))
        assertThat(editorActiveModel.schedule?.instant).isEqualTo(original)
        assertThat(editorActiveModel.statusTextSelection).isEqualTo(2 to 4)
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        repeat(2) { component.onSendButtonClick() }
        verifySuspend(exactly(1)) {
            api.sendStatusScheduled(matching { it.language == "fr" && it.status == "Draft" && it.scheduledAt == original })
        }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun `onSendButtonClick should send new status`() = runTest {
        // given
        val text = ""
        component.onTextInput(text, text.length to text.length)
        component.onWarningButtonClick()
        component.warning.onTextInput("Warning")

        val image = PlatformFileWrapper(
            name = "normal.jpg",
            extension = "jpg",
            path = "",
            mimeType = "image/jpeg",
            size = 12345L,
            sizeLabel = "",
            readBytes = { ByteArray(0) },
        )

        val files = listOf(
            image.copy(name = "test1.jpg"),
        )

        component.onPollButtonClick()
        component.poll.onTextInput(pollActiveModel.options[0].id, "Text 1")
        component.poll.onTextInput(pollActiveModel.options[1].id, "Text 2")
        component.onPollButtonClick()

        component.attachments.onWrappedFilesSelect(files)
        // when
        component.onSendButtonClick()
        // then
        verifySuspend(exactly(1)) {
            api.sendStatus(matching { it.mediaIds.isNotEmpty() && it.pollOptions.isEmpty() && it.sensitive && it.spoilerText == "Warning" })
        }
    }

    @Test
    fun `onSendButtonClick with api error should show error message`() = runTest {
        // given
        val text = "Status text"
        component.onTextInput(text, text.length to text.length)
        everySuspend { api.sendStatus(any()) } throws IllegalStateException("Test")

        // when
        component.onSendButtonClick()
        // then
        assertThat(componentOutput).isNotEmpty()
    }

    @Test
    fun `onSendButtonClick should send new scheduled status`() = runTest {
        // given
        val text = "Status text"
        component.onTextInput(text, text.length to text.length)
        component.onWarningButtonClick()
        component.warning.onTextInput("Warning")

        val image = PlatformFileWrapper(
            name = "normal.jpg",
            extension = "jpg",
            path = "",
            mimeType = "image/jpeg",
            size = 12345L,
            sizeLabel = "",
            readBytes = { ByteArray(0) },
        )

        val files = listOf(
            image.copy(name = "test1.jpg"),
        )
        component.attachments.onWrappedFilesSelect(files)
        component.scheduleTestPost()
        // when
        component.onSendButtonClick()
        // then
        assertThat(editorActiveModel.statusText).isEmpty()
    }

    @Test
    fun `onBackButtonClick should call back button output`() = runTest {
        // given
        // when
        component.onBackButtonClick()
        // then
        assertThat(componentOutput).contains(ComponentOutput.StatusEditor.BackButtonClicked)
    }

    @Test
    fun `attachment details requests shows dialog`() = runTest {
        // given
        val attachment = Instances.fileToAttach
        everySuspend { api.sendFile(any(), any(), onAccepted = any()) } returns attachment
        everySuspend { api.getFile(attachment.id) } returns attachment
        val photo = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        component.attachments.onWrappedFilesSelect(listOf(photo))

        val emptySlot = context.childSlot(config = null)
        val dialogSlot = context.childSlot(
            config = AttachmentDetailsConfig(
                attachmentId = attachment.id,
                localId = attachmentsActiveModel.attachments.single().id,
                attachmentType = attachment.type,
                attachmentUrl = attachment.url,
                attachmentImageParams = AttachmentParams(
                    width = attachment.meta!!.width,
                    height = attachment.meta!!.height,
                    ratio = attachment.meta!!.aspect,
                    blurhash = attachment.blurhash,
                ),
            )
        )
        // when
        assertThat(component.attachmentDetailsDialog.child).isEqualTo(emptySlot.child)
        component.attachments.onFileEdit(attachment)
        // then
        assertThat(component.attachmentDetailsDialog.child?.configuration).isEqualTo(dialogSlot.child?.configuration)
    }

    private fun ComponentContext.childSlot(config: AttachmentDetailsConfig?): Value<ChildSlot<*, EditorAttachmentDetailsComponent>> =
        childSlot(
            source = navigation,
            serializer = null,
            handleBackButton = true,
            initialConfiguration = { config },
            childFactory = ::component,
            key = config?.attachmentId ?: "key",
        )

    private fun component(
        config: AttachmentDetailsConfig,
        componentContext: ComponentContext,
    ): EditorAttachmentDetailsComponent =
        EditorAttachmentDetailsComponentDefault(
            attachmentType = config.attachmentType,
            attachmentUrl = config.attachmentUrl,
            attachmentId = config.attachmentId,
            attachmentImageParams = config.attachmentImageParams,
            componentContext = componentContext,
            storeFactory = storeFactory,
            api = EditorAttachmentDetailsComponentApi(api),
            dispatchers = testDispatchers,
            output = { childComponentOutput.add(it) },
            onDismiss = navigation::dismiss,
        )

    @Test
    fun quoteKeepsPolicyAndTargetAfterFailureAndPreventsDuplicateSubmission() = runTest {
        val target = QuoteTarget("048", "alex@example.org", StatusVisibility.PUBLIC, manual = true)
        val editor = quoteEditor(target)
        assertThat(editor.model.value.quoteTarget).isEqualTo(target)
        assertThat(editor.model.value.quotesSupported).isTrue()
        editor.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PUBLIC)
        editor.onTextInput("Hello", 5 to 5)
        editor.onQuoteApprovalPolicySelect("followers")
        everySuspend { api.sendStatus(any()) } throws IllegalStateException("Offline")
        editor.onSendButtonClick()
        assertThat(editor.model.value.quoteApprovalPolicy).isEqualTo("followers")
        assertThat(editor.model.value.statusText).isEqualTo("Hello")
        assertThat(componentOutput.last() is ComponentOutput.Common.ErrorCaught).isTrue()
        everySuspend { api.sendStatus(any()) } returns Responses.statusNormal
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(2)) {
            api.sendStatus(matching {
                it.quotedStatusId == target.id && it.quoteApprovalPolicy == "followers" && it.inReplyToId.isEmpty()
            })
        }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.StatusPublished(Responses.statusNormal))
    }

    @Test
    fun scheduledPrivateQuoteCannotWidenVisibilityOrOverridePolicy() = runTest {
        val editor = quoteEditor(QuoteTarget("19", "alex", StatusVisibility.PRIVATE, manual = false))
        editor.header.onStatusVisibilitySelect(StatusVisibility.UNLISTED)
        editor.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
        editor.onQuoteApprovalPolicySelect("public")
        editor.onTextInput("Hello", 5 to 5)
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatusScheduled(matching {
                it.quotedStatusId == "19" && it.visibility == StatusVisibility.PRIVATE && it.quoteApprovalPolicy == null
            })
        }
    }

    @Test
    fun quoteBlocksPollAndAttachedMediaEvenForScheduledSubmission() = runTest {
        val editor = quoteEditor(QuoteTarget("19", "alex", StatusVisibility.PUBLIC, manual = false))
        editor.onTextInput("Hello", 5 to 5)
        editor.onPollButtonClick()
        assertThat(editor.poll.model.value.pollContentVisible).isFalse()
        editor.poll.toggleComponentVisibility()
        assertThat(editor.poll.model.value.pollContentVisible).isTrue()
        editor.onSendButtonClick()
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }

        editor.poll.toggleComponentVisibility()
        val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        editor.attachments.onWrappedFilesSelect(listOf(file))
        assertThat(editor.attachments.model.value.attachments.isEmpty()).isTrue()
        verifySuspend(exactly(0)) { api.sendFile(any(), any(), onAccepted = any()) }
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatusScheduled(matching { it.quotedStatusId == "19" && it.mediaIds.isEmpty() }) }
    }

    @Test
    fun unsupportedServerCannotPublishQuoteAsOrdinaryPost() = runTest {
        val editor = quoteEditor(QuoteTarget("19", "alex", StatusVisibility.PUBLIC, manual = false), version = 6)
        editor.onTextInput("Hello", 5 to 5)
        editor.onQuoteApprovalPolicySelect("public")
        assertThat(editor.model.value.quotesSupported).isFalse()
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun replyPrefillsMentionsAndPreservesEditedRecipientsOnRetry() = runTest {
        val target = ReplyTarget("042", "alex@example.org", listOf("alex@example.org", "jo"), StatusVisibility.PRIVATE)
        val editor = createEditor(target)
        val text = "@alex@example.org @jo "
        val initial = editor.model.value
        assertThat(editor.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        assertThat(initial.replyAuthor).isEqualTo(target.author)
        assertThat(initial.replyVisibility).isEqualTo(StatusVisibility.PRIVATE)
        assertThat(initial.statusText).isEqualTo(text)
        assertThat(initial.statusTextSelection).isEqualTo(text.length to text.length)
        assertThat(initial.statusCharactersLeft).isEqualTo(Instances.instanceConfig.statuses.maxCharacters - "@alex @jo".length)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
        editor.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
        editor.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        val edited = "@alex@example.org Hello!"
        editor.onTextInput(edited, edited.length to edited.length)
        everySuspend { api.sendStatus(any()) } throws IllegalStateException("Offline")
        editor.onSendButtonClick()
        assertThat(editor.model.value.statusText).isEqualTo(edited)
        assertThat(editor.model.value.sending).isFalse()
        assertThat(componentOutput.last() is ComponentOutput.Common.ErrorCaught).isTrue()
        everySuspend { api.sendStatus(any()) } returns Responses.statusNormal
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(2)) {
            api.sendStatus(matching {
                it.inReplyToId == "042" && it.visibility == StatusVisibility.DIRECT && it.status == edited
            })
        }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.StatusPublished(Responses.statusNormal))
        assertThat(component.model.value.statusText).isEmpty()
        assertThat(component.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PUBLIC)
    }

    @Test
    fun submissionLocksDraftUntilFailure() = runTest {
        val response = CompletableDeferred<Status>()
        val gateway = object : EditorComponentGateways.Api by api {
            override suspend fun sendStatus(bundle: NewStatusBundle): Status = response.await()
        }
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PUBLIC), gateway)
        editor.onTextInput("Draft", 5 to 5)
        editor.onWarningButtonClick()
        editor.warning.onTextInput("Warning")
        editor.onPollButtonClick()
        val choices = editor.poll.model.value.options
        editor.poll.onTextInput(choices.first().id, "Yes")
        editor.poll.onTextInput(choices.last().id, "No")
        val originalPoll = editor.poll.model.value
        editor.onSendButtonClick()
        assertThat(editor.model.value.sending).isTrue()
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onBackButtonClick()
        assertThat(editor.discardRequest.value.request).isEqualTo(null)
        assertThat(componentOutput.contains(ComponentOutput.StatusEditor.BackButtonClicked)).isFalse()

        editor.onTextInput("Changed", 7 to 7)
        editor.onEmojiSelect(Instances.emoji)
        editor.openSchedule()
        assertThat(editor.model.value.scheduleRequest).isEqualTo(null)
        editor.warning.onClearTextInput()
        editor.poll.onTextInput(choices.first().id, "Maybe")
        editor.poll.onAddPollOptionClick()
        editor.onPollButtonClick()
        editor.header.onStatusVisibilitySelect(StatusVisibility.PRIVATE)
        assertThat(editor.model.value.statusText).isEqualTo("Draft")
        assertThat(editor.model.value.schedule).isEqualTo(null)
        assertThat(editor.warning.model.value.text).isEqualTo("Warning")
        assertThat(editor.poll.model.value).isEqualTo(originalPoll)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PUBLIC)

        response.completeExceptionally(IllegalStateException("Offline"))
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        editor.onTextInput("Changed", 7 to 7)
        editor.warning.onClearTextInput()
        editor.poll.onTextInput(choices.first().id, "Maybe")
        editor.header.onStatusVisibilitySelect(StatusVisibility.PRIVATE)
        assertThat(editor.model.value.statusText).isEqualTo("Changed")
        assertThat(editor.warning.model.value.text).isEmpty()
        assertThat(editor.poll.model.value.options.first().text).isEqualTo("Maybe")
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
    }

    @Test
    fun submissionProtectsMediaUntilFailureOrPublication() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 4)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        everySuspend { api.deleteFile(any()) } returns Unit
        var response = CompletableDeferred<Status>()
        val gateway = object : EditorComponentGateways.Api by api {
            override suspend fun sendStatus(bundle: NewStatusBundle): Status = response.await()
        }
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PUBLIC), gateway)
        val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(file))
        val original = files.model.value.attachments.single()
        assertThat(editor.draftForClose {}).isEqualTo(EditorComponent.Draft.WithAttachments)
        editor.onSendButtonClick()
        assertThat(editor.draftForClose {}).isEqualTo(EditorComponent.Draft.Sending)
        files.onFileDelete(original.id)
        files.onWrappedFilesSelect(listOf(file.copy(name = "second.jpg")))
        files.onFileEdit(original.serverCopy!!)
        assertThat(editor.attachmentDetailsDialog.child == null).isTrue()
        assertThat(files.model.value.attachments.single()).isEqualTo(original)
        verifySuspend(exactly(0)) { api.deleteFile(any()) }

        response.completeExceptionally(IllegalStateException("Offline"))
        files.onFileDelete(original.id)
        verifySuspend(exactly(1)) { api.deleteFile(original.serverCopy!!.id) }
        files.onWrappedFilesSelect(listOf(file))
        response = CompletableDeferred()
        editor.onSendButtonClick()
        response.complete(Responses.statusNormal)
        files.onFileDelete(files.model.value.attachments.single().id)
        verifySuspend(exactly(0)) { api.deleteFile(any()) }
    }

    @Test
    fun publishingUsesTheEditedFileEvenWhenItHasNoPreview() = runTest {
        val image = Responses.buildAttachmentResponse(null, null).copy(previewUrl = "", meta = null)
        everySuspend { api.sendFile(any(), any(), onAccepted = any()) } returns image
        everySuspend { api.getFile(image.id) } returns image
        val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        component.attachments.onWrappedFilesSelect(listOf(file))
        component.attachments.onFileEdit(attachmentsActiveModel.attachments.single().serverCopy!!)
        val details = component.attachmentDetailsDialog.child!!.instance
        assertThat(details.model.value.url).isEqualTo(image.url)
        assertThat(details.model.value.params.ratio).isEqualTo(1f)
        details.onAttachmentDescriptionInput("Forest")
        details.onAttachmentFocusInput(-0.25f, 0.5f)
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        details.onUpdateButtonClick()
        verifySuspend(exactly(1)) { api.updateFile(image.id, "Forest", "-0.25,0.5") }
        assertThat(component.attachmentDetailsDialog.child == null).isTrue()
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.mediaIds == listOf(image.id) }) }
    }

    @Test
    fun postWaitsForAllFilesAndKeepsSelectionOrder() = runTest {
        val pending = CompletableDeferred<MediaAttachment>()
        val ready = Responses.buildAttachmentResponse(null, null)
        val uploads = object : EditorComponentGateways.Api by api {
            override suspend fun sendFile(
                file: PlatformFileWrapper,
                onUpload: (Float) -> Unit,
                thumbnail: PlatformFileWrapper?,
                description: String?,
                focus: String?,
                onAccepted: (String) -> Unit,
            ): MediaAttachment = if (file.name == "first.jpg") pending.await() else ready
        }
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PUBLIC), uploads)
        val first = PlatformFileWrapper("first.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        editor.attachments.onWrappedFilesSelect(listOf(first, first.copy(name = "second.jpg")))
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        pending.complete(ready.copy(id = "first"))
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.mediaIds == listOf("first", ready.id) }) }
    }

    @Test
    fun failedAttachmentBlocksTextPostUntilRetrySucceeds() = runTest {
        val file = PlatformFileWrapper(
            name = "image.jpg",
            extension = "jpg",
            path = "",
            mimeType = "image/jpeg",
            size = 12345L,
            sizeLabel = "",
            readBytes = { ByteArray(0) },
        )
        everySuspend { api.sendFile(any(), any(), onAccepted = any()) } throws IllegalStateException("Processing failed")
        component.onTextInput("Text", 4 to 4)
        assertThat(headerActiveModel.sendButtonAvailable).isTrue()
        component.attachments.onWrappedFilesSelect(listOf(file))
        assertThat(headerActiveModel.sendButtonAvailable).isFalse()
        component.onTextInput("Edited", 6 to 6)
        assertThat(headerActiveModel.sendButtonAvailable).isFalse()
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }

        val ready = Responses.buildAttachmentResponse(null, null)
        everySuspend { api.sendFile(any(), any(), onAccepted = any()) } returns ready
        component.attachments.onFileRetry(attachmentsActiveModel.attachments.single().id)
        assertThat(headerActiveModel.sendButtonAvailable).isTrue()
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching { it.status == "Edited" && it.mediaIds == listOf(ready.id) })
        }
    }

    @Test
    fun longReplyKeepsRecipientsAndBlocksSendingEvenWithUploadedMedia() = runTest {
        val config = Instances.instanceConfig
        val small = config.copy(statuses = Statuses(maxCharacters = 12, maxMediaAttachments = 4))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = small))
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex", "joanna@example.org"), StatusVisibility.DIRECT))
        val initial = "@alex @joanna@example.org "
        editor.onTextInput(initial, 2 to 2)
        assertThat(editor.model.value.statusText).isEqualTo(initial)
        assertThat(editor.model.value.statusTextSelection).isEqualTo(2 to 2)
        assertThat(editor.model.value.statusCharactersLeft).isEqualTo(12 - "@alex @joanna".length)
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        val file = PlatformFileWrapper(
            name = "image.jpg",
            extension = "jpg",
            path = "",
            mimeType = "image/jpeg",
            size = 12345L,
            sizeLabel = "",
            readBytes = { ByteArray(0) },
        )
        editor.attachments.onWrappedFilesSelect(listOf(file))
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        val revised = "@alex Thanks"
        editor.onTextInput(revised, revised.length to revised.length)
        assertThat(editor.model.value.statusCharactersLeft).isEqualTo(0)
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.status == revised && it.inReplyToId == "42" }) }
    }

    @Test
    fun scheduledReplyKeepsParentAndDirectVisibility() = runTest {
        val editor = createEditor(ReplyTarget("15", "alex", listOf("alex"), StatusVisibility.DIRECT))
        editor.header.onStatusVisibilitySelect(StatusVisibility.UNLISTED)
        val text = "@alex Thanks"
        editor.onTextInput(text, text.length to text.length)
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatusScheduled(matching {
                it.inReplyToId == "15" && it.status == text && it.visibility == StatusVisibility.DIRECT
            })
        }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.ScheduledStatusPublished(Responses.statusScheduled))
    }

    @Test
    fun unknownVisibilityDoesNotDefaultToPublic() {
        val editor = createEditor(ReplyTarget("16", "me", emptyList(), StatusVisibility.UNKNOWN))
        assertThat(editor.model.value.statusText).isEmpty()
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.DIRECT)
    }


}

class DirectEditorTest : EditorTestSession() {
    @Test
    fun quoteAndWarningNeverPopulateTheDraftRecipientList() {
        val editor = quoteEditor(QuoteTarget("1", "alex@example.org", StatusVisibility.PUBLIC, manual = false))
        editor.onWarningButtonClick()
        editor.warning.onTextInput("@warning")
        editor.onTextInput("hello", 5 to 5)
        assertThat(editor.model.value.recipients).isEmpty()
        assertThat(editor.model.value.quoteTarget?.acct).isEqualTo("alex@example.org")
    }

    @Test
    fun inboxRequiresAddressedDirectMessageEvenWithPublicPreference() = runTest {
        val editor = createEditor(null, direct = true, preferences = UserPreferences(visibility = StatusVisibility.PUBLIC))
        editor.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        assertThat(editor.model.value.replyVisibility).isEqualTo(StatusVisibility.DIRECT)
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.DIRECT)
        listOf("Hi!", "Hi @", "contact@example.org", "https://example.org/@joe", "@joe@", "@a.b-c@", "@alex@social.example@").forEach { draft ->
            editor.onTextInput(draft, draft.length to draft.length)
            assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
            editor.onSendButtonClick()
        }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }

        val input = "Hi @alex @alex@ex"
        editor.onTextInput(input, input.length to input.length)
        editor.onInputHintSelect(editor.model.value.suggestions.single())
        val addressed = "Hi @alex @alex@example.org"
        assertThat(editor.model.value.recipients).isEqualTo(listOf("@alex", "@alex@example.org"))
        assertThat(editor.model.value.statusTextSelection).isEqualTo(addressed.length to addressed.length)
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == addressed && it.inReplyToId.isEmpty() && it.visibility == StatusVisibility.DIRECT
            })
        }
    }

    @Test
    fun changingVisibilityRechecksRecipientsInOrdinaryEditor() = runTest {
        component.onTextInput("Hi", 2 to 2)
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        assertThat(component.header.model.value.sendButtonAvailable).isFalse()
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }

        component.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        component.onTextInput("Hi @alex", 8 to 8)
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching { it.visibility == StatusVisibility.DIRECT && it.status == "Hi @alex" })
        }
    }

    @Test
    fun selectingDirectInOrdinaryEditorNeverTruncatesRemoteHandle() = runTest {
        component.header.onStatusVisibilitySelect(StatusVisibility.DIRECT)
        val prefix = "x".repeat(Instances.instanceConfig.statuses.maxCharacters - 6) + " "
        val partial = prefix + "@ale"
        component.onTextInput(partial, partial.length to partial.length)
        component.onInputHintSelect(editorActiveModel.suggestions.single { it is EditorInputHintItem.Account && it.acct == "alex@remote.example" })
        val full = prefix + "@alex@remote.example"
        assertThat(component.model.value.statusText).isEqualTo(full)
        assertThat(component.model.value.statusCharactersLeft).isEqualTo(0)
        assertThat(component.header.model.value.sendButtonAvailable).isTrue()
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.status == full && it.visibility == StatusVisibility.DIRECT }) }
    }

    @Test
    fun directRetryKeepsDraftAndSubmissionKey() = runTest {
        val submissions = mutableListOf<NewStatusBundle>()
        val gateway = object : EditorComponentGateways.Api by api {
            override suspend fun sendStatus(bundle: NewStatusBundle): Status {
                submissions += bundle
                if (submissions.size == 1) error("Offline")
                return Responses.statusNormal
            }
        }
        val editor = createEditor(null, gateway, direct = true)
        val draft = "@a.b-c@example.org Hello!"
        editor.onTextInput(draft, draft.length to draft.length)
        editor.onSendButtonClick()
        assertThat(componentOutput.last() is ComponentOutput.Common.ErrorCaught).isTrue()
        assertThat(editor.model.value.statusText).isEqualTo(draft)
        assertThat(editor.model.value.sending).isFalse()
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        repeat(2) { editor.onSendButtonClick() }
        assertThat(submissions.size).isEqualTo(2)
        assertThat(submissions.first().status).isEqualTo(draft)
        assertThat(submissions.first().visibility).isEqualTo(StatusVisibility.DIRECT)
        assertThat(submissions.last().idempotencyKey).isEqualTo(submissions.first().idempotencyKey)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.StatusPublished(Responses.statusNormal))
    }

    @Test
    fun directReplyRequiresRecipientsAndDoesNotWidenVisibility() = runTest {
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex", "alex@example.org"), StatusVisibility.DIRECT))
        val prefill = "@alex @alex@example.org "
        assertThat(editor.model.value.statusText).isEqualTo(prefill)
        editor.header.onStatusVisibilitySelect(StatusVisibility.PRIVATE)
        editor.onTextInput("Hi", 2 to 2)
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        val draft = prefill + "Hi"
        editor.onTextInput(draft, draft.length to draft.length)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching { it.inReplyToId == "42" && it.status == draft && it.visibility == StatusVisibility.DIRECT })
        }
    }
}

abstract class EditorTestSession : ComponentTest<EditorComponent>() {
    protected val api: EditorComponentGateways.Api = mock {
        everySuspend { getServerEmojis() } returns Responses.emojis
        everySuspend { sendFile(any(), any(), onAccepted = any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { search(any()) } returns Responses.searchResponseDefault
        everySuspend { sendStatus(any()) } returns Responses.statusNormal
        everySuspend { sendStatusScheduled(any()) } returns Responses.statusScheduled
        everySuspend { updateFile(any(), any(), any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { getFile(any()) } returns Responses.buildAttachmentResponse(null, null)
    }

    protected val editorActiveModel: EditorComponent.Model
        get() = component.model.value

    protected val attachmentsActiveModel: EditorAttachmentsComponent.Model
        get() = component.attachments.model.value

    protected val emojisActiveModel: EditorEmojisComponent.Model
        get() = component.emojis.model.value

    protected val headerActiveModel: EditorHeaderComponent.Model
        get() = component.header.model.value

    protected val pollActiveModel: EditorPollComponent.Model
        get() = component.poll.model.value

    protected val warningActiveModel: EditorWarningComponent.Model
        get() = component.warning.model.value

    protected val database: EditorComponentGateways.Database = mock {
        everySuspend { cacheServerEmojis(any()) } returns Unit
        everySuspend { observeCachedEmojis() } returns flowOf(Instances.customEmojiList.groupBy { it.category })
        everySuspend { findEmojis(any()) } returns flowOf(Instances.customEmojiList)
        everySuspend { getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
    }

    protected val tools: EditorComponentGateways.Tools = EditorComponentToolsStub()

    protected val systemBack = BackDispatcher()
    protected val context: DefaultComponentContext = DefaultComponentContext(lifecycle, backHandler = systemBack)
    protected val storeFactory: DefaultStoreFactory = DefaultStoreFactory()

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    override fun createComponent(): EditorComponentDefault = createEditor(null)

    protected fun quoteEditor(target: QuoteTarget, version: Int = 7): EditorComponentDefault {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = version)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        return createEditor(null, quoteTarget = target)
    }

    protected fun createEditor(
        reply: ReplyTarget?,
        gateway: EditorComponentGateways.Api = api,
        quoteTarget: QuoteTarget? = null,
        direct: Boolean = false,
        preferences: UserPreferences = UserPreferences(),
    ): EditorComponentDefault =
        EditorComponentDefault(
            componentContext = if (!direct && reply == null && quoteTarget == null) context else context.childContext("response"),
            reply = reply,
            direct = direct,
            quoteTarget = quoteTarget,
            storeFactory = storeFactory,
            api = gateway,
            database = database,
            settings = EditorComponentSettingsStub(preferences),
            tools = tools,
            dispatchers = testDispatchers,
            editorOutput = { componentOutput.add(it) },
        )
}

class EditorInputToolsTest : EditorTestSession() {
    @Test
    fun pickingAHintPreservesQuoteAndApproval() = runTest {
        val target = QuoteTarget("048", "alex@example.org", StatusVisibility.PUBLIC, manual = true)
        val editor = quoteEditor(target)
        editor.onQuoteApprovalPolicySelect("followers")
        editor.onTextInput("#ab", 3 to 3)
        editor.onInputHintSelect(editor.model.value.suggestions.single())
        assertThat(editor.model.value.statusText).isEqualTo("#abstract")
        assertThat(editor.model.value.quoteTarget).isEqualTo(target)
        assertThat(editor.model.value.quoteApprovalPolicy).isEqualTo("followers")
    }

    @Test
    fun replyingKeepsPrefillAndAudienceAfterEmojiAndHintDismissal() = runTest {
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PRIVATE))
        editor.onTextInput("@alex #ab", 9 to 9)
        editor.onBackButtonClick()
        editor.onEmojisButtonClick()
        editor.onEmojiSelect(Instances.emoji)
        assertThat(editor.model.value.statusText).isEqualTo("@alex #ab:${Instances.emoji.shortcode}:")
        assertThat(editor.model.value.replyAuthor).isEqualTo("alex")
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
        assertThat(componentOutput.contains(ComponentOutput.StatusEditor.BackButtonClicked)).isFalse()
    }

    @Test
    fun backClosesSearchThenPanelWithoutDirtyingOrPoppingTheEditor() = runTest {
        component.onEmojisButtonClick()
        component.onEmojiQuery("abc")
        component.onBackButtonClick()
        assertThat(component.emojiQuery.value).isEqualTo(null)
        assertThat(emojisActiveModel.emojisContentVisible).isTrue()
        component.onBackButtonClick()
        assertThat(emojisActiveModel.emojisContentVisible).isFalse()
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        assertThat(componentOutput.contains(ComponentOutput.StatusEditor.BackButtonClicked)).isFalse()
    }

    @Test
    fun pollAndSelectionSurviveDismissalAndOnlyTheSelectedRangeIsReplaced() = runTest {
        component.onPollButtonClick()
        component.poll.onTextInput(pollActiveModel.options.first().id, "Yes")
        val poll = pollActiveModel
        component.onTextInput("a🌿b", 3 to 1)
        component.onEmojisButtonClick()
        val emoji = emojisActiveModel.emojis.values.first().first()
        component.emojis.onEmojiClick(emoji)
        component.onBackButtonClick()
        assertThat(editorActiveModel.statusText).isEqualTo("a:${emoji.shortcode}:b")
        val cursor = 3 + emoji.shortcode.length
        assertThat(editorActiveModel.statusTextSelection).isEqualTo(cursor to cursor)
        assertThat(pollActiveModel).isEqualTo(poll)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Changed)
    }
}

class EditorMetadataCloseTest : EditorTestSession() {
    @Test
    fun closeDuringMetadataWriteWaitsForSuccess() = runTest { savingAttachment(true) }

    @Test
    fun closeDuringMetadataWriteWaitsForFailure() = runTest { savingAttachment(false) }

    private fun savingAttachment(success: Boolean) {
        val image = Responses.buildAttachmentResponse(null, null)
        everySuspend { api.sendFile(any(), any(), onAccepted = any()) } returns image
        everySuspend { api.getFile(image.id) } returns image
        val response = CompletableDeferred<MediaAttachment>()
        val gateway = object : EditorComponentGateways.Api by api {
            override suspend fun updateFile(id: String, description: String?, focus: String?): MediaAttachment = response.await()
        }
        val editor = createEditor(ReplyTarget("42", "alex", listOf("alex"), StatusVisibility.PUBLIC), gateway)
        val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        editor.attachments.onWrappedFilesSelect(listOf(file))
        editor.attachments.onFileEdit(editor.attachments.model.value.attachments.single().serverCopy!!)
        val details = editor.attachmentDetailsDialog.value.child!!.instance
        details.onAttachmentDescriptionInput("Forest")
        details.onUpdateButtonClick()
        details.onBackButtonClick()
        assertThat(editor.draftForClose {}).isEqualTo(EditorComponent.Draft.Sending)
        if (success) response.complete(image) else response.completeExceptionally(IllegalStateException("Offline"))
        assertThat(editor.draftForClose {}).isEqualTo(EditorComponent.Draft.WithAttachments)
        assertThat(editor.attachmentDetailsDialog.value.child == null).isEqualTo(success)
    }
}

class EditorAudienceComponentTest : EditorTestSession() {
    @Test
    fun revokedQuoteCannotReappearOrPublishAfterDelayedSelection() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        val target = QuoteTarget("42", "alex@other.example", StatusVisibility.PUBLIC, false)
        val editor = createEditor(null, quoteTarget = target)
        editor.onTextInput("Draft", 1 to 4)
        editor.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        editor.header.onStatusVisibilityPickerRequest(true)
        editor.invalidateQuote()
        editor.onQuoteApprovalPolicySelect("followers")
        assertThat(editor.header.model.value.statusVisibilityPickerDisplayed).isFalse()
        assertThat(editor.model.value.quoteAvailable).isFalse()
        assertThat(editor.model.value.quoteTarget?.acct).isEqualTo("")
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        assertThat(editor.model.value.statusText).isEqualTo("Draft")
        assertThat(editor.model.value.statusTextSelection).isEqualTo(1 to 4)
    }

    @Test
    fun lostServerSupportSuppressesTheQuoteAndIgnoresLateRuleSelectionUntilRecovery() = runTest {
        val supported = Instances.instanceInfo.copy(config = Instances.instanceConfig.copy(mastodonApiVersion = 7))
        val cache = MutableStateFlow(supported)
        everySuspend { database.getCachedInstanceInfo() } returns cache
        val editor = createEditor(null, quoteTarget = QuoteTarget("42", "alex", StatusVisibility.PUBLIC, manual = true))
        editor.onTextInput("Keep this", 2 to 6)
        editor.header.onStatusVisibilitySelect(StatusVisibility.UNLISTED)
        editor.onQuoteApprovalPolicySelect("followers")
        cache.value = supported.copy(config = supported.config.copy(mastodonApiVersion = 6))
        editor.onQuoteApprovalPolicySelect("public")
        assertThat(editor.model.value.quoteAvailable).isFalse()
        assertThat(editor.model.value.quoteApprovalPolicy).isEqualTo(null)
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        cache.value = supported
        assertThat(editor.model.value.quoteAvailable).isTrue()
        assertThat(editor.header.model.value.statusVisibility).isEqualTo(StatusVisibility.UNLISTED)
        assertThat(editor.model.value.quoteApprovalPolicy).isEqualTo("followers")
        assertThat(editor.model.value.statusText).isEqualTo("Keep this")
        assertThat(editor.model.value.statusTextSelection).isEqualTo(2 to 6)
        assertThat(editor.header.model.value.sendButtonAvailable).isTrue()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun directSourceCannotBeShownOrSubmittedAsAQuote() = runTest {
        val editor = createEditor(null, quoteTarget = QuoteTarget("19", "hidden@example.org", StatusVisibility.DIRECT, manual = false))
        editor.onTextInput("Comment", 2 to 4)
        assertThat(editor.model.value.quoteAvailable).isFalse()
        assertThat(editor.canAcceptFiles).isFalse()
        assertThat(editor.header.model.value.sendButtonAvailable).isFalse()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun audienceSelectionDoesNotDropOrResubmitAttachments() = runTest {
        val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        component.attachments.onWrappedFilesSelect(listOf(file))
        val attached = component.attachments.model.value.attachments
        assertThat(attached).isNotEmpty()
        component.header.onStatusVisibilityPickerRequest(true)
        component.header.onStatusVisibilitySelect(StatusVisibility.PRIVATE)
        component.header.onStatusVisibilityPickerRequest(false)
        assertThat(component.attachments.model.value.attachments).isEqualTo(attached)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.WithAttachments)
        verifySuspend(exactly(1)) { api.sendFile(any(), any(), onAccepted = any()) }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }
}

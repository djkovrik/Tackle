package com.sedsoftware.tackle.editor.integration

import com.arkivanov.decompose.childContext
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.Instance.Config.Statuses
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.stubs.EditorComponentSettingsStub
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorAttachmentFlowTest : EditorTestSession() {
    private val settings = EditorComponentSettingsStub()
    private val config = Instances.instanceConfig.copy(mastodonApiVersion = 4)
    private val cache = MutableStateFlow(Instances.instanceInfo.copy(config = config))
    private val outputs = mutableListOf<ComponentOutput>()
    private val callbacks = mutableListOf<(Float) -> Unit>()
    private val uploads = mutableListOf<String>()
    private val png = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
    private val EditorComponent.files get() = attachments.model.value.attachments

    private fun photo(name: String) =
        PlatformFileWrapper(name, "png", "", "image/png", png.size.toLong(), "68 B") { png.copyOf() }

    private fun image(id: String) = Responses.buildAttachmentResponse(null, null).copy(id = id)

    private fun editor(
        quote: QuoteTarget? = null,
        direct: Boolean = false,
        upload: suspend (String, (String) -> Unit) -> MediaAttachment = { name, _ -> image(name) },
    ): EditorComponent {
        everySuspend { database.getCachedInstanceInfo() } returns cache
        everySuspend { api.deleteFile(any()) } returns Unit
        val gateway = object : EditorComponentGateways.Api by api {
            override suspend fun sendFile(
                file: PlatformFileWrapper,
                onUpload: (Float) -> Unit,
                thumbnail: PlatformFileWrapper?,
                description: String?,
                focus: String?,
                onAccepted: (String) -> Unit,
            ): MediaAttachment {
                check(file.readBytes().contentEquals(png))
                uploads += file.name
                callbacks += onUpload
                onUpload(0.5f)
                return upload(file.name, onAccepted)
            }
        }
        return EditorComponentDefault(
            context.childContext("media"), storeFactory, gateway, database, settings, tools, testDispatchers, { outputs.add(it) },
            quoteTarget = quote, direct = direct,
        )
    }

    @Test
    fun directSendNeedsBothAnUploadedFileAndACurrentRecipientWhenMediaIsAttached() = runTest {
        val pending = CompletableDeferred<MediaAttachment>()
        val editor = editor(direct = true) { _, _ -> pending.await() }
        val body = "@Jo Привет!"
        editor.onTextInput(body, 4 to 7)
        editor.onWarningButtonClick()
        editor.warning.onTextInput("Spoilers @warning")
        editor.attachments.onWrappedFilesSelect(listOf(photo("lake.png")))
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.onSendButtonClick()
        pending.complete(Responses.buildAttachmentResponse("Lake @alt", null).copy(id = "uploaded"))
        val attachment = editor.files.single()
        assertEquals(AttachedFile.Status.LOADED, attachment.status)
        assertTrue(editor.header.model.value.sendButtonAvailable)
        val first = editor.model.value
        assertEquals(listOf("@Jo"), first.recipients)

        val unaddressed = "Привет! jo@example.org https://example.org/@link"
        editor.onTextInput(unaddressed, 0 to 3)
        assertEquals(emptyList(), editor.model.value.recipients)
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.onSendButtonClick(first.schedule, first.textRevision)
        editor.onSendButtonClick()
        assertEquals(attachment, editor.files.single())
        assertEquals(EditorComponent.Draft.WithAttachments, editor.draftForClose {})
        assertEquals("Spoilers @warning", editor.warning.model.value.text)
        assertEquals(0 to 3, editor.model.value.statusTextSelection)
        assertEquals(StatusVisibility.DIRECT, editor.header.model.value.statusVisibility)

        editor.onTextInput(body, 4 to 7)
        assertNotEquals(first.textRevision, editor.model.value.textRevision)
        assertTrue(editor.header.model.value.sendButtonAvailable)
        editor.onSendButtonClick(first.schedule, first.textRevision)
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        assertEquals(listOf("lake.png"), uploads)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == body && it.visibility == StatusVisibility.DIRECT && it.language == "en" &&
                    it.mediaIds == listOf("uploaded") && it.sensitive && it.spoilerText == "Spoilers @warning"
            })
        }
    }

    @Test
    fun inputToolsLeavePendingUploadAndCloseDecisionIntact() = runTest {
        val pending = CompletableDeferred<MediaAttachment>()
        val editor = editor { _, _ -> pending.await() }
        editor.attachments.onWrappedFilesSelect(listOf(photo("a.png")))
        val before = editor.files.single()
        editor.onTextInput("#ab", 3 to 3)
        editor.onInputHintSelect(editor.model.value.suggestions.single())
        editor.onEmojisButtonClick()
        editor.emojis.onEmojiClick(editor.emojis.model.value.emojis.values.first().first())
        editor.onBackButtonClick()
        assertEquals(before, editor.files.single())
        assertEquals(EditorComponent.Draft.WithAttachments, editor.draftForClose {})
        assertEquals(listOf("a.png"), uploads)
        pending.complete(image("a"))
        assertEquals(AttachedFile.Status.LOADED, editor.files.single().status)
    }

    @Test
    fun progressBelongsToEachUploadAttempt() = runTest {
        val pending = List(3) { CompletableDeferred<MediaAttachment>() }
        val editor = editor { _, _ -> pending[uploads.lastIndex].await() }
        editor.attachments.onWrappedFilesSelect(listOf(photo("a.png"), photo("b.png")))
        callbacks[0](0.1f)
        callbacks[1](0.6f)
        assertEquals(listOf(0.1f, 0.6f), editor.files.map { it.uploadProgress })
        pending[0].completeExceptionally(IllegalStateException("Offline"))
        editor.attachments.onFileRetry(editor.files.first().id)
        callbacks[2](0.2f)
        callbacks[1](0.9f)
        callbacks[0](1f)
        assertEquals(listOf(0.2f, 0.9f), editor.files.map { it.uploadProgress })
        pending[1].complete(image("b"))
        pending[2].complete(image("a"))
        assertEquals(listOf("a", "b"), editor.files.map { it.serverCopy?.id })
    }

    @Test
    fun interleavedUploadsRetainIdentityAcrossRetryAndMetadataFailure() = runTest {
        val pending = CompletableDeferred<MediaAttachment>()
        val editor = editor { name, _ -> if (uploads.size == 1) pending.await() else image(name) }
        val files = editor.attachments
        editor.onTextInput("Keep this", 2 to 6)
        editor.onWarningButtonClick()
        editor.warning.onTextInput("Weather")
        files.onWrappedFilesSelect(listOf(photo("one.png"), photo("two.png")))
        val (first, second) = editor.files
        assertEquals(AttachedFile.Status.LOADING, first.status)
        assertEquals(AttachedFile.Status.LOADED, second.status)
        pending.completeExceptionally(IllegalStateException("Offline"))
        assertEquals(AttachedFile.Status.ERROR, editor.files.first().status)
        editor.onPollButtonClick()
        assertFalse(editor.poll.model.value.pollContentVisible)
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        repeat(2) { files.onFileRetry(first.id) }
        assertEquals(listOf("one.png", "two.png", "one.png"), uploads)
        assertEquals(listOf(first.id, second.id), editor.files.map { it.id })
        val untouched = editor.files.first()
        val target = assertNotNull(second.serverCopy)
        everySuspend { api.getFile(target.id) } returns target
        files.onFileEdit(target)
        val details = assertNotNull(editor.attachmentDetailsDialog.value.child).instance
        details.onAttachmentDescriptionInput("Lake")
        details.onAttachmentFocusInput(-0.25f, 0.5f)
        files.onFileDelete(second.id)
        assertEquals(2, editor.files.size)
        everySuspend { api.updateFile(target.id, "Lake", "-0.25,0.5") } throws IllegalStateException("Offline")
        details.onUpdateButtonClick()
        assertTrue(details.model.value.saveFailed)
        assertEquals("Lake", details.model.value.description)
        assertEquals(-0.25f to 0.5f, details.model.value.focus)
        assertEquals(target, editor.files.last().serverCopy)
        val saved = Responses.buildAttachmentResponse("Lake", "-0.25,0.5").copy(id = target.id)
        everySuspend { api.updateFile(target.id, "Lake", "-0.25,0.5") } returns saved
        details.onUpdateButtonClick()
        assertNull(editor.attachmentDetailsDialog.value.child)
        assertEquals(untouched, editor.files.first())
        assertEquals(saved, editor.files.last().serverCopy)
        assertEquals(2 to 6, editor.model.value.statusTextSelection)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == "Keep this" && it.spoilerText == "Weather" && it.sensitive &&
                    it.mediaIds == listOf("one.png", "two.png") && it.pollOptions.isEmpty()
            })
        }
    }

    @Test
    fun cancelledUploadCannotReplaceAnotherSelectionOfTheSameFile() = runTest {
        val late = CompletableDeferred<MediaAttachment>()
        val editor = editor { _, accepted ->
            if (uploads.size == 1) {
                withContext(NonCancellable) { late.await().also { accepted(it.id) } }
            } else {
                image("new")
            }
        }
        val photo = photo("repeat.png")
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(photo))
        val oldId = editor.files.single().id
        files.onFileDelete(oldId)
        assertEquals(EditorComponent.Draft.Clean, editor.draftForClose {})
        files.onWrappedFilesSelect(listOf(photo))
        val replacement = editor.files.single()
        assertNotEquals(oldId, replacement.id)
        late.complete(image("old"))
        files.onFileDelete(oldId)
        files.onFileRetry(oldId)
        files.onFileEdit(image("old"))
        assertNull(editor.attachmentDetailsDialog.value.child)
        assertEquals(replacement, editor.files.single())
        verifySuspend(exactly(1)) { api.deleteFile("old") }
        files.onFileDelete(replacement.id)
        verifySuspend(exactly(1)) { api.deleteFile("new") }
        assertTrue(editor.files.isEmpty())
        assertTrue(editor.canAcceptFiles)
        editor.onPollButtonClick()
        assertTrue(editor.poll.model.value.pollContentVisible)
        files.onWrappedFilesSelect(listOf(photo))
        assertEquals(2, uploads.size)
    }

    @Test
    fun publishingReplacementDoesNotProtectTheRemovedUpload() = runTest {
        val late = CompletableDeferred<MediaAttachment>()
        val editor = editor { name, accepted ->
            if (name == "removed.png") {
                withContext(NonCancellable) { late.await().also { accepted(it.id) } }
            } else {
                image("published")
            }
        }
        editor.attachments.onWrappedFilesSelect(listOf(photo("removed.png"), photo("kept.png")))
        editor.attachments.onFileDelete(editor.files.first().id)
        editor.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.mediaIds == listOf("published") }) }
        late.complete(image("removed"))
        verifySuspend(exactly(1)) { api.deleteFile("removed") }
        verifySuspend(exactly(0)) { api.deleteFile("published") }
    }

    @Test
    fun lateUploadFailureDoesNotReachTheReplacementSession() = runTest {
        val pending = CompletableDeferred<MediaAttachment>()
        val editor = editor { _, _ -> pending.await() }
        editor.attachments.onWrappedFilesSelect(listOf(photo("old.png")))
        settings.currentSession = false
        pending.completeExceptionally(IllegalStateException("Expired session"))
        assertEquals(AttachedFile.Status.ERROR, editor.files.single().status)
        assertTrue(outputs.filterIsInstance<ComponentOutput.Common.ErrorCaught>().isEmpty())
    }

    @Test
    fun pickerReturnsAfterLimitDropsBelowExistingSelection() = runTest {
        val editor = editor()
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(photo("a.png"), photo("b.png"), photo("c.png")))
        val original = editor.files
        assertTrue(editor.canAcceptFiles)
        val picker = CompletableDeferred<PlatformFileWrapper>()
        val selection = launch(start = CoroutineStart.UNDISPATCHED) {
            files.onWrappedFilesSelect(listOf(picker.await()))
        }
        cache.value = cache.value.copy(config = config.copy(statuses = Statuses(maxCharacters = 500, maxMediaAttachments = 2)))
        picker.complete(photo("d.png"))
        selection.join()
        assertEquals(original, editor.files)
        assertEquals(listOf("a.png", "b.png", "c.png"), uploads)
        assertFalse(editor.canAcceptFiles)
        assertFalse(editor.header.model.value.sendButtonAvailable)
        editor.onSendButtonClick()
        editor.scheduleTestPost()
        editor.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        files.onFileDelete(original[1].id)
        assertFalse(editor.canAcceptFiles)
        assertTrue(editor.header.model.value.sendButtonAvailable)
        repeat(2) { editor.onSendButtonClick() }
        verifySuspend(exactly(1)) { api.sendStatusScheduled(matching { it.mediaIds == listOf("a.png", "c.png") }) }
    }

    @Test
    fun addReopensOnlyBelowTheCurrentCapAndOldEditCannotReopenAfterReplacement() = runTest {
        val editor = editor()
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(photo("a.png"), photo("b.png"), photo("c.png")))
        cache.value = cache.value.copy(config = config.copy(statuses = Statuses(maxCharacters = 500, maxMediaAttachments = 2)))
        val old = editor.files.first()
        files.onFileDelete(old.id)
        assertFalse(editor.canAcceptFiles)
        files.onFileDelete(editor.files.first().id)
        assertTrue(editor.canAcceptFiles)
        files.onWrappedFilesSelect(listOf(photo("d.png")))
        files.onFileEdit(assertNotNull(old.serverCopy))
        assertNull(editor.attachmentDetailsDialog.value.child)
        assertEquals(listOf("c.png", "d.png"), editor.files.map { it.serverCopy?.id })
    }

    @Test
    fun mismatchedMetadataCannotReplaceTheDraftOrDismissAnotherEditor() = runTest {
        val editor = editor()
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(photo("first.png"), photo("second.png")))
        val original = editor.files
        val first = assertNotNull(original.first().serverCopy)
        val second = assertNotNull(original.last().serverCopy)
        everySuspend { api.getFile(first.id) } returns first
        everySuspend { api.getFile(second.id) } returns second
        everySuspend { api.updateFile(first.id, "Keep", null) } returns second
        files.onFileEdit(first)
        val old = assertNotNull(editor.attachmentDetailsDialog.value.child).instance
        old.onAttachmentDescriptionInput("Keep")
        old.onUpdateButtonClick()
        assertTrue(old.model.value.saveFailed)
        assertEquals("Keep", old.model.value.description)
        assertEquals(original, editor.files)
        old.onBackButtonClick()
        files.onFileEdit(second)
        val current = assertNotNull(editor.attachmentDetailsDialog.value.child).instance
        old.onBackButtonClick()
        old.onUpdateButtonClick()
        assertEquals(current, editor.attachmentDetailsDialog.value.child?.instance)
        assertEquals(original, editor.files)
        verifySuspend(exactly(1)) { api.updateFile(first.id, "Keep", null) }
    }

    @Test
    fun staleSessionCannotEditRemoveOrAppend() = runTest {
        val editor = editor()
        val files = editor.attachments
        files.onWrappedFilesSelect(listOf(photo("a.png")))
        val original = editor.files.single()
        settings.currentSession = false
        files.onFileEdit(assertNotNull(original.serverCopy))
        files.onFileDelete(original.id)
        files.onWrappedFilesSelect(listOf(photo("b.png")))
        editor.onSendButtonClick()
        assertNull(editor.attachmentDetailsDialog.value.child)
        assertEquals(listOf(original), editor.files)
        assertEquals(listOf("a.png"), uploads)
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun pickerResultCannotAddMediaToQuote() = runTest {
        val editor = editor(QuoteTarget("19", "author@example.org", StatusVisibility.PUBLIC, manual = false))
        editor.attachments.onWrappedFilesSelect(listOf(photo("a.png")))
        assertTrue(uploads.isEmpty())
        assertTrue(editor.files.isEmpty())
    }
}

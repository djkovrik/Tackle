package com.sedsoftware.tackle.editor.attachments.store

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsGateways
import com.sedsoftware.tackle.editor.attachments.Instances
import com.sedsoftware.tackle.editor.attachments.Responses
import com.sedsoftware.tackle.editor.attachments.domain.EditorAttachmentsManager
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Intent
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Label
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class ProcessingAttachmentsStoreTest : StoreTest<Intent, State, Label>() {

    private val slow = Instances.imageNormal.copy(name = "processing.jpg")
    private val ready = Responses.sendFileCorrectResponse
    private var result = CompletableDeferred<MediaAttachment>()
    private var attempts = 0
    private var cancelled = false
    private val deleted = mutableListOf<String>()
    private var deleteError: Throwable? = null

    @BeforeTest
    fun beforeTest() {
        setUp()
        store.init()
        store.accept(Intent.UpdateInstanceConfig(Instances.config))
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun onlyReadyFilesShouldCountAfterSelectionAndDeletion() = runTest {
        store.accept(Intent.OnFilesSelected(listOf(slow)))
        store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal, Instances.imageBig)))
        val processing = store.state.selectedFiles.first()
        assertThat(processing.status).isEqualTo(AttachedFile.Status.LOADING)
        assertThat(processing.serverCopy).isNull()
        assertCounts(selected = 2, loaded = 1)

        store.accept(Intent.OnFileDeleted(store.state.selectedFiles.last().id))
        assertCounts(selected = 1, loaded = 0)
        result.complete(ready)
        assertCounts(selected = 1, loaded = 1)
        assertThat(store.state.selectedFiles.single().serverCopy).isEqualTo(ready)
    }

    @Test
    fun failedProcessingShouldAllowOneRetryAtATime() = runTest {
        configureApi(4)
        store.accept(Intent.OnFilesSelected(listOf(slow)))
        result.completeExceptionally(TackleException.FileNotAvailable)
        val failed = store.state.selectedFiles.single()
        assertThat(failed.status).isEqualTo(AttachedFile.Status.ERROR)
        assertThat(labels.filterIsInstance<Label.ErrorCaught>().single().throwable).isEqualTo(TackleException.FileNotAvailable)
        result = CompletableDeferred()
        val retry = Intent.OnFileRetryClicked(failed.id)
        store.accept(retry)
        store.accept(retry)
        assertThat(deleted).isEqualTo(listOf("pending-1"))
        assertThat(store.state.selectedFiles.single().status).isEqualTo(AttachedFile.Status.LOADING)
        result.complete(ready.copy(id = "pending-2"))
        store.accept(retry)
        assertThat(attempts).isEqualTo(2)
        assertThat(store.state.selectedFiles.single().status).isEqualTo(AttachedFile.Status.LOADED)
        assertCounts(selected = 1, loaded = 1)
        store.accept(Intent.OnFileDeleted(failed.id))
        assertThat(deleted).isEqualTo(listOf("pending-1", "pending-2"))
    }

    @Test
    fun deletionShouldCancelProcessingWithoutAnErrorOrLateResult() = runTest {
        configureApi(4)
        store.accept(Intent.OnFilesSelected(listOf(slow)))
        val id = store.state.selectedFiles.single().id
        store.accept(Intent.OnFileDeleted(id))
        assertThat(cancelled).isTrue()
        store.accept(Intent.OnFileDeleted(id))
        store.accept(Intent.OnFileRetryClicked(id))
        result.complete(ready)
        assertThat(attempts).isEqualTo(1)
        assertThat(store.state.selectedFiles).isEmpty()
        assertThat(labels.filterIsInstance<Label.ErrorCaught>()).isEmpty()
        assertCounts(selected = 0, loaded = 0)
        assertThat(deleted).isEqualTo(listOf("pending-1"))
    }

    @Test
    fun deletingReadyFileTwiceShouldRemoveServerCopyOnce() = runTest {
        configureApi(4)
        store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal)))
        val delete = Intent.OnFileDeleted(store.state.selectedFiles.single().id)
        store.accept(delete)
        store.accept(delete)
        store.dispose()
        assertThat(deleted).isEqualTo(listOf(ready.id))
    }

    @Test
    fun deleteFailureReportsErrorWithoutRestoringRemovedFile() = runTest {
        configureApi(4)
        deleteError = TackleException.FileNotAvailable
        store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal)))
        store.accept(Intent.OnFileDeleted(store.state.selectedFiles.single().id))
        assertThat(store.state.selectedFiles).isEmpty()
        assertThat(labels.filterIsInstance<Label.ErrorCaught>().single().throwable).isEqualTo(deleteError)
    }

    @Test
    fun unknownAndOlderServersShouldOnlyRemoveLocalFiles() = runTest {
        listOf(null, 3).forEach { version ->
            configureApi(version)
            store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal)))
            store.accept(Intent.OnFileDeleted(store.state.selectedFiles.single().id))
            assertThat(store.state.selectedFiles).isEmpty()
        }
        store.dispose()
        assertThat(deleted).isEmpty()
    }

    @Test
    fun disposingDraftShouldRemoveReadyAndProcessingFiles() = runTest {
        configureApi(5)
        store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal, slow)))
        store.dispose()
        assertThat(cancelled).isTrue()
        assertThat(deleted.sorted()).isEqualTo(listOf(ready.id, "pending-1").sorted())
    }

    @Test
    fun disposingAfterPublishingShouldKeepAttachedFiles() = runTest {
        configureApi(4)
        store.accept(Intent.OnFilesSelected(listOf(Instances.imageNormal)))
        store.accept(Intent.SetSubmissionActive(true))
        store.dispose()
        assertThat(deleted).isEmpty()
    }

    private fun configureApi(version: Int?) {
        store.accept(Intent.UpdateInstanceConfig(Instances.config.copy(mastodonApiVersion = version)))
    }

    private fun assertCounts(selected: Int, loaded: Int) {
        assertThat(labels.filterIsInstance<Label.PendingAttachmentsCountUpdated>().last().count).isEqualTo(selected)
        assertThat(labels.filterIsInstance<Label.LoadedAttachmentsCountUpdated>().last().count).isEqualTo(loaded)
    }

    override fun createStore(): EditorAttachmentsStore {
        val api = object : EditorAttachmentsGateways.Api {
            override suspend fun deleteFile(id: String) {
                deleted.add(id)
                deleteError?.let { throw it }
            }

            override suspend fun sendFile(
                file: PlatformFileWrapper,
                onUpload: (Float) -> Unit,
                thumbnail: PlatformFileWrapper?,
                description: String?,
                focus: String?,
                onAccepted: (String) -> Unit,
            ): MediaAttachment {
                if (file != slow) return ready.also { onAccepted(it.id) }
                attempts++
                onUpload(1f)
                onAccepted("pending-$attempts")
                return try {
                    result.await()
                } catch (error: CancellationException) {
                    cancelled = true
                    throw error
                }
            }
        }
        return EditorAttachmentsStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = EditorAttachmentsManager(api),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
    }
}

package com.sedsoftware.tackle.editor.details.store

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsGateways
import com.sedsoftware.tackle.editor.details.Responses
import com.sedsoftware.tackle.editor.details.domain.EditorAttachmentDetailsManager
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.Intent
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.Label
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class EditorAttachmentDetailsStoreTest :
    StoreTest<EditorAttachmentDetailsStore.Intent, EditorAttachmentDetailsStore.State, EditorAttachmentDetailsStore.Label>() {

    private val attachmentType: MediaAttachmentType = MediaAttachmentType.IMAGE
    private val attachmentUrl: String = "url"
    private val attachmentId: String = "id"
    private val attachmentImageParams: AttachmentParams = AttachmentParams(123, 123, 1f, "blurhash")

    private val api: EditorAttachmentDetailsGateways.Api = mock {
        everySuspend { getFile(any()) } returns Responses.basicResponse
        everySuspend { updateFile(any(), any(), any()) } returns Responses.basicResponse
    }

    private var pendingLoad: CompletableDeferred<MediaAttachment>? = null
    private var pendingSave: CompletableDeferred<MediaAttachment>? = null
    private var saves = 0
    private val manager = EditorAttachmentDetailsManager(object : EditorAttachmentDetailsGateways.Api {
        override suspend fun getFile(id: String): MediaAttachment = pendingLoad?.await() ?: api.getFile(id)

        override suspend fun updateFile(id: String, description: String?, focus: String?): MediaAttachment {
            saves++
            return pendingSave?.await() ?: api.updateFile(id, description, focus)
        }
    })

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `store init should load attachment data`() = runTest {
        // given
        // when
        store.init()
        // then
        assertThat(store.state.initialDescription).isEqualTo(Responses.basicResponse.description)
        assertThat(store.state.description).isEqualTo(Responses.basicResponse.description)

        assertThat(store.state.initialFocus).isEqualTo(
            Responses.basicResponse.meta?.focus?.x to
                    Responses.basicResponse.meta?.focus?.y
        )

        assertThat(store.state.focus).isEqualTo(
            Responses.basicResponse.meta?.focus?.x to
                    Responses.basicResponse.meta?.focus?.y
        )

        assertThat(store.state.dataChanged).isFalse()
    }

    @Test
    fun `failed store init show show an error message`() = runTest {
        // given
        // when
        everySuspend { api.getFile(any()) } throws IllegalStateException("Test")
        store.init()
        // then
        assertThat(labels.count { it is EditorAttachmentDetailsStore.Label.ErrorCaught }).isEqualTo(1)
        assertThat(store.state.loadFailed).isTrue()
        store.accept(Intent.OnAlternateTextInput("ignored"))
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(saves).isEqualTo(0)
        everySuspend { api.getFile(any()) } returns Responses.basicResponse
        store.accept(Intent.RetryLoad)
        assertThat(store.state.loadFailed).isFalse()
        assertThat(store.state.description).isEqualTo(Responses.basicResponse.description)
    }

    @Test
    fun `clearing description should not update focus`() = runTest {
        store.init()
        store.accept(Intent.OnAlternateTextInput(""))
        store.accept(Intent.SendAttachmentUpdate)
        verifySuspend { api.updateFile(attachmentId, "", null) }
    }

    @Test
    fun `resetting focus should omit unchanged description`() = runTest {
        store.init()
        store.accept(Intent.OnFocusInput(0f, 0f))
        store.accept(Intent.SendAttachmentUpdate)
        verifySuspend { api.updateFile(attachmentId, null, "0.0,0.0") }
    }

    @Test
    fun `edits and duplicate saves should be ignored during requests`() = runTest {
        val load = CompletableDeferred<MediaAttachment>().also { pendingLoad = it }
        val save = CompletableDeferred<MediaAttachment>().also { pendingSave = it }
        store.init()
        assertThat(store.state.loading).isTrue()
        store.accept(Intent.OnAlternateTextInput("ignored"))
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(store.state.description).isEqualTo("")
        load.complete(Responses.basicResponse)
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(saves).isEqualTo(0)
        store.accept(Intent.OnAlternateTextInput("changed"))
        store.accept(Intent.SendAttachmentUpdate)
        store.accept(Intent.OnFocusInput(0f, 0f))
        store.accept(Intent.OnAlternateTextInput("ignored"))
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(store.state.loading).isTrue()
        assertThat(store.state.dataChanged).isFalse()
        assertThat(store.state.description).isEqualTo("changed")
        assertThat(store.state.focus).isEqualTo(1f to 1f)
        save.complete(Responses.basicResponse.copy(description = "changed"))
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(store.state.loading).isFalse()
        assertThat(store.state.dataChanged).isFalse()
        assertThat(saves).isEqualTo(1)
        assertThat(labels.single()).isEqualTo(Label.AttachmentDataUpdated(Responses.basicResponse.copy(description = "changed")))
    }

    @Test
    fun audioIgnoresFocusEvenWithAPreviewUrl() = runTest {
        val audio = EditorAttachmentDetailsStoreProvider(
            DefaultStoreFactory(), manager, Dispatchers.Unconfined, Dispatchers.Unconfined,
        ).create(MediaAttachmentType.AUDIO, attachmentUrl, attachmentId, attachmentImageParams)
        try {
            val original = audio.state.focus
            audio.accept(Intent.OnFocusInput(-0.5f, 0f))
            assertThat(audio.state.focus).isEqualTo(original)
            audio.accept(Intent.OnAlternateTextInput("Waves"))
            audio.accept(Intent.SendAttachmentUpdate)
            verifySuspend { api.updateFile(attachmentId, "Waves", null) }
        } finally {
            audio.dispose()
        }
    }

    @Test
    fun `OnAlternateTextInput should update state text`() = runTest {
        // given
        val alternateText = "Alt text"
        // when
        store.init()
        store.accept(EditorAttachmentDetailsStore.Intent.OnAlternateTextInput(alternateText))
        // then
        assertThat(store.state.description).isEqualTo(alternateText)
        assertThat(store.state.dataChanged).isTrue()
    }

    @Test
    fun `OnFocusInput should update state focus`() = runTest {
        // given
        val alternateFocus = -0.5f to 0.5f
        // when
        store.init()
        store.accept(EditorAttachmentDetailsStore.Intent.OnFocusInput(alternateFocus.first, alternateFocus.second))
        // then
        assertThat(store.state.focus).isEqualTo(alternateFocus)
        assertThat(store.state.dataChanged).isTrue()
    }

    @Test
    fun `successful SendAttachmentUpdate should send update`() = runTest {
        // given
        val alternateText = "Alt text"
        val alternateFocus = -0.5f to 0.5f
        // when
        store.init()
        store.accept(EditorAttachmentDetailsStore.Intent.OnAlternateTextInput(alternateText))
        store.accept(EditorAttachmentDetailsStore.Intent.OnFocusInput(alternateFocus.first, alternateFocus.second))
        store.accept(EditorAttachmentDetailsStore.Intent.SendAttachmentUpdate)
        // then
        assertThat(labels).contains(Label.AttachmentDataUpdated(Responses.basicResponse))
    }

    @Test
    fun `failed SendAttachmentUpdate should show an error`() = runTest {
        // given
        val alternateText = "Alt text"
        val alternateFocus = -0.5f to 0.5f
        // when
        store.init()
        store.accept(EditorAttachmentDetailsStore.Intent.OnAlternateTextInput(alternateText))
        store.accept(EditorAttachmentDetailsStore.Intent.OnFocusInput(alternateFocus.first, alternateFocus.second))
        everySuspend { api.updateFile(any(), any(), any()) } throws IllegalStateException("Test")
        store.accept(EditorAttachmentDetailsStore.Intent.SendAttachmentUpdate)
        // then
        assertThat(labels.count { it is EditorAttachmentDetailsStore.Label.ErrorCaught }).isEqualTo(1)
        assertThat(store.state.saveFailed).isTrue()
        assertThat(store.state.description).isEqualTo(alternateText)
        assertThat(store.state.focus).isEqualTo(alternateFocus)
        assertThat(store.state.dataChanged).isTrue()
        everySuspend { api.updateFile(any(), any(), any()) } returns Responses.basicResponse
        store.accept(Intent.SendAttachmentUpdate)
        assertThat(labels.last()).isEqualTo(Label.AttachmentDataUpdated(Responses.basicResponse))
        assertThat(store.state.saveFailed).isFalse()
        assertThat(saves).isEqualTo(2)
    }

    override fun createStore():
            Store<EditorAttachmentDetailsStore.Intent, EditorAttachmentDetailsStore.State, EditorAttachmentDetailsStore.Label> =
        EditorAttachmentDetailsStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(attachmentType, attachmentUrl, attachmentId, attachmentImageParams, false)
}

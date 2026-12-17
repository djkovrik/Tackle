package com.sedsoftware.tackle.editor.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.EditGateway
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class EditComponentTest : ComponentTest<EditComponent>() {
    private val post = Responses.statusNormal
    private val failure = IllegalStateException("offline")
    private var offline = true
    private var response = CompletableDeferred<Status>()
    private val gateway = object : EditGateway {
        override val ownId = post.account.id
        override suspend fun getStatus(id: String) = post
        override suspend fun minPollSeconds() = 0L
        override suspend fun getStatusSource(id: String): StatusSource {
            if (offline) throw failure
            return StatusSource(id, "Source", "Warning")
        }
        override suspend fun updateStatus(id: String, edit: StatusUpdate) = response.await()
    }

    @BeforeTest
    fun start() = setUp()

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun failedLoadCanBeDismissed() = runTest {
        assertThat(component.model.value.loadFailed).isTrue()
        component.onBack()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.BackButtonClicked)
    }

    @Test
    fun backIsBlockedDuringSaveAndRetryEmitsOnlyTheSuccessfulUpdate() = runTest {
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))
        offline = false
        component.onRetry()
        assertThat(component.model.value.text).isEqualTo("Source")
        component.onTextChanged("Revised")
        component.onSpoilerChanged("")
        component.onSensitiveChanged(true)
        val draft = component.model.value
        assertThat(draft.canSave).isTrue()
        component.onSave()
        component.onBack()
        assertThat(component.model.value.saving).isTrue()
        response.completeExceptionally(failure)
        assertThat(component.model.value).isEqualTo(draft.copy(saveFailed = true))
        val updated = post.copy(content = "Revised", sensitive = true)
        response = CompletableDeferred(updated)
        component.onSave()
        val errors = componentOutput.filterIsInstance<ComponentOutput.Common.ErrorCaught>()
        assertThat(errors.map { it.throwable.message }).isEqualTo(listOf("offline", "offline"))
        assertThat(componentOutput.drop(errors.size)).isEqualTo(listOf(ComponentOutput.StatusEditor.StatusUpdated(updated)))
    }

    override fun createComponent(): EditComponent = EditComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), gateway, post.id, testDispatchers, componentOutput::add,
    )
}

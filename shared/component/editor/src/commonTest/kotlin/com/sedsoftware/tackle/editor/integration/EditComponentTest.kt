package com.sedsoftware.tackle.editor.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.instancekeeper.InstanceKeeperDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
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
    private var limit = 500
    private val writes = mutableListOf<StatusUpdate>()
    private var response = CompletableDeferred<Status>()
    private val gateway = object : EditGateway {
        override val ownId = post.account.id
        override suspend fun limits() = EditGateway.Limits(limit, reservedPerUrl = 12)
        override suspend fun getStatus(id: String) = post
        override suspend fun getStatusSource(id: String): StatusSource {
            if (offline) throw failure
            return StatusSource(id, "Source", "Warning")
        }
        override suspend fun updateStatus(id: String, edit: StatusUpdate): Status {
            writes.add(edit)
            return response.await()
        }
    }

    @BeforeTest
    fun start() = setUp()

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun successfulWriteBetweenOwnersIsConsumedOnceAfterResume() = runTest {
        offline = false
        val keeper = InstanceKeeperDispatcher()
        val outputs = mutableListOf<ComponentOutput>()
        fun attach(owner: LifecycleRegistry) = EditComponentDefault(
            DefaultComponentContext(owner, instanceKeeper = keeper), DefaultStoreFactory(),
            gateway, post.id, testDispatchers, outputs::add,
        )
        val first = LifecycleRegistry()
        val original = attach(first)
        first.resume()
        original.onTextChanged("Between owners")
        original.onSave()
        assertThat(original.model.value.saving).isTrue()
        first.destroy()
        val saved = post.copy(content = "Between owners")
        response.complete(saved)
        assertThat(outputs.isEmpty()).isTrue()
        val second = LifecycleRegistry()
        val restored = attach(second)
        second.resume()
        assertThat(restored.model.value.saving).isFalse()
        assertThat(restored.model.value.dirty).isFalse()
        restored.onSave()
        second.destroy()
        val third = LifecycleRegistry()
        try {
            val again = attach(third)
            third.resume()
            assertThat(writes.single().text).isEqualTo("Between owners")
            assertThat(outputs.single()).isEqualTo(ComponentOutput.StatusEditor.StatusUpdated(saved))
            again.onBack()
            assertThat(outputs.last()).isEqualTo(ComponentOutput.StatusEditor.BackButtonClicked)
        } finally {
            third.destroy()
            keeper.destroy()
        }
    }

    @Test
    fun recreationKeepsTheDirtyStoreAndRoutesSuccessOnlyToItsNewOwner() = runTest {
        offline = false
        val keeper = InstanceKeeperDispatcher()
        val outputs = mutableListOf<ComponentOutput>()
        fun attach(owner: LifecycleRegistry) = EditComponentDefault(
            DefaultComponentContext(owner, instanceKeeper = keeper), DefaultStoreFactory(),
            gateway, post.id, testDispatchers, outputs::add,
        )
        val first = LifecycleRegistry()
        val original = attach(first)
        first.resume()
        original.onTextChanged("Retained")
        first.destroy()
        val second = LifecycleRegistry()
        try {
            val restored = attach(second)
            second.resume()
            assertThat(restored.model.value.text).isEqualTo("Retained")
            original.onSave()
            assertThat(writes.isEmpty()).isTrue()
            restored.onSave()
            val saved = post.copy(content = "Retained")
            response.complete(saved)
            assertThat(writes.single().text).isEqualTo("Retained")
            assertThat(outputs.single()).isEqualTo(ComponentOutput.StatusEditor.StatusUpdated(saved))
        } finally {
            second.destroy()
            keeper.destroy()
        }
    }

    @Test
    fun failedLoadCanBeDismissed() = runTest {
        assertThat(component.model.value.loadFailed).isTrue()
        component.onBack()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.StatusEditor.BackButtonClicked)
    }

    @Test
    fun countIncludesWarningAndWeightedLinkAndNeverTruncatesOverflow() = runTest {
        offline = false
        limit = 21
        component.onRetry()
        val exact = "🙂 https://example.org/long-path"
        component.onTextChanged(exact)
        assertThat(component.model.value.remaining).isEqualTo(0)
        assertThat(component.model.value.canSave).isTrue()
        component.onSpoilerChanged("Warning!")
        assertThat(component.model.value.remaining).isEqualTo(-1)
        assertThat(component.model.value.text).isEqualTo(exact)
        assertThat(component.model.value.spoilerText).isEqualTo("Warning!")
        assertThat(component.model.value.canSave).isFalse()
        component.onSave()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun unknownLimitPreventsSubmission() = runTest {
        offline = false
        limit = -1
        component.onRetry()
        component.onTextChanged("Draft")
        assertThat(component.model.value.remaining).isEqualTo(null)
        assertThat(component.model.value.canSave).isFalse()
        component.onSave()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun changedPostInvalidatesDraftButReactionCountsDoNot() = runTest {
        offline = false
        component.onRetry()
        component.onTextChanged("Draft")
        component.onSourceChanged(post.copy(favouritesCount = post.favouritesCount + 1))
        assertThat(component.model.value.canSave).isTrue()
        component.onSourceChanged(post.copy(content = "Another revision"))
        assertThat(component.model.value.unavailable).isTrue()
        assertThat(component.model.value.canSave).isFalse()
        component.onSave()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun invalidDraftNeedsConsentAndCancelledDiscardCannotCloseIt() = runTest {
        offline = false
        component.onRetry()
        component.onTextChanged("   ")
        val draft = component.model.value
        assertThat(draft.dirty).isTrue()
        assertThat(draft.canSave).isFalse()
        component.onSave()
        component.onBack()
        assertThat(component.model.value.confirmingDiscard).isTrue()
        component.onKeepEditing()
        component.onDiscard()
        assertThat(component.model.value).isEqualTo(draft)
        assertThat(componentOutput.size).isEqualTo(1) // Only the initial load failure.
        component.onBack()
        component.onDiscard()
        assertThat(componentOutput.drop(1)).isEqualTo(listOf(ComponentOutput.StatusEditor.BackButtonClicked))
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun revertingSensitivityRestoresCleanExitWithoutChangingWarning() = runTest {
        offline = false
        component.onRetry()
        component.onSensitiveChanged(true)
        assertThat(component.model.value.canSave).isTrue()
        assertThat(component.model.value.spoilerText).isEqualTo("Warning")
        component.onSensitiveChanged(false)
        assertThat(component.model.value.dirty).isFalse()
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
        repeat(3) { component.onSave() }
        val payload = StatusUpdate("Revised", "", true, emptyList(), language = "en")
        assertThat(writes).isEqualTo(listOf(payload))
        component.onBack()
        assertThat(component.model.value.saving).isTrue()
        response.completeExceptionally(failure)
        assertThat(component.model.value).isEqualTo(draft.copy(saveFailed = true))
        val updated = post.copy(content = "Revised", sensitive = true)
        response = CompletableDeferred(updated)
        component.onSave()
        assertThat(writes).isEqualTo(listOf(payload, payload))
        val errors = componentOutput.filterIsInstance<ComponentOutput.Common.ErrorCaught>()
        assertThat(errors.map { it.throwable.message }).isEqualTo(listOf("offline", "offline"))
        assertThat(componentOutput.drop(errors.size)).isEqualTo(listOf(ComponentOutput.StatusEditor.StatusUpdated(updated)))
    }

    override fun createComponent(): EditComponent = EditComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), gateway, post.id, testDispatchers, componentOutput::add,
    )
}

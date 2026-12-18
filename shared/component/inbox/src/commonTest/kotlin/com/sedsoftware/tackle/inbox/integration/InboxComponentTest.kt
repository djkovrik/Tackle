package com.sedsoftware.tackle.inbox.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.integration.InboxFixtures.status
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class InboxComponentTest : ComponentTest<InboxComponent>() {
    private val row = Conversation("conversation", true, listOf(status.account), status)
    private val missing = row.copy(id = "missing", lastStatus = null)
    private val failure = IllegalStateException("offline")
    private val api: ConversationsApi = mock {
        everySuspend { conversations(null) } throws failure
    }
    private val opened = mutableListOf<String>()
    private var back = false
    private var composing = false

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun retryAndOpenLastPostOnlyWhenPresent() = runTest {
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))
        assertThat(component.model.value).isEqualTo(InboxComponent.Model(failed = true))
        everySuspend { api.conversations(null) } returns ConversationPage(listOf(row), "cursor")
        everySuspend { api.conversations("cursor") } returns ConversationPage(listOf(missing), null)
        component.onRetryClick()
        assertThat(component.model.value.hasMore).isTrue()
        component.onLoadMore()
        assertThat(component.model.value).isEqualTo(InboxComponent.Model(listOf(row, missing)))
        component.onConversationClick("unknown")
        component.onConversationClick(missing.id)
        component.onConversationClick(row.id)
        val updated = status.copy(content = "edited")
        component.updateStatus(updated)
        assertThat(component.model.value.conversations.first().lastStatus).isEqualTo(updated)
        component.removeStatus(status.id)
        assertThat(component.model.value.conversations.first().lastStatus).isEqualTo(null)
        component.onConversationClick(row.id)
        assertThat(opened).isEqualTo(listOf(status.id))
        component.onNewMessageClick()
        assertThat(composing).isTrue()
        component.onBackClick()
        assertThat(back).isTrue()
    }

    @Test
    fun readAndConfirmedRemovalUseConversationEvenWithoutAPost() = runTest {
        everySuspend { api.conversations(null) } returns ConversationPage(listOf(missing, row), null)
        val read = missing.copy(unread = false)
        everySuspend { api.readConversation(missing.id) } returns read
        everySuspend { api.deleteConversation(missing.id) } returns Unit
        component.refresh()
        component.onReadClick(missing.id)
        component.onReadClick(missing.id)
        assertThat(component.model.value.conversations).isEqualTo(listOf(read, row))
        component.onRemoveClick(missing.id)
        assertThat(component.model.value.removing).isEqualTo(read)
        component.onRemoveDismiss()
        component.onRemoveConfirm()
        assertThat(component.model.value).isEqualTo(InboxComponent.Model(listOf(read, row)))
        component.onRemoveClick(missing.id)
        component.onRemoveConfirm()
        assertThat(component.model.value).isEqualTo(InboxComponent.Model(listOf(row)))
        verifySuspend(exactly(1)) { api.readConversation(missing.id) }
        verifySuspend(exactly(1)) { api.deleteConversation(missing.id) }
    }

    @Test
    fun safetyRefreshDoesNotKeepPreviousContentOnFailure() = runTest {
        everySuspend { api.conversations(null) } returns ConversationPage(listOf(row), null)
        component.refresh()
        component.onRemoveClick(row.id)
        everySuspend { api.conversations(null) } throws failure
        component.refreshAfterSafetyChange()
        assertThat(component.model.value).isEqualTo(InboxComponent.Model(failed = true))
    }

    override fun createComponent(): InboxComponent =
        InboxComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            onBack = { back = true },
            openThread = opened::add,
            compose = { composing = true },
            output = componentOutput::add,
            dispatchers = testDispatchers,
        )
}

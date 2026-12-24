@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.thread.integration

import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.router.items.Items
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.thread.ThreadComponent
import com.sedsoftware.tackle.thread.ThreadGateway
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest

class ThreadComponentTest : ComponentTest<ThreadComponent>() {
    private val focus = ThreadFixtures.status.copy(id = "42")
    private val ancestor = focus.copy(id = "40")
    private val reply = focus.copy(id = "43")
    private val context = StatusContext(listOf(ancestor), listOf(reply))
    private val pending = CompletableDeferred<Status>()
    private val statusRequests = mutableListOf<String>()
    private val contextRequests = mutableListOf<String>()
    private var fetchContext: suspend () -> StatusContext = { context }
    private var backs = 0
    private val rows get() = component.items.value.items
    private val model get() = component.model.value

    @BeforeTest
    fun beforeTest() = setUp()

    @AfterTest
    fun afterTest() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun hiddenAncestorShiftsFocusAndHiddenFocusIsUnavailable() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.THREAD), null, FilterAction.HIDE, emptyList(), emptyList())
        val matches = listOf(FilterResult(filter, emptyList(), emptyList()))
        fetchContext = { StatusContext(listOf(ancestor.copy(filtered = matches)), listOf(reply)) }
        pending.complete(focus)
        assertThat(rows).isEqualTo(listOf(focus, reply))
        assertThat(model.focusIndex).isEqualTo(0)
        component.updateStatus(focus.copy(filtered = matches))
        assertThat(model.unavailable).isTrue()
        assertThat(rows).isEqualTo(listOf(reply))
    }

    @Test
    fun repeatedRetryDuringLoadKeepsOneRequestAndOnlyTheTargetIsExpanded() = runTest {
        assertThat(model.loading).isTrue()
        repeat(2) { component.onRetry() }
        pending.complete(focus)
        assertThat(statusRequests).isEqualTo(listOf("42"))
        assertThat(contextRequests).isEqualTo(listOf("42"))
        assertThat(model.loading).isFalse()
        assertThat(rows).isEqualTo(listOf(ancestor, focus, reply))
        assertThat(model.focusIndex).isEqualTo(1)
        assertThat(rows.map { component.items[it].model.value.extendedInfo }).isEqualTo(listOf(false, true, false))
        component.items[reply].onStatusClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested(reply.id))
    }

    @Test
    fun safetyChangesDiscardDelayedContextAndEditsBeforeRetryingFromEmpty() = runTest {
        pending.complete(focus)
        assertThat(rows).isEqualTo(listOf(ancestor, focus, reply))
        val delayed = CompletableDeferred<StatusContext>()
        fetchContext = { delayed.await() }
        component.refreshAfterSafetyChange()
        assertThat(model.loading).isTrue()
        assertThat(rows.isEmpty()).isTrue()
        component.updateStatus(focus.copy(content = "stale"))
        fetchContext = { error("offline") }
        component.refreshAfterSafetyChange()
        assertThat(model.failed).isTrue()
        assertThat(rows.isEmpty()).isTrue()
        fetchContext = { StatusContext(emptyList(), emptyList()) }
        component.onRetry()
        delayed.complete(context)
        assertThat(model.failed).isFalse()
        assertThat(rows).isEqualTo(listOf(focus))
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun deletionWhileLoadingContextTakesPrecedenceOverAnEarlierEdit() = runTest {
        component.updateStatus(ancestor.copy(content = "edited"))
        component.removeStatus(ancestor.id)
        pending.complete(focus)
        assertThat(rows).isEqualTo(listOf(focus, reply))
        assertThat(model.focusIndex).isEqualTo(0)
    }

    @Test
    fun delayedThreadLoadKeepsEditsSavedWhileWaitingForContext() = runTest {
        val updated = ancestor.copy(content = "revised")
        component.updateStatus(updated)
        pending.complete(focus)
        assertThat(rows).isEqualTo(listOf(updated, focus, reply))
        assertThat(model.focusIndex).isEqualTo(1)
    }

    @Test
    fun editingFocusUpdatesItsCardWithoutReloadingOrMovingIt() = runTest {
        pending.complete(focus)
        assertThat(component.items[focus].model.value.status).isEqualTo(focus)
        val updated = focus.copy(content = "edited", contentAsPlainText = "edited")
        component.updateStatus(updated)
        assertThat(rows).isEqualTo(listOf(ancestor, updated, reply))
        assertThat(model.focusIndex).isEqualTo(1)
        assertThat(component.items[updated].model.value.status).isEqualTo(updated)
        assertThat(statusRequests).isEqualTo(listOf("42"))
        assertThat(contextRequests).isEqualTo(listOf("42"))
    }

    @Test
    fun publishedReplyAppearsOnceUnderItsParentAndSkipsSiblingBranches() = runTest {
        pending.complete(focus)
        val child = focus.copy(id = "44", inReplyToId = reply.id)
        repeat(2) { assertThat(component.showReply(child)).isTrue() }
        assertThat(component.showReply(child.copy(id = "45", inReplyToId = ancestor.id))).isFalse()
        assertThat(component.showReply(child.copy(id = "46", inReplyToId = "missing"))).isFalse()
        assertThat(rows).isEqualTo(listOf(ancestor, focus, reply, child))
    }

    @Test
    fun externalAncestorRemovalKeepsDetailAndDoesNotRequestDeletionFocus() = runTest {
        pending.complete(focus)
        component.removeStatus(ancestor.id)
        assertThat(rows).isEqualTo(listOf(focus, reply))
        assertThat(model.focusIndex).isEqualTo(0)
        assertThat(model.lastDeletedId).isEqualTo(null)
        assertThat(component.items[focus].model.value.extendedInfo).isTrue()
        assertThat(component.items[reply].model.value.extendedInfo).isFalse()
    }

    @Test
    fun contextFailureAllowsRetryWithNoReplies() = runTest {
        fetchContext = { error("Offline") }
        pending.complete(focus)
        assertThat(model.failed).isTrue()
        assertThat(model.loading).isFalse()
        assertThat(model.unavailable).isFalse()
        fetchContext = { StatusContext(emptyList(), emptyList()) }
        component.onRetry()
        assertThat(model.failed).isFalse()
        assertThat(rows).isEqualTo(listOf(focus))
        assertThat(model.focusIndex).isEqualTo(0)
        assertThat(contextRequests).isEqualTo(listOf("42", "42"))
    }

    @Test
    fun gonePostAllowsReturningToTimeline() = runTest {
        pending.completeExceptionally(TackleException.RemoteServerException(null, 410, null))
        assertThat(model.unavailable).isTrue()
        assertThat(model.loading).isFalse()
        assertThat(rows.isEmpty()).isTrue()
        component.onBack()
        assertThat(backs).isEqualTo(1)
    }

    @Test
    fun unauthorizedErrorReachesParent() = runTest {
        val error = TackleException.RemoteServerException(null, 401, null)
        pending.completeExceptionally(error)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(error))
    }

    @Test
    fun deletingFocusedPostKeepsNeighboursAndNotifiesParent() = runTest {
        pending.complete(focus)
        component.items.setActiveItems { mapOf(focus to Items.ActiveLifecycleState.RESUMED) }
        component.items[focus].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        assertThat(model.unavailable).isFalse()
        assertThat(rows).isEqualTo(listOf(ancestor, reply))
        assertThat(model.lastDeletedId).isEqualTo(focus.id)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.Deleted(focus.id))
    }

    @Test
    fun deletingAncestorPreservesFocusedPost() = runTest {
        pending.complete(focus)
        component.items.setActiveItems { mapOf(ancestor to Items.ActiveLifecycleState.RESUMED) }
        component.items[ancestor].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        assertThat(rows).isEqualTo(listOf(focus, reply))
        assertThat(model.focusIndex).isEqualTo(0)
    }

    override fun createComponent(): ThreadComponent =
        ThreadComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = mock<StatusComponentGateways.Api> {
                everySuspend { delete(any(), any()) } returns Unit
            },
            settings = mock<StatusComponentGateways.Settings> {
                every { ownUserId } returns focus.account.id
            },
            tools = mock<StatusComponentGateways.Tools> {
                every { getCurrentLocale() } returns AppLocale("English", "en")
            },
            dispatchers = testDispatchers,
            output = { componentOutput.add(it) },
            onBackClicked = { backs++ },
            statusId = focus.id,
            gateway = object : ThreadGateway {
                override suspend fun getStatus(id: String): Status {
                    statusRequests.add(id)
                    return pending.await()
                }

                override suspend fun getStatusContext(id: String): StatusContext {
                    contextRequests.add(id)
                    return fetchContext()
                }
            },
        )
}

package com.sedsoftware.tackle.scheduled.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class ScheduledComponentTest : ComponentTest<ScheduledComponent>() {

    private val failure = IllegalStateException("offline")
    private val api: ScheduledApi = mock {
        everySuspend { getScheduledStatuses(null) } throws failure
    }
    private var navigatedBack = false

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
    fun `initial failure reaches parent and retry can finish on an empty queue`() = runTest {
        assertThat(component.model.value).isEqualTo(ScheduledComponent.Model(failed = true))
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))

        everySuspend { api.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), "next")
        everySuspend { api.getScheduledStatuses("next") } returns ScheduledStatusPage(emptyList(), null)
        component.onRetry()
        assertThat(component.model.value).isEqualTo(ScheduledComponent.Model(hasMore = true, pageRevision = 1))
        component.onLoadMore()
        assertThat(component.model.value).isEqualTo(ScheduledComponent.Model(pageRevision = 2))
        verifySuspend(exactly(2)) { api.getScheduledStatuses(null) }
        verifySuspend(exactly(1)) { api.getScheduledStatuses("next") }

        component.onBack()
        assertThat(navigatedBack).isTrue()
    }

    @Test
    fun openByIdAndDeleteRefreshesTheQueue() = runTest {
        val row = ScheduledStatus("post", LocalDateTime(2028, 1, 1, 0, 0), ScheduledStatusParams("Hi"))
        everySuspend { api.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(row), null)
        everySuspend { api.getScheduledStatus(row.id) } returns row
        everySuspend { api.deleteScheduledStatus(row.id) } returns Unit
        component.onRefresh()
        component.onOpen(row.id)
        component.onOpen(row.id)
        val details = requireNotNull(component.details.value.child).instance
        assertThat(details.model.value.status).isEqualTo(row)

        everySuspend { api.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), null)
        details.onDelete()
        assertThat(component.details.value.child).isEqualTo(null)
        assertThat(component.model.value.items.isEmpty()).isTrue()
        verifySuspend(exactly(1)) { api.getScheduledStatus(row.id) }
        verifySuspend(exactly(1)) { api.deleteScheduledStatus(row.id) }
    }

    @Test
    fun backFromPublishedPostReloadsWithoutLeavingQueue() = runTest {
        val row = ScheduledStatus("post", LocalDateTime(2028, 1, 1, 0, 0), ScheduledStatusParams("Hi"))
        everySuspend { api.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(row), null)
        everySuspend { api.getScheduledStatus(row.id) } throws TackleException.RemoteServerException(null, 404, null)
        component.onRefresh()
        component.onOpen(row.id)
        assertThat(requireNotNull(component.details.value.child).instance.model.value.gone).isTrue()
        everySuspend { api.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), null)
        component.onBack()
        assertThat(component.details.value.child).isEqualTo(null)
        assertThat(component.model.value.items.isEmpty()).isTrue()
        assertThat(navigatedBack).isEqualTo(false)
    }

    override fun createComponent(): ScheduledComponent =
        ScheduledComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            onBack = { navigatedBack = true },
            output = componentOutput::add,
            dispatchers = testDispatchers,
        )
}

package com.sedsoftware.tackle.statuslist.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.statuslist.Responses
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class StatusListManagerTest {

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { homeTimeline(any()) } returns StatusPage(listOf(Responses.status), "server-next")
    }

    @Test
    fun markerConflictRetriesOnceOnlyIfStillAheadOfOtherDevice() = runTest {
        val home = MarkerTimeline.HOME
        var remote = Marker("99", 1)
        val manager = StatusListManager(Timeline.Home, api)
        everySuspend { api.getMarker(home) } calls { remote }
        everySuspend { api.saveMarker(home, "101") } calls {
            if (remote.version == 1) {
                remote = Marker("100", 2)
                throw TackleException.RemoteServerException(null, 409, "Conflict")
            }
            Marker("101", 3)
        }

        manager.savePosition("101").getOrThrow()
        manager.savePosition("101").getOrThrow()
        manager.savePosition("99").getOrThrow()
        verifySuspend(exactly(2)) { api.getMarker(home) }
        verifySuspend(exactly(2)) { api.saveMarker(home, "101") }
    }

    @Test
    fun publicGapFollowsPreviousLinkWithoutChangingScope() = runTest {
        val manager = StatusListManager(Timeline.Public(local = false, remote = false), api)
        val first = ParamsPagination(limit = 2, minId = "42")
        val next = first.copy(minId = "server-prev")
        everySuspend { api.publicTimeline(first, any()) } returns StatusPage(emptyList(), null, next.minId)
        everySuspend { api.publicTimeline(next, any()) } returns StatusPage(listOf(Responses.status), null)
        assertThat(manager.newer(2, "42").getOrThrow().items).isEqualTo(listOf(Responses.status))
        verifySuspend(exactly(2)) {
            api.publicTimeline(any(), matching { it != null && it.local == null && it.remote == null && it.onlyMedia == null })
        }
    }

    @Test
    fun taggedProfileKeepsAuthorTagAndCursor() = runTest {
        val pagination = ParamsPagination(limit = 2, maxId = "cursor")
        val page = StatusPage(listOf(Responses.status), "next")
        val manager = StatusListManager(Timeline.Account("42", ProfileSection.POSTS, tagged = "cycling"), api)
        everySuspend { api.accountStatuses("42", ProfileSection.POSTS, pagination, "cycling") } returns page
        assertThat(manager.loadStatusList(2, pagination.maxId).getOrThrow()).isEqualTo(page)
        verifySuspend(exactly(1)) { api.accountStatuses("42", ProfileSection.POSTS, pagination, "cycling") }
    }

    @Test
    fun profilePagesPreserveAccountSectionAndCursor() = runTest {
        val pagination = ParamsPagination(limit = 2, maxId = "server-cursor")
        val page = StatusPage(listOf(Responses.status), "next")
        listOf(ProfileSection.POSTS, ProfileSection.REPLIES, ProfileSection.MEDIA, ProfileSection.PINNED).forEach { section ->
            val manager = StatusListManager(Timeline.Account("42", section), api)
            everySuspend { api.accountStatuses("42", section, pagination) } returns page
            assertThat(manager.loadStatusList(2, pagination.maxId).getOrThrow()).isEqualTo(page)
            verifySuspend(exactly(1)) { api.accountStatuses("42", section, pagination) }
        }
    }

    @Test
    fun `loadStatusList for home timeline calls for api`() = runTest {
        // given
        val timeline = Timeline.Home
        val manager = StatusListManager(timeline, api)
        val pageSize = 20
        val maxId = "maxId"
        // when
        val result = manager.loadStatusList(pageSize, maxId)
        // then
        assertThat(result.getOrThrow().nextMaxId).isEqualTo("server-next")
        verifySuspend(exactly(1)) { api.homeTimeline(ParamsPagination(limit = pageSize, maxId = maxId)) }
    }

    @Test
    fun `short local page keeps server cursor and local filter`() = runTest {
        val manager = StatusListManager(Timeline.Public(true), api)
        val page = StatusPage(listOf(Responses.status), "server-next")
        everySuspend { api.publicTimeline(any(), any()) } returns page

        assertThat(manager.loadStatusList(20, "cursor").getOrThrow()).isEqualTo(page)
        verifySuspend(exactly(1)) {
            api.publicTimeline(
                ParamsPagination(limit = 20, maxId = "cursor"),
                matching { it?.local == true && it.remote == null && it.onlyMedia == null },
            )
        }
    }

    @Test
    fun `remote retry keeps filter and stops on full page without next link`() = runTest {
        val manager = StatusListManager(Timeline.Public(false), api)
        val failure = IllegalStateException("Unavailable")
        everySuspend { api.publicTimeline(any(), any()) } throws failure
        assertThat(manager.loadStatusList(1, "cursor").exceptionOrNull()).isEqualTo(failure)

        val page = StatusPage(listOf(Responses.status), null)
        everySuspend { api.publicTimeline(any(), any()) } returns page
        assertThat(manager.loadStatusList(1, "cursor").getOrThrow()).isEqualTo(page)
        verifySuspend(exactly(2)) {
            api.publicTimeline(
                ParamsPagination(limit = 1, maxId = "cursor"),
                matching { it?.remote == true && it.local == null && it.onlyMedia == null },
            )
        }
    }

    @Test
    fun `hashtag retry preserves tag and cursor from a short page`() = runTest {
        val tag = "#новости"
        val manager = StatusListManager(Timeline.HashTag(tag), api)
        val first = ParamsPagination(limit = 2)
        val next = first.copy(maxId = "server-next")
        val page = StatusPage(listOf(Responses.status), next.maxId)
        everySuspend { api.hashTagTimeline(tag, first, null) } returns page
        val loaded = manager.loadStatusList(2).getOrThrow()
        assertThat(loaded).isEqualTo(page)

        val failure = IllegalStateException("Unavailable")
        everySuspend { api.hashTagTimeline(tag, next, null) } throws failure
        assertThat(manager.loadStatusList(2, loaded.nextMaxId).exceptionOrNull()).isEqualTo(failure)

        val last = StatusPage(emptyList(), null)
        everySuspend { api.hashTagTimeline(tag, next, null) } returns last
        assertThat(manager.loadStatusList(2, loaded.nextMaxId).getOrThrow()).isEqualTo(last)
        verifySuspend(exactly(2)) { api.hashTagTimeline(tag, next, null) }
    }

    @Test
    fun `list retry preserves list id and server cursor until a full page without next link`() = runTest {
        val listId = "42"
        val manager = StatusListManager(Timeline.List(listId), api)
        val first = ParamsPagination(limit = 2)
        val next = first.copy(maxId = "server-next")
        val page = StatusPage(listOf(Responses.status), next.maxId)
        everySuspend { api.listTimeline(listId, first) } returns page
        val loaded = manager.loadStatusList(2).getOrThrow()
        assertThat(loaded).isEqualTo(page)

        val failure = IllegalStateException("Unavailable")
        everySuspend { api.listTimeline(listId, next) } throws failure
        assertThat(manager.loadStatusList(2, loaded.nextMaxId).exceptionOrNull()).isEqualTo(failure)

        val last = StatusPage(listOf(Responses.status.copy(id = "20"), Responses.status.copy(id = "10")), null)
        everySuspend { api.listTimeline(listId, next) } returns last
        assertThat(manager.loadStatusList(2, loaded.nextMaxId).getOrThrow()).isEqualTo(last)
        verifySuspend(exactly(2)) { api.listTimeline(listId, next) }
    }
}

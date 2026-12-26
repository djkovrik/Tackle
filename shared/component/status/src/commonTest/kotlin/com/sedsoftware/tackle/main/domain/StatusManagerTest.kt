package com.sedsoftware.tackle.main.domain

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.Responses
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.model.menuGroups
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class StatusManagerTest {

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { delete(any(), any()) } returns Unit
        everySuspend { translate(any(), any(), any()) } returns Responses.translation
        everySuspend { translationLanguages() } returns mapOf("ru" to listOf("en"))
        everySuspend { vote(any(), any()) } returns Responses.poll.copy(voted = true, ownVotes = listOf(0, 1))
        everySuspend { favourite(any()) } returns Responses.status.copy(favourited = true)
        everySuspend { unfavourite(any()) } returns Responses.status.copy(favourited = false)
        everySuspend { boost(any()) } returns Responses.status.copy(reblogged = true)
        everySuspend { unboost(any()) } returns Responses.status.copy(reblogged = false)
        everySuspend { bookmark(any()) } returns Responses.status.copy(bookmarked = true)
        everySuspend { unbookmark(any()) } returns Responses.status.copy(bookmarked = false)
        everySuspend { pin(any()) } returns Responses.status.copy(pinned = true)
        everySuspend { unpin(any()) } returns Responses.status.copy(pinned = false)
        everySuspend { mute(any()) } returns Responses.status.copy(muted = true)
        everySuspend { unmute(any()) } returns Responses.status.copy(muted = false)
    }

    private val tools: StatusComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
    }

    private val manager: StatusManager = StatusManager(api, tools)

    @Test
    fun commandGroupsRespectPermissionsOrderAndInverseActions() = runTest {
        everySuspend { api.supportsQuotes() } returns true
        val post = Responses.status.copy(
            language = "en", pinned = true, bookmarked = true, muted = true,
            quoteApproval = QuoteApproval(currentUser = "manual"),
        )
        val own = manager.buildContextActions(post, isOwn = true, translated = false).getOrThrow()
        assertThat(own.menuGroups(isOwn = true)).isEqualTo(
            listOf(
                listOf(StatusContextAction.EDIT, StatusContextAction.UNPIN, StatusContextAction.UNBOOKMARK),
                listOf(
                    StatusContextAction.REQUEST_QUOTE, StatusContextAction.QUOTES,
                    StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY,
                ),
                listOf(StatusContextAction.UNMUTE, StatusContextAction.DELETE),
            )
        )
        val reader = manager.buildContextActions(
            post.copy(quoteApproval = QuoteApproval(currentUser = "automatic")), isOwn = false, translated = true,
        ).getOrThrow()
        assertThat(reader.menuGroups(isOwn = false)).isEqualTo(
            listOf(
                listOf(StatusContextAction.SHOW_ORIGINAL, StatusContextAction.QUOTE, StatusContextAction.UNBOOKMARK),
                listOf(StatusContextAction.QUOTES, StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY),
                listOf(StatusContextAction.UNMUTE, StatusContextAction.REPORT),
            )
        )
        val single = listOf(StatusContextAction.REPORT)
        assertThat(single.menuGroups(isOwn = false)).isEqualTo(listOf(single))
        assertThat(emptyList<StatusContextAction>().menuGroups(isOwn = true).isEmpty()).isTrue()
    }

    @Test
    fun `delete should call for api`() = runTest {
        // given
        val testStatusId = "123"
        // when
        manager.delete(testStatusId, false).getOrThrow()
        // then
        verifySuspend { api.delete(testStatusId, false) }
    }

    @Test
    fun `translate should call for api`() = runTest {
        // given
        val testStatusId = "123"
        val testLang = "en"
        // when
        manager.translate(Responses.status.copy(id = testStatusId, language = "ru")).getOrThrow()
        // then
        verifySuspend { api.translate(testStatusId, testLang, Responses.status.mentions.associate { it.url to it.acct }) }
    }

    @Test
    fun translationRequiresPublicOrUnlistedStatusAndSupportedPair() = runTest {
        val original = Responses.status.copy(language = "ru")
        val unsupported = listOf(
            original.copy(language = ""),
            original.copy(language = "en"),
            original.copy(language = "fr"),
            original.copy(visibility = StatusVisibility.PRIVATE),
            original.copy(visibility = StatusVisibility.DIRECT),
        )
        unsupported.forEach { post ->
            val actions = manager.buildContextActions(post, false, false).getOrThrow()
            assertThat(StatusContextAction.TRANSLATE in actions).isFalse()
            assertThat(manager.translate(post).isFailure).isTrue()
        }
        verifySuspend(exactly(0)) { api.translate(any(), any(), any()) }
        val unlisted = original.copy(visibility = StatusVisibility.UNLISTED)
        assertThat(manager.buildContextActions(unlisted, false, false).getOrThrow()).contains(StatusContextAction.TRANSLATE)
    }

    @Test
    fun `vote should call for api`() = runTest {
        // given
        val testPollId = "123"
        val votes = listOf<Int>(0, 1)
        // when
        manager.vote(Responses.poll.copy(id = testPollId, ownVotes = votes)).getOrThrow()
        // then
        verifySuspend { api.vote(testPollId, votes) }
    }

    @Test
    fun optionalOwnVotesCanOnlyFallBackToConfirmedChoices() = runTest {
        val draft = Responses.poll.copy(ownVotes = listOf(1))
        val partial = draft.copy(voted = true, ownVotes = emptyList())
        everySuspend { api.vote(draft.id, draft.ownVotes) } returns partial
        everySuspend { api.getPoll(draft.id) } returns partial
        val confirmed = manager.vote(draft).getOrThrow()
        assertThat(confirmed.ownVotes == draft.ownVotes).isTrue()
        assertThat(manager.refreshPoll(confirmed).getOrThrow().ownVotes == draft.ownVotes).isTrue()
        assertThat(manager.refreshPoll(draft).getOrThrow().ownVotes.isEmpty()).isTrue()
    }

    @Test
    fun incompleteRefreshKeepsKnownFutureDeadlineAndRejectsUnnamedOptions() = runTest {
        val future = Responses.poll.copy(expiresAtEpochMillis = Long.MAX_VALUE)
        everySuspend { api.getPoll(future.id) } returns future.copy(expiresAtEpochMillis = null)
        assertThat(manager.refreshPoll(future).getOrThrow().expiresAtEpochMillis == Long.MAX_VALUE).isTrue()
        assertThat(!future.copy(options = future.options.map { it.copy(title = " ") }).canSelect).isTrue()
    }

    @Test
    fun missingDeadlineCannotReopenALocallyClosedPoll() = runTest {
        val closed = Responses.poll.copy(expiresAtEpochMillis = 0L)
        everySuspend { api.getPoll(closed.id) } returns closed.copy(expiresAtEpochMillis = null)
        assertThat(manager.refreshPoll(closed).getOrThrow().isClosed).isTrue()
    }

    @Test
    fun invalidBallotsNeverReachTheGateway() = runTest {
        val draft = Responses.poll.copy(ownVotes = listOf(1))
        listOf(
            draft.copy(id = " "),
            draft.copy(expired = true),
            draft.copy(expiresAtEpochMillis = 0L),
            draft.copy(voted = true),
            draft.copy(options = draft.options.take(1), ownVotes = listOf(0)),
            draft.copy(ownVotes = emptyList()),
            draft.copy(ownVotes = listOf(-1)),
            draft.copy(ownVotes = listOf(2)),
            draft.copy(ownVotes = listOf(1, 1)),
            draft.copy(ownVotes = listOf(0, 1), multiple = false),
        ).forEach { assertThat(manager.vote(it).isFailure).isTrue() }
        verifySuspend(exactly(0)) { api.vote(any(), any()) }
    }

    @Test
    fun `favourite calls should return proper result`() = runTest {
        // given
        val testStatusId = "123"
        // when
        var response = manager.favourite(testStatusId, true)
        // then
        verifySuspend { api.favourite(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().favourited).isTrue()
        // when
        response = manager.favourite(testStatusId, false)
        // then
        verifySuspend { api.unfavourite(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().favourited).isFalse()
    }

    @Test
    fun `boost calls should return proper result`() = runTest {
        // given
        val testStatusId = "123"
        // when
        var response = manager.boost(testStatusId, true)
        // then
        verifySuspend { api.boost(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().reblogged).isTrue()
        // when
        response = manager.boost(testStatusId, false)
        // then
        verifySuspend { api.unboost(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().reblogged).isFalse()
    }

    @Test
    fun `bookmark calls should return proper result`() = runTest {
        // given
        val testStatusId = "123"
        // when
        var response = manager.bookmark(testStatusId, true)
        // then
        verifySuspend { api.bookmark(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().bookmarked).isTrue()
        // when
        response = manager.bookmark(testStatusId, false)
        // then
        verifySuspend { api.unbookmark(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().bookmarked).isFalse()
    }

    @Test
    fun `pin calls should return proper result`() = runTest {
        // given
        val testStatusId = "123"
        // when
        var response = manager.pin(testStatusId, true)
        // then
        verifySuspend { api.pin(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().pinned).isTrue()
        // when
        response = manager.pin(testStatusId, false)
        // then
        verifySuspend { api.unpin(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().pinned).isFalse()
    }

    @Test
    fun `mute calls should return proper result`() = runTest {
        // given
        val testStatusId = "123"
        // when
        var response = manager.mute(testStatusId, true)
        // then
        verifySuspend { api.mute(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().muted).isTrue()
        // when
        response = manager.mute(testStatusId, false)
        // then
        verifySuspend { api.unmute(testStatusId) }
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow().muted).isFalse()
    }

    @Test
    fun `share should call for tools`() = runTest {
        // given
        val title = "title"
        val url = "https://google.ru"
        // when
        manager.share(title, url)
        // then
        verify(exactly(1)) { tools.shareUrl(title, url) }
    }

    @Test
    fun `open url should call for tools`() = runTest {
        // given
        val url = "https://google.ru"
        // when
        manager.openUrl(url)
        // then
        verify(exactly(1)) { tools.openUrl(url) }
    }

    @Test
    fun `buildContextActions should show translation for untranslated statuses`() = runTest {
        // given
        val status = Responses.status.copy(language = "ru")
        // when
        val actions = manager.buildContextActions(status = status, isOwn = false, translated = false).getOrThrow()
        // then
        assertThat(actions).contains(StatusContextAction.TRANSLATE)
    }

    @Test
    fun `buildContextActions should show original for translated statuses`() = runTest {
        // given
        val status = Responses.status.copy(language = "ru")
        // when
        val actions = manager.buildContextActions(status = status, isOwn = false, translated = true).getOrThrow()
        // then
        assertThat(actions).contains(StatusContextAction.SHOW_ORIGINAL)
    }

    @Test
    fun `buildContextActions should build proper actions list`() = runTest {
        // given
        val statusPinned = Responses.status.copy(pinned = true)
        val statusNotPinned = Responses.status.copy(pinned = false)
        val statusBookmarked = Responses.status.copy(bookmarked = true)
        val statusNotBookmarked = Responses.status.copy(bookmarked = false)
        val statusMuted = Responses.status.copy(muted = true)
        val statusNotMuted = Responses.status.copy(muted = false)
        // when
        val actionsPinned = manager.buildContextActions(status = statusPinned, isOwn = true, translated = false).getOrThrow()
        val actionsNotPinned = manager.buildContextActions(status = statusNotPinned, isOwn = true, translated = false).getOrThrow()
        val actionsBookmarked = manager.buildContextActions(status = statusBookmarked, isOwn = false, translated = false).getOrThrow()
        val actionsNotBookmarked = manager.buildContextActions(status = statusNotBookmarked, isOwn = false, translated = false).getOrThrow()
        val actionsMuted = manager.buildContextActions(status = statusMuted, isOwn = false, translated = false).getOrThrow()
        val actionsNotMuted = manager.buildContextActions(status = statusNotMuted, isOwn = false, translated = false).getOrThrow()
        // then
        assertThat(StatusContextAction.REPORT in actionsPinned).isFalse()
        assertThat(actionsNotMuted).contains(StatusContextAction.REPORT)
        assertThat(actionsPinned).contains(StatusContextAction.UNPIN)
        assertThat(actionsNotPinned).contains(StatusContextAction.PIN)
        assertThat(actionsBookmarked).contains(StatusContextAction.UNBOOKMARK)
        assertThat(actionsNotBookmarked).contains(StatusContextAction.BOOKMARK)
        assertThat(actionsMuted).contains(StatusContextAction.UNMUTE)
        assertThat(actionsNotMuted).contains(StatusContextAction.MUTE)
    }
}

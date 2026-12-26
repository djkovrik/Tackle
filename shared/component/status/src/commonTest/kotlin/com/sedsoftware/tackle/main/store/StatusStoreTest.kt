package com.sedsoftware.tackle.main.store

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isNullOrEmpty
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.TranslatedPoll
import com.sedsoftware.tackle.domain.model.TranslatedPollOption
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.Responses
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusManager
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class StatusStoreTest : StoreTest<StatusStore.Intent, StatusStore.State, StatusStore.Label>() {

    private val testStatus: Status = Responses.status.copy(language = "ru")

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { delete(any(), any()) } returns Unit
        everySuspend { translate(any(), any(), any()) } returns Responses.translation.copy(language = "en")
        everySuspend { translationLanguages() } returns mapOf("ru" to listOf("en"))
        everySuspend { vote(any(), any()) } returns requireNotNull(testStatus.poll).copy(voted = true, ownVotes = listOf(0, 1))
        everySuspend { favourite(any()) } returns testStatus.copy(favourited = true)
        everySuspend { unfavourite(any()) } returns testStatus.copy(favourited = false)
        everySuspend { boost(any()) } returns testStatus.copy(reblogged = true)
        everySuspend { unboost(any()) } returns testStatus.copy(reblogged = false)
        everySuspend { bookmark(any()) } returns testStatus.copy(bookmarked = true)
        everySuspend { unbookmark(any()) } returns testStatus.copy(bookmarked = false)
        everySuspend { pin(any()) } returns testStatus.copy(pinned = true)
        everySuspend { unpin(any()) } returns testStatus.copy(pinned = false)
        everySuspend { mute(any()) } returns testStatus.copy(muted = true)
        everySuspend { unmute(any()) } returns testStatus.copy(muted = false)
    }

    private val tools: StatusComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
    }

    private var pendingBoost: CompletableDeferred<Status>? = null
    private var pendingFavourite: CompletableDeferred<Status>? = null
    private var pendingTranslation: CompletableDeferred<Translation>? = null
    private val manager = StatusManager(
        api = object : StatusComponentGateways.Api by api {
            override suspend fun boost(statusId: String): Status =
                pendingBoost?.await() ?: api.boost(statusId)

            override suspend fun favourite(statusId: String): Status =
                pendingFavourite?.await() ?: api.favourite(statusId)

            override suspend fun translate(statusId: String, lang: String, mentions: Map<String, String>): Translation =
                pendingTranslation?.await() ?: api.translate(statusId, lang, mentions)
        },
        tools = tools,
    )

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun expandingPostAndMediaDoesNotToggleSensitiveContent() = runTest {
        store.init()
        store.accept(StatusStore.Intent.SetMediaHidden(true))
        store.accept(StatusStore.Intent.ToggleFilter(FilterAction.WARN))
        store.accept(StatusStore.Intent.ToggleFilter(FilterAction.BLUR))
        assertThat(store.state.expandedFilters).isEqualTo(setOf(FilterAction.WARN, FilterAction.BLUR))
        store.accept(StatusStore.Intent.ToggleFilter(FilterAction.WARN))
        assertThat(store.state.expandedFilters).isEqualTo(setOf(FilterAction.BLUR))
        assertThat(store.state.mediaHiddenOverride).isEqualTo(true)
    }

    @Test
    fun languagesAreLazyAndUnavailableTranslationDoesNotBlockOtherActions() = runTest {
        store.init()
        verifySuspend(exactly(0)) { api.translationLanguages() }
        everySuspend { api.translationLanguages() } throws IllegalStateException("offline")
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(true))
        assertThat(labels).isEmpty()
        assertThat(store.state.menuVisible).isTrue()
        assertThat(StatusContextAction.TRANSLATE in store.state.menuActions).isFalse()
        assertThat(StatusContextAction.BOOKMARK in store.state.menuActions).isTrue()
        everySuspend { api.translationLanguages() } returns mapOf("ru" to listOf("en"))
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(true))
        assertThat(StatusContextAction.TRANSLATE in store.state.menuActions).isTrue()
    }

    @Test
    fun unauthorizedTranslationLanguagesRequestIsForwardedToSessionHandler() = runTest {
        val unauthorized = TackleException.RemoteServerException(null, HTTP_UNAUTHORIZED, null)
        everySuspend { api.translationLanguages() } throws unauthorized
        store.init()
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(true))
        assertThat(labels.single()).isEqualTo(StatusStore.Label.ErrorCaught(unauthorized))
    }

    @Test
    fun reorderedPollOptionsDiscardDisplayedTranslationAndResetVoteLabels() = runTest {
        val poll = requireNotNull(testStatus.poll)
        val updated = poll.copy(options = poll.options.reversed())
        val translated = translatedPoll()
        everySuspend { api.translate(any(), any(), any()) } returns translated
        everySuspend { api.getPoll(poll.id) } returns updated
        store.init()
        store.accept(StatusStore.Intent.OnTranslateClicked)
        assertThat(store.state.translation).isEqualTo(translated)
        assertThat(store.state.translationDisplayed).isTrue()
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        store.accept(StatusStore.Intent.OnRefreshPollClicked)
        assertThat(store.state.baseStatus.poll).isEqualTo(updated)
        assertThat(store.state.translation).isNull()
        assertThat(store.state.translationDisplayed).isFalse()
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(true))
        assertThat(StatusContextAction.SHOW_ORIGINAL in store.state.menuActions).isFalse()
        assertThat(StatusContextAction.TRANSLATE in store.state.menuActions).isTrue()
    }

    @Test
    fun translationFinishingAfterPollReorderCannotRestoreStaleLabels() = runTest {
        val pending = CompletableDeferred<Translation>()
        pendingTranslation = pending
        val poll = requireNotNull(testStatus.poll)
        val updated = poll.copy(options = poll.options.reversed())
        everySuspend { api.getPoll(poll.id) } returns updated
        store.init()
        store.accept(StatusStore.Intent.OnTranslateClicked)
        assertThat(store.state.translationInProgress).isTrue()
        store.accept(StatusStore.Intent.OnRefreshPollClicked)
        pending.complete(translatedPoll())
        assertThat(store.state.baseStatus.poll).isEqualTo(updated)
        assertThat(store.state.translationInProgress).isFalse()
        assertThat(store.state.translation).isNull()
        assertThat(store.state.translationDisplayed).isFalse()
    }

    private fun translatedPoll(): Translation {
        val poll = requireNotNull(testStatus.poll)
        return Responses.translation.copy(
            language = "en",
            poll = TranslatedPoll(poll.id, poll.options.map { TranslatedPollOption("Translated ${it.title}") }),
        )
    }

    @Test
    fun refreshFailureKeepsPollAndRetryUpdatesTotalsWithoutLosingSelections() = runTest {
        val initial = requireNotNull(testStatus.poll)
        everySuspend { api.getPoll(initial.id) } throws IllegalStateException("offline")
        store.init()
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        store.accept(StatusStore.Intent.OnRefreshPollClicked)
        assertThat(labels.single() is StatusStore.Label.ErrorCaught).isTrue()
        assertThat(store.state.pollInProgress).isFalse()
        assertThat(store.state.pollFailed).isTrue()
        assertThat(store.state.baseStatus.poll).isEqualTo(initial.copy(ownVotes = listOf(0)))
        val updated = initial.copy(votesCount = requireNotNull(initial.votesCount) + 1)
        everySuspend { api.getPoll(initial.id) } returns updated
        store.accept(StatusStore.Intent.OnRefreshPollClicked)
        assertThat(store.state.baseStatus.poll).isEqualTo(updated.copy(ownVotes = listOf(0)))
        assertThat(store.state.pollFailed).isFalse()
    }

    @Test
    fun `store init should call for RefreshContextMenu on success`() = runTest {
        // given
        // when
        store.init()
        // then
        assertThat(store.state.menuActions).isNotEmpty()
    }

    @Test
    fun `store init should publish ErrorCaught label on failure`() = runTest {
        // given
        every { tools.getCurrentLocale() } throws IllegalStateException("Test")
        // when
        store.init()
        // then
        assertThat(store.state.menuActions).isEmpty()
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun deleteWaitsForConfirmationAndPublishesOnlyOneSuccess() = runTest {
        val response = CompletableDeferred<Unit>()
        everySuspend { api.delete(any(), any()) } calls { response.await() }
        store.init()
        store.accept(StatusStore.Intent.OnDeleteClicked)
        val decision = StatusStore.Intent.DeleteDecision(requireNotNull(store.state.deleteConfirmation), confirmed = true)
        verifySuspend(exactly(0)) { api.delete(any(), any()) }
        store.accept(decision)
        store.accept(decision)
        assertThat(store.state.deleting).isTrue()
        assertThat(store.state.deleteConfirmation).isNull()
        assertThat(labels).isEmpty()
        response.complete(Unit)
        store.accept(decision)
        store.accept(StatusStore.Intent.OnDeleteClicked)
        assertThat(store.state.deleteConfirmation).isNull()
        assertThat(labels.single()).isEqualTo(StatusStore.Label.StatusDeleted(testStatus.id))
        verifySuspend(exactly(1)) { api.delete(testStatus.id, true) }
    }

    @Test
    fun deleteFailureKeepsPostAndRequiresFreshConfirmation() = runTest {
        everySuspend { api.delete(any(), any()) } throws IllegalStateException("offline")
        store.init()
        store.accept(StatusStore.Intent.OnDeleteClicked)
        val decision = StatusStore.Intent.DeleteDecision(requireNotNull(store.state.deleteConfirmation), confirmed = true)
        store.accept(decision)
        assertThat(store.state.baseStatus).isEqualTo(testStatus)
        assertThat(store.state.deleteFailed).isTrue()
        assertThat(store.state.deleting).isFalse()
        assertThat(labels).isEmpty()
        store.accept(StatusStore.Intent.OnDeleteClicked)
        store.accept(decision)
        assertThat(store.state.deleteFailed).isFalse()
        verifySuspend(exactly(1)) { api.delete(testStatus.id, true) }
    }

    @Test
    fun `OnTranslateClicked should show translation on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnTranslateClicked)
        // then
        assertThat(store.state.translation).isNotNull()
        assertThat(store.state.translationDisplayed).isTrue()
    }

    @Test
    fun `OnTranslateClicked should show existing translation on repeated calls`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnTranslateClicked)
        // then
        assertThat(store.state.translation).isNotNull()
        assertThat(store.state.translationDisplayed).isTrue()
        // when
        store.accept(StatusStore.Intent.OnShowOriginalClicked)
        // then
        assertThat(store.state.translationDisplayed).isFalse()
        // when
        store.accept(StatusStore.Intent.OnTranslateClicked)
        // then
        assertThat(store.state.translationDisplayed).isTrue()
        verifySuspend(exactly(1)) { api.translate(any(), any(), any()) }
    }

    @Test
    fun `OnTranslateClicked should publish ErrorCaught label on failure`() = runTest {
        // given
        everySuspend { api.translate(any(), any(), any()) } throws IllegalStateException("Test")
        store.init()
        // when
        store.accept(StatusStore.Intent.OnTranslateClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun optimisticCountersDoNotWrapAtTheStatusLimit() = runTest {
        val post = testStatus.copy(reblogsCount = Int.MAX_VALUE, favouritesCount = Int.MAX_VALUE)
        val row = StatusStoreProvider(
            DefaultStoreFactory(), manager, Dispatchers.Unconfined, Dispatchers.Unconfined, post, extendedInfo = false, isOwn = true,
        ).create(autoInit = false)
        val boost = CompletableDeferred<Status>()
        val favourite = CompletableDeferred<Status>()
        pendingBoost = boost
        pendingFavourite = favourite
        row.init()
        row.accept(StatusStore.Intent.OnReblogClicked)
        row.accept(StatusStore.Intent.OnFavouriteClicked)
        assertThat(row.state.baseStatus.reblogsCount).isEqualTo(Int.MAX_VALUE)
        assertThat(row.state.baseStatus.favouritesCount).isEqualTo(Int.MAX_VALUE)
        boost.complete(post.copy(reblogged = true))
        favourite.complete(post.copy(favourited = true))
        row.dispose()
    }

    @Test
    fun favouriteWaitsForFailedBoostAndDoesNotPublishDraftVotes() = runTest {
        val pending = CompletableDeferred<Status>()
        pendingBoost = pending
        store.init()
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, true))
        store.accept(StatusStore.Intent.OnReblogClicked)
        store.accept(StatusStore.Intent.OnFavouriteClicked)
        assertThat(store.state.baseStatus.reblogged).isTrue()
        assertThat(store.state.baseStatus.favourited).isTrue()
        assertThat(labels).isEmpty()

        val failure = IllegalStateException("offline")
        pending.completeExceptionally(failure)
        assertThat(store.state.baseStatus.reblogged).isFalse()
        assertThat(store.state.baseStatus.poll?.ownVotes).isEqualTo(listOf(1))
        assertThat(labels.size).isEqualTo(2)
        assertThat(labels.first() is StatusStore.Label.ErrorCaught).isTrue()
        assertThat(labels.last()).isEqualTo(StatusStore.Label.SavedStatusChanged(testStatus.copy(favourited = true)))
    }

    @Test
    fun bookmarkWaitsForSuccessfulBoostAndPreservesIt() = runTest {
        val pending = CompletableDeferred<Status>()
        pendingBoost = pending
        store.init()
        store.accept(StatusStore.Intent.OnReblogClicked)
        store.accept(StatusStore.Intent.OnBookmarkClicked)
        assertThat(labels).isEmpty()
        val boosted = testStatus.copy(reblogged = true, reblogsCount = testStatus.reblogsCount + 1)
        pending.complete(boosted)
        assertThat(labels.single()).isEqualTo(StatusStore.Label.SavedStatusChanged(boosted.copy(bookmarked = true)))
    }

    @Test
    fun overlappingActionsPublishOnlyConfirmedFieldsOnce() = runTest {
        store.init()
        val pending = CompletableDeferred<Status>()
        pendingFavourite = pending
        repeat(2) { store.accept(StatusStore.Intent.OnFavouriteClicked) }
        store.accept(StatusStore.Intent.OnBookmarkClicked)
        assertThat(labels).isEmpty()
        assertThat(store.state.baseStatus.favourited).isTrue()
        verifySuspend(exactly(0)) { api.unfavourite(any()) }

        pending.complete(testStatus.copy(favourited = true, favouritesCount = 17))
        val expected = testStatus.copy(bookmarked = true, favourited = true, favouritesCount = 17)
        assertThat(store.state.baseStatus).isEqualTo(expected)
        assertThat(labels.single()).isEqualTo(StatusStore.Label.SavedStatusChanged(expected))
    }

    @Test
    fun `OnFavouriteClicked should favourite status on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnFavouriteClicked)
        // then
        verifySuspend(exactly(1)) { api.favourite(testStatus.id) }
        assertThat(store.state.baseStatus.favourited).isTrue()
        // when
        store.accept(StatusStore.Intent.OnFavouriteClicked)
        // then
        verifySuspend(exactly(1)) { api.unfavourite(testStatus.id) }
        assertThat(store.state.baseStatus.favourited).isFalse()
    }

    @Test
    fun `OnFavouriteClicked should publish ErrorCaught label on failure`() = runTest {
        everySuspend { api.favourite(any()) } throws IllegalStateException("Test")
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnFavouriteClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnReblogClicked should reblog status on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnReblogClicked)
        // then
        verifySuspend(exactly(1)) { api.boost(testStatus.id) }
        assertThat(store.state.baseStatus.reblogged).isTrue()
        // when
        store.accept(StatusStore.Intent.OnReblogClicked)
        // then
        verifySuspend(exactly(1)) { api.unboost(testStatus.id) }
        assertThat(store.state.baseStatus.reblogged).isFalse()
    }

    @Test
    fun `OnReblogClicked should publish ErrorCaught label on failure`() = runTest {
        everySuspend { api.boost(any()) } throws IllegalStateException("Test")
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnReblogClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnBookmarkClicked should bookmark status on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnBookmarkClicked)
        // then
        verifySuspend(exactly(1)) { api.bookmark(testStatus.id) }
        assertThat(store.state.baseStatus.bookmarked).isTrue()
        // when
        store.accept(StatusStore.Intent.OnBookmarkClicked)
        // then
        verifySuspend(exactly(1)) { api.unbookmark(testStatus.id) }
        assertThat(store.state.baseStatus.bookmarked).isFalse()
    }

    @Test
    fun `OnBookmarkClicked should publish ErrorCaught label on failure`() = runTest {
        everySuspend { api.bookmark(any()) } throws IllegalStateException("Test")
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnBookmarkClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun pinAndMutePublishConfirmedChangesWithoutASaveAction() = runTest {
        store.init()
        store.accept(StatusStore.Intent.OnPinClicked)
        val pinned = testStatus.copy(pinned = true)
        assertThat(labels.single()).isEqualTo(StatusStore.Label.SavedStatusChanged(pinned))
        store.accept(StatusStore.Intent.OnMuteClicked)
        assertThat(labels.last()).isEqualTo(StatusStore.Label.SavedStatusChanged(pinned.copy(muted = true)))
    }

    @Test
    fun `OnPinClicked should pin status on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnPinClicked)
        // then
        verifySuspend(exactly(1)) { api.pin(testStatus.id) }
        assertThat(store.state.baseStatus.pinned).isTrue()
        // when
        store.accept(StatusStore.Intent.OnPinClicked)
        // then
        verifySuspend(exactly(1)) { api.unpin(testStatus.id) }
        assertThat(store.state.baseStatus.pinned).isFalse()
    }

    @Test
    fun `OnPinClicked should publish ErrorCaught label on failure`() = runTest {
        everySuspend { api.pin(any()) } throws IllegalStateException("Test")
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnPinClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnMuteClicked should mute status on success`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnMuteClicked)
        // then
        verifySuspend(exactly(1)) { api.mute(testStatus.id) }
        assertThat(store.state.baseStatus.muted).isTrue()
        // when
        store.accept(StatusStore.Intent.OnMuteClicked)
        // then
        verifySuspend(exactly(1)) { api.unmute(testStatus.id) }
        assertThat(store.state.baseStatus.muted).isFalse()
    }

    @Test
    fun `OnMuteClicked should publish ErrorCaught label on failure`() = runTest {
        // given
        everySuspend { api.mute(any()) } throws IllegalStateException("Test")
        store.init()
        // when
        store.accept(StatusStore.Intent.OnMuteClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnShareClicked should share status url on success`() = runTest {
        store.init()
        // when
        store.accept(StatusStore.Intent.OnShareClicked)
        // then
        verify(exactly(1)) { tools.shareUrl(testStatus.account.displayName, testStatus.url) }
    }

    @Test
    fun `OnShareClicked should publish ErrorCaught label on failure `() = runTest {
        // given
        every { tools.shareUrl(any(), any()) } throws IllegalStateException("Test")
        store.init()
        // when
        store.accept(StatusStore.Intent.OnShareClicked)
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnMenuVisibilityChanged should update menu visibility`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(true))
        // then
        assertThat(store.state.menuVisible).isTrue()
        // when
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(false))
        // then
        assertThat(store.state.menuVisible).isFalse()
    }

    @Test
    fun `OnPollOptionSelected should update poll state`() = runTest {
        // given
        store.init()
        // when
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, true))
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        // then
        assertThat(store.state.baseStatus.poll?.ownVotes).isEqualTo(listOf(0, 1))
        // when
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, true))
        // then
        assertThat(store.state.baseStatus.poll?.ownVotes).isEqualTo(listOf(0))
        // when
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        // then
        assertThat(store.state.baseStatus.poll?.ownVotes).isNullOrEmpty()
        // Ignore stale modes and invalid indices even when called directly.
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, false))
        store.accept(StatusStore.Intent.OnPollOptionSelected(-1, true))
        store.accept(StatusStore.Intent.OnPollOptionSelected(3, true))
        store.accept(StatusStore.Intent.OnVoteClicked)
        assertThat(store.state.baseStatus.poll?.ownVotes).isNullOrEmpty()
        verifySuspend(exactly(0)) { api.vote(any(), any()) }
    }

    @Test
    fun `OnVoteClicked should send vote request on success`() = runTest {
        // given
        store.init()
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, true))
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        // when
        store.accept(StatusStore.Intent.OnVoteClicked)
        // then
        assertThat(store.state.baseStatus.poll?.voted).isEqualTo(true)
        assertThat(labels).isEqualTo(
            listOf(
                StatusStore.Label.VoteConfirmed(requireNotNull(store.state.baseStatus.poll)),
                StatusStore.Label.SavedStatusChanged(store.state.baseStatus),
            ),
        )
    }

    @Test
    fun `OnVoteClicked should publish ErrorCaught label on failure`() = runTest {
        // given
        everySuspend { api.vote(any(), any()) } throws IllegalStateException("Test")
        store.init()
        store.accept(StatusStore.Intent.OnPollOptionSelected(1, true))
        store.accept(StatusStore.Intent.OnPollOptionSelected(0, true))
        // when
        store.accept(StatusStore.Intent.OnVoteClicked)
        // then
        assertThat(labels.single() is StatusStore.Label.ErrorCaught).isTrue()
    }

    @Test
    fun `OnUrlClicked should open url on success`() = runTest {
        // given
        val url = "https://ya.ru"
        store.init()
        // when
        store.accept(StatusStore.Intent.OnUrlClicked(url))
        // then
        verify(exactly(1)) { tools.openUrl(url) }
    }

    @Test
    fun `OnUrlClicked should publish ErrorCaught label on failure `() = runTest {
        // given
        val url = "https://ya.ru"
        every { tools.openUrl(any()) } throws IllegalStateException("Test")
        store.init()
        // when
        store.accept(StatusStore.Intent.OnUrlClicked(url))
        // then
        assertThat(labels.count { it is StatusStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun readingChoicesAreIndependentAndUnsetUntilRequested() = runTest {
        store.init()
        assertThat(store.state.mediaHiddenOverride).isNull()
        assertThat(store.state.spoilerExpandedOverride).isNull()
        store.accept(StatusStore.Intent.SetMediaHidden(false))
        store.accept(StatusStore.Intent.SetSpoilerExpanded(true))
        assertThat(store.state.mediaHiddenOverride).isEqualTo(false)
        assertThat(store.state.spoilerExpandedOverride).isEqualTo(true)
    }


    override fun createStore(): Store<StatusStore.Intent, StatusStore.State, StatusStore.Label> =
        StatusStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            status = testStatus,
            extendedInfo = false,
            isOwn = true,
        ).create(autoInit = false)

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}

package com.sedsoftware.tackle.main.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.PreviewCardType
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.Responses
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

abstract class StatusComponentFixture : ComponentTest<StatusComponent>() {

    protected val testStatus: Status = Responses.status.copy(language = "ru")

    protected val api: StatusComponentGateways.Api = mock {
        everySuspend { delete(any(), any()) } returns Unit
        everySuspend { translate(any(), any(), any()) } returns Responses.translation
        everySuspend { translationLanguages() } returns mapOf("ru" to listOf("en"))
        everySuspend { vote(any(), any()) } returns requireNotNull(testStatus.poll).copy(voted = true, ownVotes = listOf(1))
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

    protected val tools: StatusComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
        every { openUrl(any()) } returns Unit
        every { shareUrl(any(), any()) } returns Unit
    }

    protected val activeModel: StatusComponent.Model
        get() = component.model.value

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    override fun createComponent(): StatusComponent = createRow(testStatus)

    protected fun createRow(
        status: Status,
        context: FilterContext = FilterContext.HOME,
        settings: StatusComponentGateways.Settings? = null,
        current: () -> Boolean = { true },
    ): StatusComponent =
        StatusComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            tools = tools,
            dispatchers = testDispatchers,
            output = { componentOutput.add(it) },
            status = status,
            extendedInfo = false,
            ownId = testStatus.account.id,
            filterContext = context,
            settings = settings,
            isCurrentSource = current,
        )
}

class StatusMediaSourceTest : StatusComponentFixture() {
    @Test
    fun removedSourceAndReaderCannotInvokeRetainedAuthorCommands() = runTest {
        var current = true
        val author = createRow(testStatus, current = { current })
        val reader = createRow(testStatus.copy(account = testStatus.account.copy(id = "another")))
        current = false
        for (row in listOf(author, reader)) {
            row.onMenuActionClick(StatusContextAction.EDIT)
            row.onMenuActionClick(StatusContextAction.PIN)
            row.onMenuActionClick(StatusContextAction.DELETE)
            assertThat(row.model.value.deleteConfirmation == null).isTrue()
        }
        author.onMenuActionClick(StatusContextAction.FAVOURITED_BY)
        author.onMenuActionClick(StatusContextAction.BOOKMARK)
        verifySuspend(exactly(0)) { api.pin(any()) }
        verifySuspend(exactly(0)) { api.bookmark(any()) }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun retainedDescriptionAndAttachmentRequireLiveRowAndCurrentAccount() {
        val settings = object : StatusComponentGateways.InstanceSettings {
            override var domain = "one.example"
            override var ownUserId = testStatus.account.id
        }
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "https://example.org/image", "", "", "Private", "", null)
        val post = testStatus.copy(mediaAttachments = listOf(image), sensitive = false, spoilerText = "")
        var current = false
        val row = createRow(post, settings = settings, current = { current })
        fun open() {
            row.onAlternateTextRequest(listOf(image))
            row.onAttachmentClick(image)
        }
        open()
        current = true
        settings.ownUserId = "other"
        open()
        settings.ownUserId = testStatus.account.id
        settings.domain = "two.example"
        open()
        assertThat(componentOutput.isEmpty()).isTrue()
        settings.domain = "one.example"
        open()
        assertThat(componentOutput.size).isEqualTo(2)
    }
}

class StatusDeletionTest : StatusComponentFixture() {
    @Test
    fun deletionBindsToOriginalAndConsumesEachDecisionOnce() = runTest {
        val row = createRow(testStatus.copy(id = "boost", reblog = testStatus))
        row.onMenuActionClick(StatusContextAction.DELETE)
        val cancelled = requireNotNull(row.model.value.deleteConfirmation)
        row.onDeleteDecision(cancelled, confirmed = false)
        row.onMenuActionClick(StatusContextAction.DELETE)
        val current = requireNotNull(row.model.value.deleteConfirmation)
        row.onDeleteDecision(cancelled, confirmed = true)
        component.onDeleteDecision(current, confirmed = true)
        verifySuspend(exactly(0)) { api.delete(any(), any()) }
        row.onDeleteDecision(current, confirmed = true)
        row.onDeleteDecision(current, confirmed = true)
        verifySuspend(exactly(1)) { api.delete(testStatus.id, true) }
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.Deleted(testStatus.id))
    }

    @Test
    fun deletionRechecksAccountDomainAndSourceAtConfirmation() = runTest {
        val settings = object : StatusComponentGateways.InstanceSettings {
            override var domain = "one.example"
            override var ownUserId = testStatus.account.id
        }
        var current = true
        val row = createRow(testStatus, settings = settings, current = { current })
        fun tryDelete(change: () -> Unit) {
            row.onMenuActionClick(StatusContextAction.DELETE)
            val confirmation = requireNotNull(row.model.value.deleteConfirmation)
            change()
            row.onDeleteDecision(confirmation, confirmed = true)
            assertThat(row.model.value.deleteConfirmation == null).isTrue()
        }
        tryDelete { settings.ownUserId = "another-user" }
        settings.ownUserId = testStatus.account.id
        tryDelete { settings.domain = "two.example" }
        settings.domain = "one.example"
        tryDelete { current = false }
        verifySuspend(exactly(0)) { api.delete(any(), any()) }
    }
}

class StatusComponentTest : StatusComponentFixture() {
    @Test
    fun reportMenuTargetsOriginalPostAndAuthorEvenOnMyBoost() {
        val author = testStatus.account.copy(id = "other", acct = "alex@example.org")
        val post = testStatus.copy(id = "post", account = author)
        val boost = testStatus.copy(id = "boost", reblog = post)
        val expected = ComponentOutput.SingleStatus.ReportRequested(author.id, author.acct, post.id)
        listOf(post, boost).forEach {
            val row = createRow(it)
            row.onMenuRequest(true)
            assertThat(StatusContextAction.REPORT in row.model.value.menuActions).isTrue()
            row.onMenuActionClick(StatusContextAction.REPORT)
            assertThat(row.model.value.menuVisible).isFalse()
        }
        assertThat(componentOutput).isEqualTo(listOf(expected, expected))
    }

    @Test
    fun ownPostCannotBeReportedEvenWhenBoostedByAnotherAccount() {
        val boost = testStatus.copy(id = "boost", account = testStatus.account.copy(id = "other"), reblog = testStatus)
        listOf(testStatus, boost).forEach {
            val row = createRow(it)
            row.onMenuRequest(true)
            assertThat(StatusContextAction.REPORT in row.model.value.menuActions).isFalse()
            row.onMenuActionClick(StatusContextAction.REPORT)
        }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun warningOnBoostAndBlurOnOriginalRequireSeparateActions() {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val warning = FilterResult(filter, emptyList(), emptyList())
        val blur = warning.copy(filter = filter.copy(id = "2", title = "Photos", filterAction = FilterAction.BLUR))
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "https://example.org/image", "", "", "", "", null)
        val post = testStatus.copy(filtered = listOf(blur), mediaAttachments = listOf(image))
        val boost = testStatus.copy(id = "boost", reblog = post, filtered = listOf(warning))
        val row = createRow(boost)

        assertThat(row.model.value.postWarnings).isEqualTo(listOf("Sports"))
        assertThat(row.model.value.mediaWarnings).isEqualTo(listOf("Photos"))
        assertThat(row.model.value.postVisible).isFalse()
        row.onStatusClick()
        row.onFilterToggle(FilterAction.WARN)
        assertThat(row.model.value.postVisible).isTrue()
        assertThat(row.model.value.mediaVisible).isFalse()
        row.onAttachmentClick(image)
        assertThat(componentOutput.isEmpty()).isTrue()
        row.onFilterToggle(FilterAction.BLUR)
        assertThat(row.model.value.mediaVisible).isTrue()
        row.onAttachmentClick(image)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ViewImage(listOf(image), 0, testStatus.id))
        row.onFilterToggle(FilterAction.WARN)
        assertThat(row.model.value.mediaVisible).isFalse()
        assertThat(createRow(boost, FilterContext.ACCOUNT).model.value.mediaVisible).isTrue()
    }

    @Test
    fun notificationCardsWarnForUnknownActionsAndNeverRevealHiddenMatches() {
        val context = FilterContext.NOTIFICATIONS
        val filter = Filter("1", "New action", listOf(context), null, FilterAction.UNKNOWN, emptyList(), emptyList())
        val warning = FilterResult(filter, emptyList(), emptyList())
        val post = testStatus.copy(filtered = listOf(warning))
        val row = createRow(post, context)
        assertThat(row.model.value.postVisible).isFalse()
        row.onFilterToggle(FilterAction.WARN)
        assertThat(row.model.value.postVisible).isTrue()
        val hide = warning.copy(filter = filter.copy(id = "2", filterAction = FilterAction.HIDE))
        val hidden = createRow(post.copy(filtered = listOf(warning, hide)), context)
        hidden.onFilterToggle(FilterAction.WARN)
        hidden.onFilterToggle(FilterAction.HIDE)
        assertThat(hidden.model.value.postVisible).isFalse()
        hidden.onStatusClick()
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun missingInstanceCachePreservesOtherMenuActions() {
        everySuspend { api.supportsQuotes() } throws IllegalStateException("No cached instance")
        val row = createRow(testStatus.copy(quoteApproval = QuoteApproval(currentUser = "automatic")))
        row.onMenuRequest(true)
        assertThat(StatusContextAction.QUOTE in row.model.value.menuActions).isFalse()
        assertThat(StatusContextAction.FAVOURITED_BY in row.model.value.menuActions).isTrue()
    }

    @Test
    fun quoteActionsRespectServerAndAuthorPermissions() {
        val post = testStatus.copy(visibility = StatusVisibility.PUBLIC, quoteApproval = QuoteApproval(currentUser = "manual"))
        everySuspend { api.supportsQuotes() } returns false
        val old = createRow(post)
        old.onMenuRequest(true)
        assertThat(StatusContextAction.QUOTES in old.model.value.menuActions).isFalse()
        old.onMenuActionClick(StatusContextAction.REQUEST_QUOTE)
        assertThat(componentOutput.isEmpty()).isTrue()

        everySuspend { api.supportsQuotes() } returns true
        val denied = createRow(post.copy(quoteApproval = QuoteApproval(currentUser = "denied")))
        denied.onMenuRequest(true)
        assertThat(StatusContextAction.QUOTE in denied.model.value.menuActions).isFalse()
        assertThat(StatusContextAction.QUOTES in denied.model.value.menuActions).isTrue()
        val row = createRow(post.copy(id = "boost", reblog = post))
        row.onMenuRequest(true)
        row.onMenuActionClick(StatusContextAction.REQUEST_QUOTE)
        row.onMenuRequest(true)
        row.onMenuActionClick(StatusContextAction.QUOTES)
        assertThat(componentOutput.toList()).isEqualTo(
            listOf(
                ComponentOutput.SingleStatus.QuoteCalled(QuoteTarget(post.id, post.account.acct, post.visibility, true)),
                ComponentOutput.SingleStatus.QuotesRequested(post.id),
            )
        )
    }

    @Test
    fun reactionListsAndPollRefreshUseTheOriginalPost() = runTest {
        val boost = createRow(testStatus.copy(id = "boost", reblog = testStatus, poll = null))
        listOf(StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY).forEach { action ->
            boost.onMenuRequest(true)
            assertThat(action in boost.model.value.menuActions).isTrue()
            boost.onMenuActionClick(action)
            assertThat(boost.model.value.menuVisible).isFalse()
        }
        assertThat(componentOutput.toList()).isEqualTo(
            listOf(
                ComponentOutput.SingleStatus.ReactionsRequested(testStatus.id, false),
                ComponentOutput.SingleStatus.ReactionsRequested(testStatus.id, true),
            )
        )
        val updated = requireNotNull(testStatus.poll).copy(expired = true)
        everySuspend { api.getPoll(updated.id) } returns updated
        boost.onRefreshPollClick()
        assertThat(boost.model.value.status.poll).isEqualTo(updated)
    }

    @Test
    fun authorCanEditOriginalThroughAnotherAccountsBoost() {
        val boost = createRow(testStatus.copy(id = "boost", account = testStatus.account.copy(id = "other"), reblog = testStatus))
        listOf(component, boost).forEach { row ->
            row.onMenuRequest(true)
            assertThat(StatusContextAction.EDIT in row.model.value.menuActions).isTrue()
            row.onMenuActionClick(StatusContextAction.EDIT)
            assertThat(row.model.value.menuVisible).isFalse()
        }
        assertThat(componentOutput).isEqualTo(List(2) { ComponentOutput.SingleStatus.EditRequested(testStatus) })
    }

    @Test
    fun readerCannotEditAnotherAuthorsPostEvenAfterBoostingIt() {
        val other = testStatus.copy(account = testStatus.account.copy(id = "other"))
        listOf(createRow(other), createRow(testStatus.copy(id = "boost", reblog = other))).forEach { row ->
            row.onMenuRequest(true)
            assertThat(StatusContextAction.EDIT in row.model.value.menuActions).isFalse()
            row.onMenuActionClick(StatusContextAction.EDIT)
        }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun authorClickRequestsTheOriginalAccountEvenInsideABoost() {
        val original = testStatus.copy(account = testStatus.account.copy(id = "original"))
        createRow(original).onAuthorClick()
        createRow(testStatus.copy(id = "boost", reblog = original)).onAuthorClick()
        assertThat(componentOutput).isEqualTo(List(2) { ComponentOutput.SingleStatus.AuthorRequested("original") })
    }

    @Test
    fun blankOriginalAuthorIdCannotOpenTheBoostingAccount() {
        val original = testStatus.copy(account = testStatus.account.copy(id = " "))
        createRow(testStatus.copy(id = "boost", reblog = original)).onAuthorClick()
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun statusClickRequestsItsThread() {
        component.onStatusClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested(testStatus.id))
    }

    @Test
    fun quoteClickRequestsQuotedThreadEvenInsideBoost() {
        val quote = StatusQuote(QuoteState.ACCEPTED, quotedStatus = testStatus.copy(id = "quoted"))
        val post = testStatus.copy(quote = quote)
        val boost = createRow(testStatus.copy(id = "boost", reblog = post))
        boost.onStatusClick(quoted = true)
        boost.onStatusClick()
        createRow(testStatus.copy(quote = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "nested"))).onStatusClick(quoted = true)

        assertThat(componentOutput.toList()).isEqualTo(
            listOf(
                ComponentOutput.SingleStatus.ThreadRequested("quoted"),
                ComponentOutput.SingleStatus.ThreadRequested(post.id),
                ComponentOutput.SingleStatus.ThreadRequested("nested"),
            )
        )
    }

    @Test
    fun missingOrUnavailableQuoteCannotOpenThread() {
        component.onStatusClick(quoted = true)
        createRow(testStatus.copy(quote = StatusQuote(QuoteState.ACCEPTED))).onStatusClick(quoted = true)
        val blocked = StatusQuote(QuoteState.BLOCKED_ACCOUNT, quotedStatusId = "hidden")
        createRow(testStatus.copy(quote = blocked)).onStatusClick(quoted = true)
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun readerCanRequestHistoryOfAnotherAuthorsEditedPost() {
        val edited = testStatus.copy(account = testStatus.account.copy(id = "other"), editedAt = testStatus.createdAt)
        createRow(edited).onHistoryClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.HistoryRequested(edited.id))
    }

    @Test
    fun boostRequestsHistoryOfEditedOriginal() {
        val original = testStatus.copy(editedAt = testStatus.createdAt)
        createRow(testStatus.copy(id = "boost", editedAt = null, reblog = original)).onHistoryClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.HistoryRequested(original.id))
    }

    @Test
    fun uneditedPostDoesNotRequestHistory() {
        createRow(testStatus.copy(editedAt = null)).onHistoryClick()
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun boostClickRequestsOriginalThread() {
        val boost = createRow(testStatus.copy(id = "boost", reblog = testStatus))
        boost.onStatusClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested(testStatus.id))
    }

    @Test
    fun `onMenuActionClick should run menu actions`() = runTest {
        // given
        // when
        component.onMenuRequest(true)
        component.onMenuActionClick(StatusContextAction.TRANSLATE)
        // then
        assertThat(activeModel.translation).isNotNull()
        assertThat(activeModel.translationDisplayed).isTrue()
        // when
        component.onMenuActionClick(StatusContextAction.SHOW_ORIGINAL)
        // then
        assertThat(activeModel.translationDisplayed).isFalse()
        // when
        component.onMenuRequest(true)
        component.onMenuActionClick(StatusContextAction.PIN)
        assertThat(activeModel.menuVisible).isFalse()
        // then
        assertThat(activeModel.status.pinned).isTrue()
        verifySuspend(exactly(1)) { api.pin(testStatus.id) }
        // when
        component.onMenuActionClick(StatusContextAction.UNPIN)
        // then
        assertThat(activeModel.status.pinned).isFalse()
        verifySuspend(exactly(1)) { api.unpin(testStatus.id) }
        // when
        component.onMenuActionClick(StatusContextAction.BOOKMARK)
        // then
        assertThat(activeModel.status.bookmarked).isTrue()
        verifySuspend(exactly(1)) { api.bookmark(testStatus.id) }
        // when
        component.onMenuActionClick(StatusContextAction.UNBOOKMARK)
        // then
        assertThat(activeModel.status.bookmarked).isFalse()
        verifySuspend(exactly(1)) { api.unbookmark(testStatus.id) }
        // when
        component.onMenuActionClick(StatusContextAction.MUTE)
        // then
        assertThat(activeModel.status.muted).isTrue()
        verifySuspend(exactly(1)) { api.mute(testStatus.id) }
        // when
        component.onMenuActionClick(StatusContextAction.UNMUTE)
        // then
        assertThat(activeModel.status.muted).isFalse()
        verifySuspend(exactly(1)) { api.unmute(testStatus.id) }
    }

    @Test
    fun boostFromOlderCardDoesNotReplaceAnEditedPostOrItsFilters() {
        val filter = Filter("1", "Music", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val latest = testStatus.copy(
            content = "updated",
            filtered = listOf(FilterResult(filter, emptyList(), emptyList())),
            quote = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "42"),
        )
        val old = testStatus.copy(editedAt = null, reblogged = true, reblogsCount = 7)
        val updated = listOf(latest).withUpdatedStatus(old)
        assertThat(updated.single()).isEqualTo(latest.copy(reblogged = true, reblogsCount = 7))
    }

    @Test
    fun savedUpdatesKeepTimelineFiltersOnOriginalAndBoostUntilAnEdit() {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val original = testStatus.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val boost = testStatus.copy(id = "boost", reblog = original)
        val posts = listOf(original, boost)
        val saved = original.copy(bookmarked = true)
        assertThat(posts.withUpdatedStatus(testStatus.copy(bookmarked = true)))
            .isEqualTo(listOf(saved, boost.copy(reblog = saved)))
        val edit = testStatus.copy(content = "Changed")
        assertThat(posts.withUpdatedStatus(edit)).isEqualTo(listOf(edit, boost.copy(reblog = edit)))
    }

    @Test
    fun savingBoostPublishesOriginalWithItsFiltersAndServerCounter() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val original = testStatus.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val row = createRow(testStatus.copy(id = "boost", reblog = original))
        everySuspend { api.favourite(original.id) } returns testStatus.copy(favourited = true, favouritesCount = 23)
        row.onFilterToggle(FilterAction.WARN)
        row.onStatusAction(StatusAction.FAVOURITE)
        val favourite = original.copy(favourited = true, favouritesCount = 23)
        assertThat(row.model.value.status).isEqualTo(favourite)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.Updated(favourite))

        row.onMenuActionClick(StatusContextAction.BOOKMARK)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.Updated(favourite.copy(bookmarked = true)))
        verifySuspend(exactly(1)) { api.bookmark(original.id) }
    }

    @Test
    fun failedRemovalRollsBackWithoutUpdatingParentAndCanBeRetried() = runTest {
        val post = testStatus.copy(bookmarked = true, favourited = true)
        val row = createRow(post)
        val failure = IllegalStateException("offline")
        everySuspend { api.unbookmark(post.id) } throws failure
        everySuspend { api.unfavourite(post.id) } throws failure
        row.onMenuActionClick(StatusContextAction.UNBOOKMARK)
        row.onStatusAction(StatusAction.FAVOURITE)
        assertThat(row.model.value.status).isEqualTo(post)
        assertThat(componentOutput).isEqualTo(List(2) { ComponentOutput.Common.ErrorCaught(failure) })

        everySuspend { api.unbookmark(post.id) } returns testStatus
        everySuspend { api.unfavourite(post.id) } returns testStatus
        row.onMenuActionClick(StatusContextAction.UNBOOKMARK)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.Updated(post.copy(bookmarked = false)))
        row.onStatusAction(StatusAction.FAVOURITE)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.Updated(testStatus))
        assertThat(row.model.value.status).isEqualTo(testStatus)
    }

    @Test
    fun `on favourite click should favourite status`() = runTest {
        // given
        // when
        component.onStatusAction(StatusAction.FAVOURITE)
        // then
        assertThat(activeModel.status.favourited).isTrue()
        verifySuspend(exactly(1)) { api.favourite(testStatus.id) }
        // when
        component.onStatusAction(StatusAction.FAVOURITE)
        // then
        assertThat(activeModel.status.favourited).isFalse()
        verifySuspend(exactly(1)) { api.unfavourite(testStatus.id) }
    }

    @Test
    fun `on reblog click should reblog status`() = runTest {
        // given
        // when
        component.onStatusAction(StatusAction.REBLOG)
        // then
        assertThat(activeModel.status.reblogged).isTrue()
        verifySuspend(exactly(1)) { api.boost(testStatus.id) }
        // when
        component.onStatusAction(StatusAction.REBLOG)
        // then
        assertThat(activeModel.status.reblogged).isFalse()
        verifySuspend(exactly(1)) { api.unboost(testStatus.id) }
    }

    @Test
    fun `onMenuRequest should control menu visibility`() = runTest {
        // given
        // when
        component.onMenuRequest(true)
        // then
        assertThat(activeModel.menuVisible).isTrue()
        // when
        component.onMenuRequest(false)
        // then
        assertThat(activeModel.menuVisible).isFalse()
    }

    @Test
    fun `onPollSelect should update poll state`() = runTest {
        // given
        val selectedOption1 = 2
        val selectedOption2 = 0
        // when
        component.onPollSelect(selectedOption2, true)
        component.onPollSelect(selectedOption1, true)
        // then
        assertThat(activeModel.status.poll?.ownVotes).isEqualTo(listOf(0, 2))
    }

    @Test
    fun `onVoteClick should call for vote`() = runTest {
        // given
        component.onPollSelect(1, true)
        // when
        component.onVoteClick()

        // then
        assertThat(activeModel.status.poll).isEqualTo(testStatus.poll?.copy(voted = true, ownVotes = listOf(1)))
        verifySuspend(exactly(1)) { api.vote(activeModel.status.poll?.id.orEmpty(), listOf(1)) }
    }

    @Test
    fun sharingABoostUsesTheOriginalAuthorAndUrlAndSkipsMissingLinks() = runTest {
        val original = testStatus.copy(url = "https://example.org/@author/42")
        val boost = testStatus.copy(id = "boost", account = testStatus.account.copy(displayName = "Reader"), url = "", reblog = original)
        createRow(boost).onStatusAction(StatusAction.SHARE)
        verify(exactly(1)) { tools.shareUrl(original.account.displayName, original.url) }

        createRow(boost.copy(reblog = original.copy(url = " "))).onStatusAction(StatusAction.SHARE)
        verify(exactly(0)) { tools.shareUrl(any(), any()) }
    }

    @Test
    fun `on share click should call for share`() = runTest {
        // given
        // when
        component.onStatusAction(StatusAction.SHARE)
        // then
        verify(exactly(1)) { tools.shareUrl(testStatus.account.displayName, testStatus.url) }
    }


    @Test
    fun localActionsCannotReopenARestrictedQuoteOnTheSameRevision() = runTest {
        val accepted = StatusQuote(QuoteState.ACCEPTED, testStatus.copy(id = "quoted"))
        val stale = testStatus.copy(quote = accepted, bookmarked = true)
        for (state in QuoteState.entries.filterNot { it == QuoteState.ACCEPTED }) {
            val row = testStatus.copy(quote = StatusQuote(state))
            val current = listOf(row).withUpdatedStatus(stale).single()
            assertThat(current.quote).isEqualTo(row.quote)
            assertThat(current.bookmarked).isTrue()
            createRow(current).onStatusClick(quoted = true)
            val boost = testStatus.copy(id = "boost", reblog = row)
            val incoming = boost.copy(reblog = stale)
            assertThat(listOf(boost).withUpdatedStatus(incoming).single().reblog?.quote).isEqualTo(row.quote)
        }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun unsafeLinkNeverReachesPlatformTools() = runTest {
        component.onUrlClick("https://trails.example/<bad>")
        component.onUrlClick("file:///local")
        component.onUrlClick("https://trails.example@other.example/")
        verify(exactly(0)) { tools.openUrl(any()) }
    }

    @Test
    fun boostedPreviewPreservesOriginalWebAddressAtPlatformBoundary() = runTest {
        val addresses = listOf(
            "HTTPS://Trails.example:8443/@rider?q=ab%2Fc&to=https://other.example/@jo#map",
            "http://trails.example:8080/a?next=@other.example",
            "https://[2001:db8::2]:8443/path",
            "trails.example/@rider",
            "https://пример.рф/дорожка",
            "https://[::ffff:192.0.2.1]/map",
            "https://trails.example/@trails.example/path",
            "https://trails.example/?next=https://other.example/map",
        )
        for (address in addresses) {
            val card = PreviewCard(address, "", "", PreviewCardType.LINK, emptyList(), "", "", "", 0, 0, "", "", "")
            val post = testStatus.copy(id = "original", card = card)
            createRow(testStatus.copy(reblog = post)).onUrlClick(address)
            val expected = if (address.contains("://")) address else "https://$address"
            verify(exactly(1)) { tools.openUrl(expected) }
        }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun filesUseTheFirstValidAbsoluteDestinationOnlyWhileRevealed() = runTest {
        val remote = "HTTPS://[::1]:8080/@rider?next=https://other.example/post#map"
        val file = MediaAttachment("a", MediaAttachmentType.UNKNOWN, "https://a.test:99999/f", "", remote, "", "", null)
        val row = createRow(testStatus.copy(mediaAttachments = listOf(file), spoilerText = "Warning", sensitive = true))
        val open = { row.onAttachmentClick(file) }
        row.onSpoilerExpandedChange(true)
        row.onMediaHiddenChange(true)
        open()
        row.onMediaHiddenChange(false)
        row.onSpoilerExpandedChange(false)
        open()
        row.onSpoilerExpandedChange(true)
        row.onAttachmentClick(file.copy(id = "replaced"))
        verify(exactly(0)) { tools.openUrl(any()) }
        open()
        verify(exactly(1)) { tools.openUrl(remote) }
    }

    @Test
    fun unknownAttachmentOpensOnlyWebLinksAndDoesNotEnterImageGallery() = runTest {
        val remote = "https://cdn.example.org/file?x=3"
        val file = MediaAttachment("a", MediaAttachmentType.UNKNOWN, "javascript:void(0)", "", remote, "", "", null)
        val image = file.copy(id = "b", type = MediaAttachmentType.IMAGE, url = remote)
        val row = createRow(testStatus.copy(mediaAttachments = listOf(file, image)))
        row.onAttachmentClick(file)
        verify(exactly(1)) { tools.openUrl(remote) }
        row.onAttachmentClick(file.copy(remoteUrl = "file:///secret"))
        verify(exactly(0)) { tools.openUrl(any()) }
        row.onAttachmentClick(image)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ViewImage(listOf(image), 0, testStatus.id))
    }

    @Test
    fun `onUrlClick should call for open url`() = runTest {
        // given
        val url = "https://google.com"
        // when
        component.onUrlClick(url)
        // then
        verify(exactly(1)) { tools.openUrl(url) }
    }

    @Test
    fun `on reply click should publish output for replying`() = runTest {
        // given
        // when
        component.onStatusAction(StatusAction.REPLY)
        // then
        val output = componentOutput.firstOrNull { it is ComponentOutput.SingleStatus.ReplyCalled } as ComponentOutput.SingleStatus.ReplyCalled
        assertThat(output.target.statusId).isEqualTo(testStatus.id)
    }

    @Test
    fun `onHashTagClick should publish output with hash tag`() = runTest {
        // given
        val hashtag = "tag"
        // when
        component.onHashTagClick(hashtag)
        // then
        val output = componentOutput.firstOrNull { it is ComponentOutput.SingleStatus.HashTagClicked } as ComponentOutput.SingleStatus.HashTagClicked
        assertThat(output.hashTag).isEqualTo(hashtag)
    }

    @Test
    fun mentionsInBoostUseLocalIdsEvenWithIdenticalUsernames() {
        val original = testStatus.copy(
            mentions = listOf(
                StatusMention("91", "jo", "", "jo@a.example"),
                StatusMention("83", "jo", "", "jo@b.example"),
                StatusMention("52", "jo", "", "jo"),
            )
        )
        val boost = createRow(testStatus.copy(id = "boost", reblog = original))
        boost.onMentionClick("@JO@b.example")
        boost.onMentionClick("@jo")
        boost.onMentionClick("@jo@c.example")
        assertThat(componentOutput).isEqualTo(
            listOf(
                ComponentOutput.SingleStatus.AuthorRequested("83"),
                ComponentOutput.SingleStatus.AuthorRequested("52"),
                ComponentOutput.SingleStatus.MentionClicked("@jo@c.example"),
            )
        )
    }

    @Test
    fun `onMentionClick should publish output with mention`() = runTest {
        // given
        val mention = "@mention"
        // when
        component.onMentionClick(mention)
        // then
        val output = componentOutput.firstOrNull { it is ComponentOutput.SingleStatus.MentionClicked } as ComponentOutput.SingleStatus.MentionClicked
        assertThat(output.mention).isEqualTo(mention)
    }

    @Test
    fun explicitChoicesOverrideReadingDefaultsForTheOriginalPostInABoost() {
        val post = testStatus.copy(sensitive = true, spoilerText = "Spoilers")
        val row = createRow(testStatus.copy(id = "boost", reblog = post))
        val open = UserPreferences(expandMedia = "show_all", expandSpoilers = true)
        val closed = UserPreferences(expandMedia = "hide_all")
        assertThat(row.model.value.hideMedia(UserPreferences())).isTrue()
        assertThat(row.model.value.hideMedia(open)).isFalse()
        assertThat(row.model.value.expandPost(open)).isTrue()
        assertThat(row.model.value.expandPost(closed)).isFalse()
        row.onMediaHiddenChange(true)
        row.onSpoilerExpandedChange(false)
        assertThat(row.model.value.hideMedia(open)).isTrue()
        assertThat(row.model.value.expandPost(open)).isFalse()
        row.onMediaHiddenChange(false)
        row.onSpoilerExpandedChange(true)
        assertThat(row.model.value.hideMedia(closed)).isFalse()
        assertThat(row.model.value.expandPost(closed)).isTrue()
    }

    @Test
    fun hideAllAlsoCoversOrdinaryMedia() {
        val preferences = UserPreferences(expandMedia = "hide_all")
        assertThat(activeModel.hideMedia(UserPreferences())).isFalse()
        assertThat(activeModel.hideMedia(preferences)).isTrue()
        component.onMediaHiddenChange(false)
        assertThat(activeModel.hideMedia(preferences)).isFalse()
    }


    @Test
    fun replyingToBoostUsesOriginalAuthorAndOtherParticipantsOnce() {
        val parent = testStatus.copy(
            id = "parent",
            account = testStatus.account.copy(id = "author", acct = "alex@example.org"),
            visibility = StatusVisibility.PRIVATE,
            mentions = listOf(
                StatusMention(testStatus.account.id, "me", "", "me"),
                StatusMention("author", "alex", "", "alex@example.org"),
                StatusMention("guest", "jo", "", "jo"),
                StatusMention("guest", "jo", "", "Jo"),
            ),
        )
        createRow(testStatus.copy(reblog = parent)).onStatusAction(StatusAction.REPLY)
        val target = (componentOutput.single() as ComponentOutput.SingleStatus.ReplyCalled).target
        assertThat(target.statusId).isEqualTo(parent.id)
        assertThat(target.author).isEqualTo("alex@example.org")
        assertThat(target.recipients).isEqualTo(listOf("alex@example.org", "jo"))
        assertThat(target.visibility).isEqualTo(StatusVisibility.PRIVATE)
    }
}

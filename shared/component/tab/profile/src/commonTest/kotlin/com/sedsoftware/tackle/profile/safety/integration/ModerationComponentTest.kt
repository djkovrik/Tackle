package com.sedsoftware.tackle.profile.safety.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SafetyModerationApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.DomainPage
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class ModerationComponentTest : ComponentTest<ModerationComponent>() {
    private val post = ModerationFixtures.status
    private val account = post.account
    private val id = account.id
    private val flags = SafetyRelationship(id, blocking = false, muting = false, mutingNotifications = false, domainBlocking = false)
    private val error = TackleException.RemoteServerException(null, 401, "Unauthorized")
    private val errors = mutableListOf<Throwable>()
    private val blocked = mutableListOf<String>()
    private var changes = 0
    private val api: SafetyModerationApi = mock {
        everySuspend { getSafetyRelationship(id) } returns flags
        everySuspend { getRules() } returns listOf(Rule("rule", "No harassment", ""))
        everySuspend { reportStatuses(id, null) } returns StatusPage(listOf(post), null)
        everySuspend { unmuteAccount(id) } returns flags
        everySuspend { setAccountBlocked(id, false) } returns flags
        everySuspend { setDomainBlocked(any(), any()) } returns Unit
    }

    @BeforeTest
    fun before() = setUp()

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    override fun createComponent(): ModerationComponent = create(own = false)

    private fun create(own: Boolean, initialPostId: String? = null): ModerationComponent = ModerationComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        api = api,
        accountId = if (own) null else account.id,
        handle = if (own) null else account.acct,
        initialPostId = initialPostId,
        dispatcher = testDispatchers.main,
        onError = { errors += it },
        onAccountBlocked = { blocked += it },
        onChanged = { changes++ },
    )

    @Test
    fun muteNotificationPreferenceAndBlocksFollowTheReturnedState() = runTest {
        val muted = flags.copy(muting = true)
        everySuspend { api.muteAccount(id, false) } returns muted
        everySuspend { api.muteAccount(id, true) } returns muted.copy(mutingNotifications = true)
        everySuspend { api.setAccountBlocked(id, true) } returns flags.copy(blocking = true)
        with(component) {
            assertThat(model.value.domain).isEqualTo("social.example.org")
            onAction(Action.MUTE)
            assertThat(model.value.relationship).isEqualTo(muted)
            onAction(Action.MUTE_WITH_NOTIFICATIONS)
            assertThat(model.value.relationship?.mutingNotifications).isEqualTo(true)
            onAction(Action.UNMUTE)
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.relationship).isEqualTo(flags)
            onAction(Action.BLOCK)
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.relationship?.blocking).isEqualTo(true)
            onAction(Action.UNBLOCK)
            onConfirm(checkNotNull(model.value.confirmation))
            onAction(Action.BLOCK_DOMAIN)
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.relationship?.domainBlocking).isEqualTo(true)
            onAction(Action.UNBLOCK_DOMAIN)
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.relationship).isEqualTo(flags)
            assertThat(changes).isEqualTo(7)
            assertThat(blocked).isEqualTo(listOf(id))
        }
        verifySuspend(exactly(1)) { api.setDomainBlocked("social.example.org", true) }
        verifySuspend(exactly(1)) { api.setDomainBlocked("social.example.org", false) }
    }

    @Test
    fun listRetryUsesServerCursorAndUndoRemovesOnlySuccessfulRows() = runTest {
        everySuspend { api.getMutes(null) } returns AccountPage(listOf(account), "cursor")
        everySuspend { api.getMutes("cursor") } throws error
        everySuspend { api.getBlocks(null) } returns AccountPage(listOf(account), null)
        everySuspend { api.getDomainBlocks(null) } returns DomainPage(listOf("example.org"), null)
        with(create(own = true)) {
            onLoadMore()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            assertThat(model.value.entries.single().id).isEqualTo(id)
            everySuspend { api.getMutes("cursor") } returns AccountPage(listOf(account, account.copy(id = "2")), "cursor")
            onRetry()
            assertThat(model.value.hasMore).isFalse()
            onUndo(model.value.entries.first())
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.entries.single().id).isEqualTo("2")
            onSection(Section.BLOCKED)
            onUndo(model.value.entries.single())
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.entries.isEmpty()).isTrue()
            onSection(Section.DOMAINS)
            everySuspend { api.setDomainBlocked("example.org", false) } throws error
            onUndo(model.value.entries.single())
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            onRetry()
            assertThat(model.value.uncertain).isNull()
            assertThat(model.value.entries.single().id).isEqualTo("example.org")
            everySuspend { api.setDomainBlocked("example.org", false) } returns Unit
            onUndo(model.value.entries.single())
            onConfirm(checkNotNull(model.value.confirmation))
            assertThat(model.value.entries.isEmpty()).isTrue()
            assertThat(changes).isEqualTo(3)
            assertThat(errors).isEqualTo(listOf(error, error))
        }
    }

    @Test
    fun reportChecksRulesFiltersEvidenceAndOnlyResubmitsOnExplicitRetry() = runTest {
        val filter = Filter("f", "secret", listOf(FilterContext.ACCOUNT), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = post.copy(id = "secret", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val other = post.copy(id = "other", account = account.copy(id = "other"))
        val boost = post.copy(id = "boost", reblog = post)
        everySuspend { api.reportStatuses(id, null) } returns StatusPage(listOf(hidden, other, boost, post), "older")
        everySuspend { api.reportStatuses(id, "older") } returns StatusPage(listOf(post, post.copy(id = "2")), null)
        val expected = AccountReport(id, "violation", "Details", listOf("rule"), listOf("2"))
        everySuspend { api.reportAccount(expected) } throws error
        with(component) {
            onOpenReport()
            assertThat(model.value.report?.posts?.single()?.id).isEqualTo(post.id)
            onReason(Reason.VIOLATION)
            onRule("unknown")
            onPost("secret")
            onSend()
            verifySuspend(exactly(0)) { api.reportAccount(any()) }
            onRule("rule")
            onLoadMore()
            onPost("2")
            onComment(" Details ")
            val draft = checkNotNull(model.value.report)
            onSend()
            val first = checkNotNull(model.value.report)
            onConfirmReport(first)
            assertThat(model.value.feedback).isEqualTo(Feedback.SEND_FAILED)
            assertThat(model.value.report).isEqualTo(draft.copy(unconfirmed = true))
            onRetry()
            assertThat(errors).isEqualTo(listOf(error))
            everySuspend { api.reportAccount(expected) } returns Unit
            onSend()
            onConfirmReport(first)
            assertThat(model.value.report?.confirming).isEqualTo(true)
            onConfirmReport(checkNotNull(model.value.report))
            onSend()
            assertThat(model.value.feedback).isEqualTo(Feedback.SENT)
            assertThat(model.value.report).isNull()
            verifySuspend(exactly(2)) { api.reportAccount(expected) }
            assertThat(changes).isEqualTo(0)
        }
    }

    @Test
    fun reportCloseDropsDraftAndSpamDoesNotSendStaleRuleIds() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        with(component) {
            onOpenReport()
            onComment("Example")
            onCloseReport()
            val old = requireNotNull(model.value.report)
            assertThat(old.discarding).isEqualTo(true)
            onCloseReport()
            onDiscardReport(old)
            assertThat(model.value.report?.comment).isEqualTo("Example")
            onCloseReport()
            onDiscardReport(requireNotNull(model.value.report))
            assertThat(model.value.report).isNull()
            onOpenReport()
            assertThat(model.value.report?.valid).isEqualTo(false)
            onReason(Reason.VIOLATION)
            onRule("rule")
            onReason(Reason.SPAM)
            onSend()
            onConfirmReport(checkNotNull(model.value.report))
        }
        verifySuspend(exactly(1)) { api.reportAccount(AccountReport(id, "spam", "", emptyList(), emptyList())) }
    }

    @Test
    fun reportFromCardPreselectsPostOutsideFirstPageAndAllowsRemoval() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        everySuspend { api.reportStatuses(id, null) } returns StatusPage(listOf(post), "older")
        everySuspend { api.reportStatuses(id, "older") } returns StatusPage(listOf(post.copy(id = "42")), null)
        with(create(own = false, initialPostId = "42")) {
            assertThat(model.value.report?.postIds).isEqualTo(setOf("42"))
            onPost("42")
            onLoadMore()
            assertThat(model.value.report?.postIds).isEqualTo(emptySet<String>())
            onPost(post.id)
            onReason(Reason.SPAM)
            onSend()
            onConfirmReport(checkNotNull(model.value.report))
            assertThat(model.value.feedback).isEqualTo(Feedback.SENT)
            assertThat(model.value.relationship).isEqualTo(flags)
        }
        verifySuspend(exactly(1)) { api.reportAccount(AccountReport(id, "spam", "", emptyList(), listOf(post.id))) }
    }

    @Test
    fun reportFromCardCanBeSentWithoutLoadingOlderPosts() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        with(create(own = false, initialPostId = "42")) {
            onReason(Reason.SPAM)
            onSend()
            onConfirmReport(checkNotNull(model.value.report))
        }
        verifySuspend(exactly(1)) { api.reportAccount(AccountReport(id, "spam", "", emptyList(), listOf("42"))) }
        with(create(own = false, initialPostId = post.id)) {
            onCloseReport()
            assertThat(model.value.report).isNull()
            assertThat(model.value.relationship).isEqualTo(flags)
        }
    }

    @Test
    fun evidenceRetryCannotResolveOrRepeatAnUnconfirmedReport() = runTest {
        everySuspend { api.reportStatuses(id, null) } throws IllegalStateException("Page unavailable")
        everySuspend { api.reportAccount(any()) } throws IllegalStateException("No receipt")
        with(create(own = false, initialPostId = "0040")) {
            onReason(Reason.SPAM)
            onSend()
            onConfirmReport(checkNotNull(model.value.report))
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            everySuspend { api.reportStatuses(id, null) } returns StatusPage(listOf(post), null)
            onRetry()
            onRetry()
            val draft = checkNotNull(model.value.report)
            assertThat(draft.unconfirmed).isTrue()
            assertThat(draft.postIds).isEqualTo(setOf("0040"))
            assertThat(draft.posts.single().id).isEqualTo(post.id)
            assertThat(model.value.reportSent).isFalse()
            verifySuspend(exactly(1)) { api.reportAccount(any()) }
        }
    }

    @Test
    fun onlyTheCurrentReviewCanSubmitEvenWhenTheDraftIsIdentical() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        with(component) {
            onOpenReport()
            onComment("A")
            onSend()
            val old = checkNotNull(model.value.report)
            onComment("hidden edit")
            onPost(post.id)
            onRetry()
            onCloseReport()
            onComment("B")
            onComment("A")
            onSend()
            val latest = checkNotNull(model.value.report)
            assertThat(latest).isEqualTo(old)
            onConfirmReport(old)
            onConfirmReport(latest.copy())
            verifySuspend(exactly(0)) { api.reportAccount(any()) }
            onConfirmReport(latest)
            onConfirmReport(latest)
            verifySuspend(exactly(1)) { api.reportAccount(AccountReport(id, "other", "A", emptyList(), emptyList())) }
        }
    }

    @Test
    fun sentReportKeepsConfirmationWhileRetryingOnlyTheRelationship() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        everySuspend { api.getSafetyRelationship(id) } throws IllegalStateException("Offline")
        with(create(own = false, initialPostId = "42")) {
            onReason(Reason.SPAM)
            onSend()
            onConfirmReport(checkNotNull(model.value.report))
            assertThat(model.value.feedback).isEqualTo(Feedback.SENT)
            assertThat(model.value.needsRelationship).isTrue()
            assertThat(model.value.report).isNull()
            everySuspend { api.getSafetyRelationship(id) } returns flags
            onRetry()
            onRetry()
            onSend()
            assertThat(model.value.relationship).isEqualTo(flags)
            assertThat(model.value.needsRelationship).isFalse()
            assertThat(model.value.feedback).isEqualTo(Feedback.SENT)
        }
        verifySuspend(exactly(1)) { api.reportAccount(any()) }
    }

    @Test
    fun unconfirmedChangesDoNotSignalSuccessOrNotifySocial() = runTest {
        everySuspend { api.setAccountBlocked(id, true) } returns flags
        everySuspend { api.muteAccount(id, true) } returns flags.copy(muting = true)
        everySuspend { api.muteAccount(id, false) } returns flags.copy(muting = true, mutingNotifications = true)
        everySuspend { api.unmuteAccount(id) } returns flags.copy(muting = true)
        everySuspend { api.setAccountBlocked(id, false) } returns flags.copy(blocking = true)
        listOf(Action.BLOCK, Action.MUTE_WITH_NOTIFICATIONS, Action.MUTE, Action.UNMUTE, Action.UNBLOCK).forEach {
            val before = flags.copy(muting = it == Action.UNMUTE, blocking = it == Action.UNBLOCK)
            everySuspend { api.getSafetyRelationship(id) } returns before
            val safety = create(own = false)
            safety.onAction(it)
            safety.model.value.confirmation?.let(safety::onConfirm)
            assertThat(safety.model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            assertThat(safety.model.value.relationship).isEqualTo(before)
            safety.onRetry()
            assertThat(safety.model.value.uncertain).isNull()
            assertThat(safety.model.value.feedback).isNull()
        }
        assertThat(blocked.isEmpty()).isTrue()
        assertThat(changes).isEqualTo(0)
    }

    @Test
    fun cancelledAndSupersededPromptsCannotWriteEvenWhenTargetsMatch() = runTest {
        with(component) {
            onAction(Action.BLOCK)
            val first = checkNotNull(model.value.confirmation)
            assertThat(first.target).isEqualTo("@${account.acct}")
            onCancel(first)
            onAction(Action.BLOCK)
            val second = checkNotNull(model.value.confirmation)
            onConfirm(first)
            onCancel(first)
            assertThat(model.value.confirmation === second).isTrue()
            onCancel(second)
            onAction(Action.BLOCK_DOMAIN)
            val host = checkNotNull(model.value.confirmation)
            assertThat(host.target).isEqualTo("social.example.org")
            onCancel(host)
            onConfirm(host)
        }
        verifySuspend(exactly(0)) { api.setAccountBlocked(any(), any()) }
        verifySuspend(exactly(0)) { api.setDomainBlocked(any(), any()) }
    }

    @Test
    fun lostMuteReceiptRemainsLockedUntilVerifiedAndOnlyNotifiesOnce() = runTest {
        everySuspend { api.muteAccount(id, true) } throws IllegalStateException("lost")
        with(component) {
            onAction(Action.MUTE_WITH_NOTIFICATIONS)
            everySuspend { api.getSafetyRelationship(id) } returns flags.copy(id = "wrong")
            onRetry()
            onAction(Action.MUTE_WITH_NOTIFICATIONS)
            assertThat(model.value.uncertain?.action).isEqualTo(Action.MUTE_WITH_NOTIFICATIONS)
            assertThat(changes).isEqualTo(0)
            everySuspend { api.getSafetyRelationship(id) } returns flags.copy(muting = true, mutingNotifications = true)
            onRetry()
            onRetry()
            onAction(Action.MUTE_WITH_NOTIFICATIONS)
            assertThat(model.value.feedback).isEqualTo(Feedback.SAVED)
            assertThat(changes).isEqualTo(1)
        }
        verifySuspend(exactly(1)) { api.muteAccount(id, true) }
    }

    @Test
    fun lostListReceiptRequiresCompleteReadAndNeverRemovesAnotherRow() = runTest {
        val other = account.copy(id = "008")
        everySuspend { api.getMutes(null) } returns AccountPage(listOf(other, account), null)
        everySuspend { api.unmuteAccount(id) } throws IllegalStateException("lost")
        with(create(own = true)) {
            val entry = model.value.entries.last()
            onUndo(entry)
            onConfirm(checkNotNull(model.value.confirmation))
            everySuspend { api.getMutes(null) } returns AccountPage(listOf(other), "next")
            everySuspend { api.getMutes("next") } returns AccountPage(emptyList(), "next")
            onRetry()
            onSection(Section.BLOCKED)
            onUndo(entry)
            assertThat(model.value.section).isEqualTo(Section.MUTED)
            assertThat(model.value.uncertain?.entry).isEqualTo(entry)
            assertThat(model.value.entries.size).isEqualTo(2)
            everySuspend { api.getMutes("next") } returns AccountPage(emptyList(), null)
            onRetry()
            assertThat(model.value.entries.single().id).isEqualTo(other.id)
            assertThat(changes).isEqualTo(1)
        }
        verifySuspend(exactly(1)) { api.unmuteAccount(id) }
    }

    @Test
    fun uncertainUnblockNeedsAnUnambiguousCompleteList() = runTest {
        val other = account.copy(id = "another")
        everySuspend { api.getMutes(null) } returns AccountPage(emptyList(), null)
        everySuspend { api.getBlocks(null) } returns AccountPage(listOf(account), null)
        everySuspend { api.setAccountBlocked(id, false) } throws IllegalStateException("lost")
        with(create(own = true)) {
            onSection(Section.BLOCKED)
            val entry = model.value.entries.single()
            onUndo(entry)
            onConfirm(checkNotNull(model.value.confirmation))
            everySuspend { api.getBlocks("next") } returns AccountPage(listOf(other), null)
            for (cursor in listOf("", " ", "next")) {
                everySuspend { api.getBlocks(null) } returns AccountPage(listOf(other), cursor)
                onRetry()
                assertThat(model.value.uncertain?.entry).isEqualTo(entry)
                assertThat(model.value.entries.single()).isEqualTo(entry)
                assertThat(changes).isEqualTo(0)
            }
        }
        verifySuspend(exactly(1)) { api.setAccountBlocked(id, false) }
    }

    @Test
    fun oldPromptExpiresAcrossSessionRoundTrip() = runTest {
        val revisions = MutableStateFlow(0L)
        val safety = ModerationComponentDefault(
            DefaultComponentContext(lifecycle), api, id, account.acct, testDispatchers.main,
            session = PostRequest(id, "https://api.example", "fixture") { revisions.value == 0L },
            revisions = revisions, onChanged = { changes++ },
        )
        safety.onAction(Action.BLOCK)
        val source = safety.model.value
        revisions.value = 1
        revisions.value = 2
        safety.onConfirm(checkNotNull(source.confirmation))
        safety.onRetry()
        assertThat(safety.accepts(source)).isFalse()
        assertThat(safety.model.value.expiredSession).isTrue()
        assertThat(safety.model.value.handle).isNull()
        verifySuspend(exactly(0)) { api.setAccountBlocked(any(), any()) }
    }
}

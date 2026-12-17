package com.sedsoftware.tackle.profile.safety.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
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
            assertThat(model.value.relationship).isEqualTo(flags)
            onAction(Action.BLOCK)
            assertThat(model.value.relationship?.blocking).isEqualTo(true)
            onAction(Action.UNBLOCK)
            onAction(Action.BLOCK_DOMAIN)
            assertThat(model.value.relationship?.domainBlocking).isEqualTo(true)
            onAction(Action.UNBLOCK_DOMAIN)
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
            assertThat(model.value.entries.single().id).isEqualTo("2")
            onSection(Section.BLOCKED)
            onUndo(model.value.entries.single())
            assertThat(model.value.entries.isEmpty()).isTrue()
            onSection(Section.DOMAINS)
            everySuspend { api.setDomainBlocked("example.org", false) } throws error
            onUndo(model.value.entries.single())
            assertThat(model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            everySuspend { api.setDomainBlocked("example.org", false) } returns Unit
            onUndo(model.value.entries.single())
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
            val draft = model.value.report
            onSend()
            assertThat(model.value.feedback).isEqualTo(Feedback.SEND_FAILED)
            assertThat(model.value.report).isEqualTo(draft)
            onRetry()
            assertThat(errors).isEqualTo(listOf(error))
            everySuspend { api.reportAccount(expected) } returns Unit
            onSend()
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
            assertThat(model.value.report).isNull()
            onOpenReport()
            assertThat(model.value.report?.valid).isEqualTo(false)
            onReason(Reason.VIOLATION)
            onRule("rule")
            onReason(Reason.SPAM)
            onSend()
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
        }
        verifySuspend(exactly(1)) { api.reportAccount(AccountReport(id, "spam", "", emptyList(), listOf("42"))) }
        with(create(own = false, initialPostId = post.id)) {
            onCloseReport()
            assertThat(model.value.report).isNull()
            assertThat(model.value.relationship).isEqualTo(flags)
        }
    }

    @Test
    fun sentReportKeepsConfirmationWhileRetryingOnlyTheRelationship() = runTest {
        everySuspend { api.reportAccount(any()) } returns Unit
        everySuspend { api.getSafetyRelationship(id) } throws IllegalStateException("Offline")
        with(create(own = false, initialPostId = "42")) {
            onReason(Reason.SPAM)
            onSend()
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
            component.onAction(it)
            assertThat(component.model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            assertThat(component.model.value.relationship).isEqualTo(flags)
        }
        assertThat(blocked.isEmpty()).isTrue()
        assertThat(changes).isEqualTo(0)
    }
}

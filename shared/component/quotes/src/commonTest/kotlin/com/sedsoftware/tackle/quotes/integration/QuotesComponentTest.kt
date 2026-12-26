package com.sedsoftware.tackle.quotes.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.quotes.QuotesComponent
import com.sedsoftware.tackle.quotes.QuotesGateway
import com.sedsoftware.tackle.quotes.domain.QuotesSession
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class QuotesComponentTest : ComponentTest<QuotesComponent>() {
    private val original = QuotesFixtures.status.copy(quotesCount = 2, quoteApproval = QuoteApproval(listOf("public")))
    private var first = original.copy(id = "first", quote = StatusQuote(QuoteState.ACCEPTED, original))
    private val second = first.copy(id = "second")
    private val pending = CompletableDeferred<Status>()
    private val revoked = CompletableDeferred<Status>()
    private val back = BackDispatcher()
    private var policyRequest: CompletableDeferred<Unit>? = null
    private val loads = mutableListOf<String?>()
    private val writes = mutableListOf<String>()
    private val errors = mutableListOf<Throwable>()
    private val updated = mutableListOf<Status>()
    private val opened = mutableListOf<String>()
    private var closed = false
    private var fail = false
    private val model get() = component.model.value

    private var current = true
    private val session = QuotesSession { current }
    private var latest: Status? = null
    private var owner: Status? = null
    private var readCount = 0
    private var readError: Throwable? = null
    private var checking: CompletableDeferred<Unit>? = null
    private var page: CompletableDeferred<Unit>? = null

    private val gateway = object : QuotesGateway {
        override suspend fun getStatus(id: String): Status {
            readCount++
            if (id == original.id) {
                readError?.let { throw it }
                return owner ?: pending.await()
            }
            checking?.await()
            return latest ?: listOf(first, second).single { it.id == id }
        }

        override suspend fun getQuotes(id: String, maxId: String?): StatusPage {
            if (maxId != null) page?.await()
            loads.add(maxId)
            check(!fail && id == original.id)
            return StatusPage(if (maxId == null) listOf(first) else listOf(first, second), "cursor")
        }

        override suspend fun revokeQuote(id: String, quotingStatusId: String): Status {
            writes.add(quotingStatusId)
            check(id == original.id)
            if (fail) throw TackleException.RemoteServerException(null, 403, null)
            return revoked.await()
        }

        override suspend fun updateQuotePolicy(id: String, policy: String): Status {
            writes.add(policy)
            check(!fail && id == original.id)
            policyRequest?.await()
            val approval = QuoteApproval(if (policy == "nobody") emptyList() else listOf(policy))
            return original.copy(quoteApproval = approval)
        }
    }

    override fun createComponent(): QuotesComponent = QuotesComponentDefault(
        componentContext = DefaultComponentContext(lifecycle, backHandler = back),
        dispatchers = testDispatchers,
        statusId = original.id,
        ownId = original.account.id,
        session = session,
        gateway = gateway,
        openThread = { opened.add(it) },
        close = { closed = true },
        onError = { errors.add(it) },
        onUpdated = { updated.add(it) },
    )

    @BeforeTest
    fun before() = setUp()

    @AfterTest
    fun after() = tearDown()

    @Test
    fun quotingTextOnlyUsesActiveThreadWarnings() {
        val warning = Filter("1", "Sports", listOf(FilterContext.THREAD), null, FilterAction.WARN, emptyList(), emptyList())
        fun warns(filter: Filter): Boolean =
            model.warnsAboutText(first.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList()))))

        assertThat(warns(warning)).isTrue()
        assertThat(warns(warning.copy(filterAction = FilterAction.UNKNOWN))).isTrue()
        assertThat(warns(warning.copy(filterAction = FilterAction.BLUR))).isFalse()
        assertThat(warns(warning.copy(context = listOf(FilterContext.HOME)))).isFalse()
        assertThat(warns(warning.copy(expiresAt = kotlinx.datetime.Instant.DISTANT_PAST))).isFalse()
    }

    @Test
    fun hiddenQuoteCannotOpenThreadButNextPageIsAvailable() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.THREAD), null, FilterAction.HIDE, emptyList(), emptyList())
        first = first.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        pending.complete(original)
        component.onStatusClick(first.id)
        assertThat(opened.isEmpty()).isTrue()
        assertThat(model.statuses.isEmpty()).isTrue()
        component.onLoadMore()
        assertThat(model.statuses).isEqualTo(listOf(second))
    }

    @Test
    fun retryLoadsSamePageAndStopsOnRepeatedCursor() = runTest {
        assertThat(model.loading).isTrue()
        fail = true
        pending.complete(original)
        assertThat(model.failed).isTrue()
        fail = false
        component.onRetry()
        assertThat(model.hasMore).isTrue()
        fail = true
        component.onLoadMore()
        component.onLoadMore()
        assertThat(model.failed).isTrue()
        assertThat(model.statuses).isEqualTo(listOf(first))
        fail = false
        component.onRetry()
        component.onLoadMore()
        assertThat(model.statuses).isEqualTo(listOf(first, second))
        assertThat(model.hasMore).isFalse()
        assertThat(loads).isEqualTo(listOf(null, null, "cursor", "cursor"))
        assertThat(errors.size).isEqualTo(2)
    }

    @Test
    fun blockedAuthorCannotReturnOnLatePageOrReload() = runTest {
        pending.complete(original)
        page = CompletableDeferred()
        component.onLoadMore()
        session.block(first.account.id)
        assertThat(model.statuses.isEmpty()).isTrue()
        component.refreshAfterSafetyChange()
        page?.complete(Unit)
        component.onStatusClick(first.id)
        assertThat(opened.isEmpty()).isTrue()
        assertThat(model.statuses.isEmpty()).isTrue()
    }

    @Test
    fun readerCanOnlyOpenKnownRows() = runTest {
        pending.complete(original.copy(account = original.account.copy(id = "other")))
        assertThat(model.isOwn).isFalse()
        component.onRevoke(first.id)
        component.onConfirmRevoke(QuotesComponent.Confirmation(first.id))
        component.onPolicyChange("followers")
        assertThat(writes.isEmpty()).isTrue()
        component.onStatusClick("unknown")
        component.onStatusClick(first.id)
        assertThat(opened).isEqualTo(listOf(first.id))
        component.onBack()
        assertThat(closed).isTrue()
    }

    @Test
    fun revokeRequiresConfirmationAndWillNotRestoreRemovedRowFromNextPage() = runTest {
        pending.complete(original)
        component.onRevoke("unknown")
        assertThat(model.confirmation).isNull()
        component.onRevoke(first.id)
        val cancelled = checkNotNull(model.confirmation)
        component.onBack()
        component.onRevoke(first.id)
        val prompt = checkNotNull(model.confirmation)
        component.onConfirmRevoke(cancelled)
        component.onDismissRevoke(cancelled)
        assertThat(writes.isEmpty()).isTrue()
        fail = true
        component.onConfirmRevoke(prompt)
        assertThat(model.statuses).isEqualTo(listOf(first))
        val retry = model.revokeFailures.getValue(first.id)
        assertThat(retry.uncertain).isFalse()
        fail = false
        page = CompletableDeferred()
        component.onLoadMore()
        repeat(2) { component.onRetryRevoke(retry) }
        assertThat(model.saving).isTrue()
        assertThat(model.statuses).isEqualTo(listOf(first))
        val result = first.copy(quote = StatusQuote(QuoteState.REVOKED))
        owner = original.copy(quotesCount = 1)
        revoked.complete(result)
        assertThat(model.statuses.isEmpty()).isTrue()
        assertThat(updated).isEqualTo(listOf(result, checkNotNull(owner)))
        assertThat(writes).isEqualTo(listOf(first.id, first.id))
        page?.complete(Unit)
        assertThat(model.statuses).isEqualTo(listOf(second))
    }

    @Test
    fun privateOwnerSharesPendingWorkAndTombstoneAcrossScreens() = runTest {
        pending.complete(original.copy(visibility = StatusVisibility.PRIVATE))
        val copy = QuotesComponentDefault(
            DefaultComponentContext(lifecycle), testDispatchers, original.id, original.account.id,
            gateway, {}, {}, {}, {}, session,
        )
        copy.onRevoke(first.id)
        val other = checkNotNull(copy.model.value.confirmation)
        component.onRevoke(first.id)
        val prompt = checkNotNull(model.confirmation)
        repeat(2) { component.onConfirmRevoke(prompt) }
        copy.onConfirmRevoke(other)
        assertThat(copy.model.value.busyIds).isEqualTo(setOf(first.id))
        assertThat(writes).isEqualTo(listOf(first.id))
        revoked.complete(first.copy(quote = StatusQuote(QuoteState.REVOKED)))
        copy.onLoadMore()
        assertThat(copy.model.value.statuses).isEqualTo(listOf(second))
    }

    @Test
    fun lostResponseOnlyReadsUntilServerConfirmsRevocation() = runTest {
        pending.complete(original)
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        revoked.completeExceptionally(IllegalStateException("lost"))
        val retry = model.revokeFailures.getValue(first.id)
        assertThat(retry.uncertain).isTrue()
        readError = IllegalStateException("still offline")
        val start = readCount
        repeat(2) {
            val failure = model.revokeFailures.getValue(first.id)
            assertThat(failure.uncertain).isTrue()
            component.onRetryRevoke(failure)
        }
        assertThat(readCount).isEqualTo(start + 2)
        readError = null
        latest = first.copy(quote = StatusQuote(QuoteState.REVOKED))
        component.onRetryRevoke(model.revokeFailures.getValue(first.id))
        assertThat(readCount).isEqualTo(start + 4)
        assertThat(writes).isEqualTo(listOf(first.id))
        assertThat(model.statuses.isEmpty()).isTrue()
    }

    @Test
    fun stillAcceptedAfterTimeoutRequiresAnotherExplicitAction() = runTest {
        pending.complete(original)
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        revoked.completeExceptionally(IllegalStateException("timeout"))
        val check = model.revokeFailures.getValue(first.id)
        repeat(2) { component.onRetryRevoke(check) }
        assertThat(writes).isEqualTo(listOf(first.id))
        assertThat(model.revokeFailures.getValue(first.id).uncertain).isFalse()
    }

    @Test
    fun staleSelectionAndChangedRightsNeverWrite() = runTest {
        pending.complete(original)
        component.onLoadMore()
        component.onRevoke(first.id)
        val old = checkNotNull(model.confirmation)
        component.onDismissRevoke(old)
        component.onRevoke(second.id)
        component.onConfirmRevoke(old)
        latest = second.copy(account = second.account.copy(acct = "changed"))
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        assertThat(model.revokeFailures.isEmpty()).isTrue()
        assertThat(model.canRevoke(second)).isFalse()
        latest = first.copy(quote = StatusQuote(QuoteState.ACCEPTED, second))
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        assertThat(model.canRevoke(first)).isFalse()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun lostOwnershipClearsBothPermissions() = runTest {
        pending.complete(original)
        component.onRevoke(first.id)
        owner = original.copy(account = original.account.copy(id = "other"))
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        assertThat(model.isOwn).isFalse()
        assertThat(model.canChangePolicy).isFalse()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun updatedRestrictionsApplyToEarlierRowsWithoutMovingThem() = runTest {
        pending.complete(original)
        val warn = Filter("1", "Words", listOf(FilterContext.THREAD), null, FilterAction.WARN, emptyList(), emptyList())
        first = first.copy(filtered = listOf(FilterResult(warn, emptyList(), emptyList())))
        component.onLoadMore()
        assertThat(model.warnsAboutText(model.statuses.first())).isTrue()
        assertThat(model.statuses.map { it.id }).isEqualTo(listOf(first.id, second.id))
        latest = second.copy(spoilerText = "Heading")
        fail = true
        component.onRevoke(second.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        assertThat(model.statuses.last().spoilerText).isEqualTo("Heading")
        latest = second.copy(filtered = listOf(FilterResult(warn.copy(filterAction = FilterAction.HIDE), emptyList(), emptyList())))
        component.onRetryRevoke(model.revokeFailures.getValue(second.id))
        assertThat(model.statuses.map { it.id }).isEqualTo(listOf(first.id))
        assertThat(writes).isEqualTo(listOf(second.id))
    }

    @Test
    fun expiredSessionOnCounterRefreshDoesNotOfferAnotherWrite() = runTest {
        pending.complete(original)
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        val expired = TackleException.RemoteServerException(null, 401, null)
        readError = expired
        revoked.complete(first.copy(quote = StatusQuote(QuoteState.REVOKED)))
        assertThat(errors.single()).isEqualTo(expired)
        assertThat(updated.last().quotesCount).isEqualTo(1)
        assertThat(model.statuses.isEmpty()).isTrue()
        assertThat(model.revokeFailures.isEmpty()).isTrue()
    }

    @Test
    fun deletedDuringVerificationCannotBeRevokedOrRestoredByPagination() = runTest {
        pending.complete(original)
        checking = CompletableDeferred()
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        session.removed(first.id)
        checking?.complete(Unit)
        component.onLoadMore()
        assertThat(writes.isEmpty()).isTrue()
        assertThat(model.statuses).isEqualTo(listOf(second))
    }

    @Test
    fun disposedDuringVerificationDoesNotSend() = runTest {
        pending.complete(original)
        checking = CompletableDeferred()
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        lifecycle.destroy()
        checking?.complete(Unit)
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun accountChangeDuringVerificationDoesNotSend() = runTest {
        pending.complete(original)
        checking = CompletableDeferred()
        component.onRevoke(first.id)
        val prompt = checkNotNull(model.confirmation)
        component.onConfirmRevoke(prompt)
        current = false
        checking?.complete(Unit)
        session.close()
        current = true
        component.onConfirmRevoke(prompt)
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun policyChangesOnlyAfterSuccessfulUpdate() = runTest {
        pending.complete(original)
        component.onPolicyChange("invalid")
        component.onPolicyChange("public")
        fail = true
        component.onPolicyChange("followers")
        assertThat(model.policy).isEqualTo("public")
        assertThat(model.saving).isFalse()
        assertThat(updated.isEmpty()).isTrue()
        fail = false
        component.onPolicyChange("followers")
        assertThat(model.policy).isEqualTo("followers")
        component.onPolicyChange("nobody")
        assertThat(model.policy).isEqualTo("nobody")
        assertThat(writes).isEqualTo(listOf("followers", "followers", "nobody"))
        assertThat(updated.size).isEqualTo(2)
    }

    @Test
    fun systemBackDismissesConfirmationAndWaitsForRevoke() = runTest {
        pending.complete(original)
        component.onRevoke(first.id)
        assertThat(back.back()).isTrue()
        assertThat(model.confirmation).isNull()
        assertThat(closed).isFalse()
        component.onRevoke(first.id)
        component.onConfirmRevoke(checkNotNull(model.confirmation))
        assertThat(back.back()).isTrue()
        assertThat(model.busyIds).isEqualTo(setOf(first.id))
        assertThat(closed).isFalse()
        revoked.complete(first.copy(quote = StatusQuote(QuoteState.REVOKED)))
        assertThat(back.back()).isTrue()
        assertThat(closed).isTrue()
    }

    @Test
    fun systemBackWaitsForPolicySave() = runTest {
        pending.complete(original)
        val request = CompletableDeferred<Unit>()
        policyRequest = request
        component.onPolicyChange("followers")
        assertThat(back.back()).isTrue()
        assertThat(closed).isFalse()
        request.complete(Unit)
        assertThat(model.policy).isEqualTo("followers")
        assertThat(back.back()).isTrue()
        assertThat(closed).isTrue()
    }

    @Test
    fun privatePostCannotChangePolicy() = runTest {
        pending.complete(original.copy(visibility = StatusVisibility.PRIVATE, quoteApproval = QuoteApproval()))
        assertThat(model.isOwn).isTrue()
        assertThat(model.canChangePolicy).isFalse()
        component.onPolicyChange("public")
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun destroyedScreenDoesNotLoadFurtherData() = runTest {
        lifecycle.destroy()
        assertThat(back.back()).isFalse()
        pending.complete(original)
        assertThat(loads.isEmpty()).isTrue()
        assertThat(errors.isEmpty()).isTrue()
    }
}

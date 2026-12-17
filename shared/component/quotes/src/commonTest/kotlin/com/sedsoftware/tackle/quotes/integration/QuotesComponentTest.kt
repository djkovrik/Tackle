package com.sedsoftware.tackle.quotes.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.destroy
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
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class QuotesComponentTest : ComponentTest<QuotesComponent>() {
    private val original = QuotesFixtures.status.copy(quoteApproval = QuoteApproval(listOf("public")))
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

    private val gateway = object : QuotesGateway {
        override suspend fun getStatus(id: String): Status {
            check(id == original.id)
            return pending.await()
        }

        override suspend fun getQuotes(id: String, maxId: String?): StatusPage {
            loads.add(maxId)
            check(!fail && id == original.id)
            return StatusPage(if (maxId == null) listOf(first) else listOf(first, second), "cursor")
        }

        override suspend fun revokeQuote(id: String, quotingStatusId: String): Status {
            writes.add(quotingStatusId)
            check(!fail && id == original.id)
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
    fun readerCanOnlyOpenKnownRows() = runTest {
        pending.complete(original.copy(account = original.account.copy(id = "other")))
        assertThat(model.isOwn).isFalse()
        component.onRevoke(first.id)
        component.onConfirmRevoke()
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
        assertThat(model.revokingId).isNull()
        component.onRevoke(first.id)
        component.onBack()
        component.onConfirmRevoke()
        assertThat(writes.isEmpty()).isTrue()
        assertThat(closed).isFalse()
        component.onRevoke(first.id)
        fail = true
        component.onConfirmRevoke()
        assertThat(model.revokingId).isEqualTo(first.id)
        assertThat(model.statuses).isEqualTo(listOf(first))
        fail = false
        repeat(2) { component.onConfirmRevoke() }
        assertThat(model.saving).isTrue()
        component.onDismissRevoke()
        assertThat(model.revokingId).isEqualTo(first.id)
        val result = first.copy(quote = StatusQuote(QuoteState.REVOKED))
        revoked.complete(result)
        assertThat(model.revokingId).isNull()
        assertThat(model.statuses.isEmpty()).isTrue()
        assertThat(updated).isEqualTo(listOf(result))
        assertThat(writes).isEqualTo(listOf(first.id, first.id))
        component.onLoadMore()
        assertThat(model.statuses).isEqualTo(listOf(second))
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
        assertThat(model.revokingId).isNull()
        assertThat(closed).isFalse()
        component.onRevoke(first.id)
        component.onConfirmRevoke()
        assertThat(back.back()).isTrue()
        assertThat(model.revokingId).isEqualTo(first.id)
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

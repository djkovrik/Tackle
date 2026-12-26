package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test

class EndorsementsComponentTest : ComponentTest<ReactionsComponent>() {
    private val api = mock<AuthorizedApi>()
    private val errors = mutableListOf<Throwable>()
    private val first = ReplyFixtures.status.account
    private val other = first.copy(id = "007", acct = "alex@remote.example")
    private val failure = TackleException.RemoteServerException(null, 503, null)
    private var section = ProfileSection.ENDORSEMENTS
    private var pending: CompletableDeferred<Account>? = null
    private val cursors = mutableListOf<String?>()
    private var failNextPage = false

    override fun createComponent(): ReactionsComponent = ReactionsComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        reblogs = false,
        section = section,
        profiles = ProfileManager(object : AuthorizedApi by api {
            override suspend fun lookupAccount(acct: String): Account = pending?.await() ?: api.lookupAccount(acct)
        }),
        load = { cursor ->
            cursors.add(cursor)
            if (cursor != null && failNextPage) throw failure
            if (cursor == null) AccountPage(listOf(first), "009") else AccountPage(listOf(other), null)
        },
        openAccount = {},
        close = {},
        onError = { errors.add(it) },
    )

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun localLookupOnLegacyServerRequiresExactAccount() = runTest {
        val local = other.copy(id = "008", acct = "Alex")
        val request = SearchRequestBundle(query = "alex", type = "accounts", resolve = false)
        everySuspend { api.lookupAccount("alex") } throws TackleException.RemoteServerException(null, 404, null)
        everySuspend { api.search(request) } returns Search(listOf(other), emptyList(), emptyList())
        setUp()
        component.onAdd("@alex")
        assertThat(component.model.value.changeFailed).isEqualTo(true)
        verifySuspend(exactly(0)) { api.setEndorsed(any(), any()) }
        everySuspend { api.search(request) } returns Search(listOf(other, local), emptyList(), emptyList())
        everySuspend { api.setEndorsed(local.id, true) } returns Unit
        component.onRetryChange()
        assertThat(component.model.value.accounts).isEqualTo(listOf(local, first))
        verifySuspend(exactly(1)) { api.setEndorsed(local.id, true) }
    }

    @Test
    fun unauthorizedLookupDoesNotSearchOrWrite() = runTest {
        val denied = TackleException.RemoteServerException(null, 401, null)
        everySuspend { api.lookupAccount("alex") } throws denied
        setUp()
        component.onAdd("alex")
        assertThat(errors.single()).isEqualTo(denied)
        verifySuspend(exactly(0)) { api.search(any()) }
        verifySuspend(exactly(0)) { api.setEndorsed(any(), any()) }
    }

    @Test
    fun failedPaginationKeepsChangesAndCursor() = runTest {
        everySuspend { api.setEndorsed(first.id, false) } returns Unit
        setUp()
        failNextPage = true
        component.onLoadMore()
        component.onRemove(first.id)
        component.onConfirmRemove(first.id)
        assertThat(component.model.value.accounts).isEmpty()
        assertThat(component.model.value.failed).isEqualTo(true)
        failNextPage = false
        component.onRetry()
        assertThat(component.model.value.accounts).isEqualTo(listOf(other))
        assertThat(cursors).isEqualTo(listOf(null, "009", "009"))
    }

    @Test
    fun normalizedAddressEndorsesResolvedIdOnlyOnce() = runTest {
        everySuspend { api.lookupAccount(other.acct) } returns other
        everySuspend { api.setEndorsed(other.id, true) } returns Unit
        setUp()
        component.onAdd(" @ ")
        component.onAdd(" @${other.acct} ")
        assertThat(component.model.value.successCount).isEqualTo(1)
        component.onAdd(other.acct)
        assertThat(component.model.value.accounts).isEqualTo(listOf(other, first))
        assertThat(errors).isEmpty()
        verifySuspend(exactly(1)) { api.setEndorsed(other.id, true) }
    }

    @Test
    fun oldDraftAndRemovalCommandsCannotTargetAReopenedInteraction() = runTest {
        setUp()
        component.onOpenAdd()
        val old = component.model.value
        component.onEditDraft("a", old)
        component.onEditDraft("alex", old)
        assertThat(component.model.value.draft).isEqualTo("alex")
        component.onCancelAdd()
        component.onOpenAdd()
        component.onEditDraft("new")
        component.onEditDraft("stale", old)
        component.onCancelAdd(old)
        assertThat(component.model.value.draft).isEqualTo("new")
        component.onCancelAdd()
        component.onLoadMore()
        component.onRemove(first.id)
        val earlier = component.model.value
        component.onCancelRemove()
        component.onRemove(other.id)
        component.onCancelRemove(earlier)
        assertThat(component.model.value.removalId).isEqualTo(other.id)
        verifySuspend(exactly(0)) { api.setEndorsed(any(), any()) }
    }

    @Test
    fun retryRemovalKeepsPageLoadedAfterFailure() = runTest {
        everySuspend { api.setEndorsed(first.id, false) } throws failure
        setUp()
        component.onRemove("unknown")
        component.onRemove(first.id)
        val old = component.model.value
        component.onCancelRemove()
        component.onRemove(first.id)
        component.onConfirmRemove(first.id, old)
        component.onConfirmRemove(other.id)
        verifySuspend(exactly(0)) { api.setEndorsed(any(), any()) }
        component.onConfirmRemove(first.id)
        assertThat(errors.single()).isEqualTo(failure)
        assertThat(component.model.value.changeFailed).isEqualTo(true)
        component.onLoadMore()
        assertThat(component.model.value.accounts).isEqualTo(listOf(first, other))
        everySuspend { api.setEndorsed(first.id, false) } returns Unit
        component.onRetryChange()
        verifySuspend(exactly(1)) { api.setEndorsed(first.id, false) }
        component.onRetryChange()
        assertThat(component.model.value.accounts).isEqualTo(listOf(other))
        assertThat(component.model.value.changeFailed).isEqualTo(false)
        assertThat(component.model.value.hasMore).isEqualTo(false)
        // The verification before the explicit retry consumed the first invocation.
        verifySuspend(exactly(1)) { api.setEndorsed(first.id, false) }
    }

    @Test
    fun lostAddReceiptUsesResolvedIdAcrossPagesAndDoesNotResolveAgain() = runTest {
        everySuspend { api.lookupAccount(other.acct) } returns other
        everySuspend { api.setEndorsed(other.id, true) } throws failure
        setUp()
        component.onAdd(other.acct)
        failNextPage = true
        component.onRetryChange()
        assertThat(component.model.value.checking).isEqualTo(true)
        assertThat(component.model.value.accounts).isEqualTo(listOf(first))
        failNextPage = false
        component.onRetryChange()
        assertThat(component.model.value.accounts).isEqualTo(listOf(other, first))
        assertThat(cursors).isEqualTo(listOf(null, null, "009", null, "009"))
        verifySuspend(exactly(1)) { api.lookupAccount(any()) }
        verifySuspend(exactly(1)) { api.setEndorsed(any(), any()) }
    }

    @Test
    fun pendingLookupBlocksOtherChangesAndPagination() = runTest {
        pending = CompletableDeferred()
        everySuspend { api.setEndorsed(other.id, true) } returns Unit
        setUp()
        repeat(2) { component.onAdd(other.acct) }
        component.onRemove(first.id)
        component.onLoadMore()
        assertThat(component.model.value.busy).isEqualTo(true)
        assertThat(cursors.size).isEqualTo(1)
        pending?.complete(other)
        assertThat(component.model.value.busy).isEqualTo(false)
        assertThat(component.model.value.accounts).isEqualTo(listOf(other, first))
        verifySuspend(exactly(1)) { api.setEndorsed(any(), any()) }
    }

    @Test
    fun followersCannotChangeEndorsements() = runTest {
        section = ProfileSection.FOLLOWERS
        setUp()
        component.onAdd(other.acct)
        component.onRemove(first.id)
        component.onRetryChange()
        verifySuspend(exactly(0)) { api.lookupAccount(any()) }
        verifySuspend(exactly(0)) { api.setEndorsed(any(), any()) }
        assertThat(component.model.value.accounts).isEqualTo(listOf(first))
        assertThat(errors).isEmpty()
    }
}

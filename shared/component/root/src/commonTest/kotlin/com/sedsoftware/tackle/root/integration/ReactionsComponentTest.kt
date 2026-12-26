package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.mock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test

class ReactionsComponentTest : ComponentTest<ReactionsComponent>() {
    private val first = ReplyFixtures.status.account.copy(id = "a")
    private val second = first.copy(id = "b")
    private val requests = mutableListOf<String?>()
    private val profiles = mutableListOf<String>()
    private val failures = mutableListOf<Throwable>()
    private var page = CompletableDeferred<AccountPage>()

    override fun createComponent(): ReactionsComponent = ReactionsComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        reblogs = false,
        section = ProfileSection.FOLLOWERS,
        profiles = ProfileManager(mock<AuthorizedApi>()),
        load = { cursor ->
            requests.add(cursor)
            if (cursor == null) AccountPage(listOf(first), "cursor") else page.await()
        },
        openAccount = { profiles.add(it) },
        close = {},
        onError = { failures.add(it) },
    )

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun resumePublishesOnlyTheLatestVisitAndIgnoresStaleAcknowledgement() = runTest {
        setUp()
        component.onAccountClick("unknown", 0)
        component.onAccountClick(first.id, -17)
        lifecycle.pause()
        component.onAccountClick(first.id, 0)
        assertThat(component.model.value.returnRow).isNull()
        lifecycle.resume()
        val previous = requireNotNull(component.model.value.returnRow)
        assertThat(previous.id).isEqualTo(first.id)
        assertThat(previous.offsetPx).isEqualTo(-17)
        component.onRowRestored(previous)
        component.onAccountClick(first.id, -17)
        lifecycle.pause()
        lifecycle.resume()
        val current = requireNotNull(component.model.value.returnRow)
        component.onRowRestored(previous)
        assertThat(component.model.value.returnRow).isEqualTo(current)
        component.onRowRestored(current)
        lifecycle.pause()
        lifecycle.resume()
        assertThat(component.model.value.returnRow).isNull()
        assertThat(profiles).isEqualTo(listOf(first.id, first.id))
    }

    @Test
    fun failedPageRetriesSameCursorOnceAndKeepsThePendingReturn() = runTest {
        setUp()
        component.onLoadMore()
        component.onLoadMore()
        val error = IllegalStateException("offline")
        page.completeExceptionally(error)
        assertThat(failures.single() is IllegalStateException).isEqualTo(true)
        assertThat(failures.single().message).isEqualTo(error.message)
        assertThat(component.model.value.accounts).isEqualTo(listOf(first))
        assertThat(component.model.value.hasMore).isEqualTo(true)
        component.onLoadMore()
        page = CompletableDeferred()
        component.onRetry()
        component.onRetry()
        component.onAccountClick(first.id, 0)
        lifecycle.pause()
        lifecycle.resume()
        page.complete(AccountPage(listOf(first, second, second), "cursor"))
        component.onLoadMore()
        assertThat(component.model.value.returnRow?.id).isEqualTo(first.id)
        assertThat(component.model.value.accounts).isEqualTo(listOf(first, second))
        assertThat(component.model.value.hasMore).isEqualTo(false)
        assertThat(requests).isEqualTo(listOf(null, "cursor", "cursor"))
    }

    @Test
    fun blankIdentityAndStaleInputCannotBlockValidNavigation() = runTest {
        setUp()
        component.onLoadMore()
        page.complete(AccountPage(listOf(first.copy(id = " "), second), "later"))
        component.onAccountClick(" ", 0)
        lifecycle.pause()
        component.onAccountClick(first.id, 0)
        component.onLoadMore()
        lifecycle.resume()
        component.onAccountClick(second.id, 12)
        assertThat(profiles).isEqualTo(listOf(second.id))
        assertThat(requests).isEqualTo(listOf(null, "cursor"))
        assertThat(component.model.value.accounts).isEqualTo(listOf(first, second))
    }

    @Test
    fun destroyedListIgnoresLatePage() = runTest {
        setUp()
        component.onLoadMore()
        val before = component.model.value
        lifecycle.destroy()
        page.complete(AccountPage(listOf(second), null))
        assertThat(component.model.value).isEqualTo(before)
        assertThat(failures).isEmpty()
    }
}

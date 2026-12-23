package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isNull
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.FeaturedTagsComponent.Model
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

class FeaturedTagsComponentTest : ComponentTest<FeaturedTagsComponent>() {
    private val api = mock<AuthorizedApi>()
    private val errors = mutableListOf<Throwable>()
    private val books = FeaturedTag("003", "Books")
    private val music = FeaturedTag("004", "Music")
    private val failure = TackleException.RemoteServerException(null, 503, null)
    private var closed = false
    private var pending: CompletableDeferred<FeaturedTag>? = null

    override fun createComponent(): FeaturedTagsComponent = FeaturedTagsComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        api = object : AuthorizedApi by api {
            override suspend fun addFeaturedTag(name: String): FeaturedTag = pending?.await() ?: api.addFeaturedTag(name)
        },
        close = { closed = true },
        onError = { errors.add(it) },
    )

    @AfterTest
    fun close() {
        if (!closed) lifecycle.destroy()
        tearDown()
    }

    @Test
    fun listFailureSkipsSuggestionsAndRetryCanReturnEmpty() = runTest {
        everySuspend { api.getFeaturedTags() } throws failure
        setUp()
        assertThat(component.model.value).isEqualTo(Model(loading = false, failed = true))
        assertThat(errors.single()).isEqualTo(failure)
        everySuspend { api.getFeaturedTags() } returns emptyList()
        everySuspend { api.getFeaturedTagSuggestions() } returns emptyList()
        repeat(2) { component.onRetry() }
        assertThat(component.model.value).isEqualTo(Model(loading = false))
        verifySuspend(exactly(1)) { api.getFeaturedTagSuggestions() }
        component.onBack()
        assertThat(closed).isEqualTo(true)
        lifecycle.destroy()
    }

    @Test
    fun suggestionsCanRetryWithoutOverwritingChangesAndForwardUnauthorized() = runTest {
        val unauthorized = TackleException.RemoteServerException(null, 401, null)
        everySuspend { api.getFeaturedTags() } returns emptyList()
        everySuspend { api.getFeaturedTagSuggestions() } throws unauthorized
        everySuspend { api.addFeaturedTag("Books") } returns books
        setUp()
        assertThat(errors.single()).isEqualTo(unauthorized)
        assertThat(component.model.value).isEqualTo(Model(loading = false, suggestionsFailed = true))
        component.onAdd(" #Books ")
        everySuspend { api.getFeaturedTagSuggestions() } returns listOf("books", "#Music", "music", "")
        component.onRetry()
        val expected = Model(listOf(books), listOf("Music"), loading = false, successCount = 1)
        assertThat(component.model.value).isEqualTo(expected)
        verifySuspend(exactly(1)) { api.getFeaturedTags() }
    }

    @Test
    fun finalSigmaAndMedialSigmaShareAnUncertainWrite() = runTest {
        val tag = FeaturedTag("87", "ΟΣ")
        everySuspend { api.getFeaturedTags() } returns emptyList()
        everySuspend { api.getFeaturedTagSuggestions() } returns listOf("ΟΣ", "οσ")
        everySuspend { api.addFeaturedTag("ΟΣ") } throws failure
        setUp()
        assertThat(component.model.value.suggestions).isEqualTo(listOf("ΟΣ"))
        component.onOpenAdd()
        component.onEditDraft("ΟΣ")
        component.onAdd("ΟΣ")
        everySuspend { api.getFeaturedTags() } returns listOf(tag)
        component.onEditDraft("οσ")
        component.onAdd("οσ")
        assertThat(component.model.value.tags).isEqualTo(listOf(tag))
        verifySuspend(exactly(1)) { api.addFeaturedTag(any()) }
        verifySuspend(exactly(2)) { api.getFeaturedTags() }
    }

    @Test
    fun failedChangesPreserveTagsAndRetryOnlyOnce() = runTest {
        everySuspend { api.getFeaturedTags() } returns listOf(books)
        everySuspend { api.getFeaturedTagSuggestions() } returns listOf("Music", "books")
        everySuspend { api.addFeaturedTag("Music") } throws failure
        everySuspend { api.removeFeaturedTag(books.id) } throws failure
        setUp()
        listOf(" ", "#", "# Books", "two words", "##tag", "#BOOKS").forEach { component.onAdd(it) }
        component.onRemove("missing")
        verifySuspend(exactly(0)) { api.addFeaturedTag(any()) }
        verifySuspend(exactly(0)) { api.removeFeaturedTag(any()) }
        component.onSuggestion(component.model.value.suggestions.single())
        assertThat(component.model.value.failedAddition).isEqualTo("Music")
        assertThat(component.model.value.checking).isEqualTo(true)
        assertThat(component.model.value.tags).isEqualTo(listOf(books))
        everySuspend { api.addFeaturedTag("Music") } returns music
        repeat(2) { component.onRetryChange() }
        val added = Model(listOf(books, music), loading = false, successCount = 1)
        assertThat(component.model.value).isEqualTo(added)
        component.onRemove(books.id)
        val dialog = component.model.value
        component.onBack()
        component.onRemove(books.id)
        component.onConfirmRemove(books.id, dialog)
        component.onConfirmRemove(music.id)
        verifySuspend(exactly(0)) { api.removeFeaturedTag(any()) }
        component.onConfirmRemove(books.id)
        val failed = added.copy(changeFailed = true, removalId = books.id, checking = true, failureCount = 1)
        assertThat(component.model.value).isEqualTo(failed)
        everySuspend { api.removeFeaturedTag(books.id) } returns Unit
        everySuspend { api.getFeaturedTags() } returns listOf(books, music)
        val stale = component.model.value
        component.onRetryChange()
        component.onRetryChange(stale)
        verifySuspend(exactly(1)) { api.removeFeaturedTag(books.id) }
        assertThat(component.model.value.checking).isEqualTo(false)
        component.onRetryChange()
        assertThat(component.model.value).isEqualTo(Model(listOf(music), listOf("books"), loading = false, successCount = 2))
        assertThat(errors).isEqualTo(listOf(failure, failure))
        verifySuspend(exactly(2)) { api.addFeaturedTag("Music") }
        // The verification before the explicit retry consumed the first invocation.
        verifySuspend(exactly(1)) { api.removeFeaturedTag(books.id) }
    }

    @Test
    fun lostRemovalAndFailedManagementReadKeepExactTargetUntilConfirmedAbsent() = runTest {
        val tag = FeaturedTag("87", "Coffee")
        everySuspend { api.getFeaturedTags() } returns listOf(books, tag)
        everySuspend { api.getFeaturedTagSuggestions() } returns listOf("Coffee")
        everySuspend { api.removeFeaturedTag(tag.id) } throws failure
        setUp()
        component.onOpenAdd()
        component.onRemove(tag.id)
        component.onConfirmRemove(tag.id)
        everySuspend { api.getFeaturedTags() } throws TackleException.RemoteServerException(null, 404, null)
        component.onRetryChange()
        assertThat(component.model.value.tags).isEqualTo(listOf(books, tag))
        assertThat(component.model.value.removalId).isEqualTo(tag.id)
        everySuspend { api.getFeaturedTags() } returns listOf(books)
        component.onRetryChange()
        component.onRetryChange()
        assertThat(component.model.value.removalId).isNull()
        assertThat(component.model.value.adding).isEqualTo(true)
        assertThat(component.model.value.tags).isEqualTo(listOf(books))
        assertThat(component.model.value.suggestions).isEqualTo(listOf("Coffee"))
        verifySuspend(exactly(1)) { api.removeFeaturedTag(any()) }
        verifySuspend(exactly(3)) { api.getFeaturedTags() }
    }

    @Test
    fun pendingAddBlocksRemovalAndDestroyDiscardsLateResult() = runTest {
        everySuspend { api.getFeaturedTags() } returns listOf(books)
        everySuspend { api.getFeaturedTagSuggestions() } returns emptyList()
        pending = CompletableDeferred()
        setUp()
        component.onAdd("Music")
        component.onRemove(books.id)
        verifySuspend(exactly(0)) { api.removeFeaturedTag(any()) }
        val loading = Model(listOf(books), loading = false, busy = true)
        assertThat(component.model.value).isEqualTo(loading)
        component.onBack()
        lifecycle.destroy()
        pending?.complete(music)
        assertThat(component.model.value).isEqualTo(loading)
        assertThat(errors).isEmpty()
    }
}

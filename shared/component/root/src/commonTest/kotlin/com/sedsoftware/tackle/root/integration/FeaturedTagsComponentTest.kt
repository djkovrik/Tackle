package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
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
        assertThat(component.model.value).isEqualTo(Model(listOf(books), listOf("Music"), loading = false, successCount = 1))
        verifySuspend(exactly(1)) { api.getFeaturedTags() }
    }

    @Test
    fun failedChangesPreserveTagsAndRetryOnlyOnce() = runTest {
        everySuspend { api.getFeaturedTags() } returns listOf(books)
        everySuspend { api.getFeaturedTagSuggestions() } returns listOf("Music", "books")
        everySuspend { api.addFeaturedTag("Music") } throws failure
        everySuspend { api.removeFeaturedTag(books.id) } throws failure
        setUp()
        listOf(" ", "#", "two words", "##tag", "#BOOKS").forEach(component::onAdd)
        component.onRemove("missing")
        verifySuspend(exactly(0)) { api.addFeaturedTag(any()) }
        verifySuspend(exactly(0)) { api.removeFeaturedTag(any()) }
        component.onAdd(component.model.value.suggestions.single())
        assertThat(component.model.value).isEqualTo(Model(listOf(books), listOf("Music"), loading = false, changeFailed = true))
        everySuspend { api.addFeaturedTag("Music") } returns music
        repeat(2) { component.onRetryChange() }
        val added = Model(listOf(books, music), loading = false, successCount = 1)
        assertThat(component.model.value).isEqualTo(added)
        component.onRemove(books.id)
        assertThat(component.model.value).isEqualTo(added.copy(changeFailed = true))
        everySuspend { api.removeFeaturedTag(books.id) } returns Unit
        repeat(2) { component.onRetryChange() }
        assertThat(component.model.value).isEqualTo(Model(listOf(music), listOf("books"), loading = false, successCount = 2))
        assertThat(errors).isEqualTo(listOf(failure, failure))
        verifySuspend(exactly(2)) { api.addFeaturedTag("Music") }
        verifySuspend(exactly(2)) { api.removeFeaturedTag(books.id) }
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

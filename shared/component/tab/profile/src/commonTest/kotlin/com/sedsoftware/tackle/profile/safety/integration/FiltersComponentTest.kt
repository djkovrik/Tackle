package com.sedsoftware.tackle.profile.safety.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.SafetyFiltersApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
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
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.Test

class FiltersComponentTest : ComponentTest<FiltersComponent>() {
    private val api = mock<SafetyFiltersApi>()
    private val errors = mutableListOf<Throwable>()
    private val failure = TackleException.RemoteServerException(null, 503, null)
    private val keyword = FilterKeyword("2", "books", true)
    private val post = FilterStatus("3", "721")
    private val filter = Filter(
        id = "1",
        title = "Spoilers",
        context = listOf(FilterContext.HOME),
        expiresAt = Instant.parse("2030-01-01T00:00:00Z"),
        filterAction = FilterAction.WARN,
        keywords = listOf(keyword),
        statuses = listOf(post),
    )
    private var version: Int? = null
    private var changes = 0
    private var pending: CompletableDeferred<Filter>? = null
    private val model get() = component.model.value

    override fun createComponent(): FiltersComponent = FiltersComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        api = object : SafetyFiltersApi by api {
            override suspend fun createFilter(update: FilterUpdate): Filter = pending?.await() ?: api.createFilter(update)
        },
        apiVersion = { version },
        dispatcher = testDispatchers.main,
        onError = { errors.add(it) },
        onChanged = { changes++ },
    )

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    private fun open() {
        everySuspend { api.getFilters() } returns listOf(filter.copy(keywords = emptyList()))
        everySuspend { api.getFilter("1") } returns filter
        setUp()
        component.onOpen("1")
        assertThat(model.selected).isEqualTo(filter)
    }

    @Test
    fun retriesListAndForwardsOnlyAuthenticationErrors() = runTest {
        everySuspend { api.getFilters() } throws failure
        setUp()
        assertThat(model.failed).isEqualTo(true)
        val unauthorized = TackleException.RemoteServerException(null, 401, null)
        everySuspend { api.getFilters() } throws unauthorized
        component.onReload()
        assertThat(errors).isEqualTo(listOf<Throwable>(unauthorized))
        everySuspend { api.getFilters() } returns listOf(filter)
        component.onReload()
        assertThat(model.filters).isEqualTo(listOf(filter))
        assertThat(model.failed).isEqualTo(false)
        assertThat(changes).isEqualTo(0)
    }

    @Test
    fun unexpectedDetailIdCannotReplaceAnotherCatalogEntry() = runTest {
        val other = filter.copy(id = "01")
        everySuspend { api.getFilters() } returns listOf(other, filter)
        everySuspend { api.getFilter("01") } returns filter
        setUp()
        component.onOpen("01")
        assertThat(model.failedOpenId).isEqualTo("01")
        assertThat(model.selected).isEqualTo(null)
        assertThat(model.filters).isEqualTo(listOf(other, filter))
        everySuspend { api.getFilter("01") } returns other
        component.onOpen("01")
        assertThat(model.selected).isEqualTo(other)
        assertThat(model.failedOpenId).isEqualTo(null)
        verifySuspend(exactly(1)) { api.getFilters() }
        verifySuspend(exactly(2)) { api.getFilter("01") }
        assertThat(changes).isEqualTo(0)
    }

    @Test
    fun createsBlurFilterOnApiFiveAndRetainsFailedDraftForRetry() = runTest {
        version = 5
        val contexts = listOf(FilterContext.PUBLIC, FilterContext.THREAD)
        val draft = Draft.Group(" Books ", contexts, FilterAction.BLUR, Expiry.DAY)
        val update = FilterUpdate("Books", contexts, FilterAction.BLUR, 86400)
        val saved = filter.copy(title = "Books", context = contexts, filterAction = FilterAction.BLUR)
        everySuspend { api.getFilters() } returns emptyList()
        everySuspend { api.createFilter(update) } throws failure
        setUp()
        component.onEdit(draft)
        component.onSave()
        assertThat(model.failed).isEqualTo(true)
        assertThat(model.draft).isEqualTo(draft)
        assertThat(changes).isEqualTo(0)
        everySuspend { api.createFilter(update) } returns saved
        component.onSave()
        assertThat(model.selected).isEqualTo(saved)
        assertThat(model.failed).isEqualTo(false)
        component.onBack()
        assertThat(model.atRoot).isEqualTo(true)
        assertThat(model.filters).isEqualTo(listOf(saved))
        assertThat(changes).isEqualTo(1)
    }

    @Test
    fun preventsInvalidGroupsAndConfirmsDiscardOnOldServers() = runTest {
        open()
        val draft = Draft.Group(filter)
        listOf(
            draft, draft.copy(title = "  "), draft.copy(contexts = emptyList()), draft.copy(action = FilterAction.BLUR),
            draft.copy(contexts = listOf(FilterContext.UNKNOWN)), draft.copy(action = FilterAction.UNKNOWN),
        ).forEach {
            component.onEdit(it)
            assertThat(model.canSave).isEqualTo(false)
            component.onSave()
        }
        verifySuspend(exactly(0)) { api.updateFilter(any(), any()) }
        component.onBack()
        assertThat(model.confirmDiscard).isEqualTo(true)
        component.onDiscard(false)
        assertThat(model.draft).isEqualTo(draft.copy(action = FilterAction.UNKNOWN))
        component.onBack()
        component.onDiscard(true)
        assertThat(model.draft).isEqualTo(null)
        assertThat(model.selected).isEqualTo(filter)
    }

    @Test
    fun preservesOrClearsDeadlineAndDeletesGroup() = runTest {
        open()
        val hidden = filter.copy(filterAction = FilterAction.HIDE)
        everySuspend { api.updateFilter("1", FilterUpdate(filter.title, filter.context, FilterAction.HIDE)) } returns hidden
        component.onEdit(Draft.Group(filter).copy(action = FilterAction.HIDE))
        component.onSave()
        assertThat(model.selected).isEqualTo(hidden)
        everySuspend { api.updateFilter("1", FilterUpdate(filter.title, filter.context, FilterAction.HIDE, 0)) } returns
            hidden.copy(expiresAt = null)
        component.onEdit(Draft.Group(hidden).copy(expiry = Expiry.NEVER))
        component.onSave()
        assertThat(model.selected).isEqualTo(hidden.copy(expiresAt = null))
        everySuspend { api.deleteFilter("1") } returns Unit
        component.onDelete()
        assertThat(model.filters).isEqualTo(emptyList())
        assertThat(model.atRoot).isEqualTo(true)
        assertThat(changes).isEqualTo(3)
    }

    @Test
    fun savesAndRemovesWholeWordRulesWithoutDuplicatingExistingKeywords() = runTest {
        open()
        val added = FilterKeyword("4", "film", true)
        val edited = added.copy(keyword = "cinema", wholeWord = false)
        component.onEdit(Draft.Keyword(text = " BOOKS "))
        assertThat(model.canSave).isEqualTo(false)
        everySuspend { api.addFilterKeyword("1", "film", true) } returns added
        component.onEdit(Draft.Keyword(text = " film "))
        component.onSave()
        assertThat(model.selected?.keywords).isEqualTo(listOf(keyword, added))
        everySuspend { api.updateFilterKeyword("4", "cinema", false) } returns edited
        component.onEdit(Draft.Keyword(edited))
        component.onSave()
        assertThat(model.selected?.keywords).isEqualTo(listOf(keyword, edited))
        everySuspend { api.deleteFilterKeyword("4") } returns Unit
        repeat(2) { component.onRemoveKeyword("4") }
        assertThat(model.selected).isEqualTo(filter)
        verifySuspend(exactly(1)) { api.deleteFilterKeyword("4") }
        assertThat(changes).isEqualTo(3)
    }

    @Test
    fun validatesLocalPostIdAndDeletesByRuleIdAfterFailure() = runTest {
        open()
        listOf("", "  ", "-1", "0", "01", "+1", "721", "abc", "https://example.org/@u/12").forEach {
            component.onEdit(Draft.Post(it))
            assertThat(model.canSave).isEqualTo(false)
            component.onSave()
        }
        verifySuspend(exactly(0)) { api.addFilterStatus(any(), any()) }
        val added = FilterStatus("5", "111111111111111111")
        everySuspend { api.addFilterStatus("1", added.statusId) } returns added
        component.onEdit(Draft.Post(added.statusId))
        component.onSave()
        assertThat(model.selected?.statuses).isEqualTo(listOf(post, added))
        everySuspend { api.deleteFilterStatus("5") } throws failure
        component.onRemovePost("5")
        assertThat(model.failed).isEqualTo(true)
        assertThat(model.selected?.statuses).isEqualTo(listOf(post, added))
        everySuspend { api.deleteFilterStatus("5") } returns Unit
        component.onRemovePost("5")
        assertThat(model.selected).isEqualTo(filter)
        assertThat(changes).isEqualTo(2)
    }

    @Test
    fun pendingSaveDoesNotAllowAnotherWriteOrLoseDraft() = runTest {
        everySuspend { api.getFilters() } returns emptyList()
        pending = CompletableDeferred()
        setUp()
        val draft = Draft.Group("Books")
        component.onEdit(draft)
        component.onSave()
        component.onBack()
        component.onSave()
        component.onEdit(Draft.Group("Other"))
        assertThat(model.busy).isEqualTo(true)
        assertThat(model.draft).isEqualTo(draft)
        pending?.complete(filter)
        assertThat(model.selected).isEqualTo(filter)
        assertThat(changes).isEqualTo(1)
    }
}

package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.HistoryComponent.Model
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class HistoryComponentTest : ComponentTest<HistoryComponent>() {
    private val requests = mutableListOf<CompletableDeferred<List<StatusEdit>>>()
    private val errors = mutableListOf<Throwable>()
    private var dismissals = 0

    override fun createComponent(): HistoryComponent = HistoryComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        load = { CompletableDeferred<List<StatusEdit>>().also { requests.add(it) }.await() },
        onError = { errors.add(it) },
        dismiss = { dismissals++ },
        current = { true },
    )

    @BeforeTest
    fun open() = setUp()

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun reversesServerSequenceEvenWhenLocalClockRepeatsAndGoesBackwards() = runTest {
        val original = revision("02:55", "Original")
        val middle = revision("02:05", "Second").copy(spoilerText = "Route")
        val current = revision("02:05", "Third").copy(sensitive = true)
        requests.single().complete(listOf(original, middle, current))

        assertThat(component.model.value).isEqualTo(Model(listOf(current, middle, original), loading = false))
        component.onRetry()
        component.onDismiss()
        assertThat(requests.size).isEqualTo(1)
        assertThat(dismissals).isEqualTo(1)
        assertThat(errors).isEmpty()
    }

    @Test
    fun onlyFailureAllowsRetryAndLoadingClearsTheError() = runTest {
        assertThat(component.model.value).isEqualTo(Model())
        component.onRetry()
        requests.single().completeExceptionally(TackleException.RemoteServerException(null, 503, null))
        assertThat(component.model.value).isEqualTo(Model(loading = false, failed = true))
        assertThat(errors).isEmpty()

        component.onRetry()
        component.onRetry()
        assertThat(component.model.value).isEqualTo(Model())
        assertThat(requests.size).isEqualTo(2)
        val only = revision("02:05", "Only version")
        requests.last().complete(listOf(only))
        assertThat(component.model.value).isEqualTo(Model(listOf(only), loading = false))
    }

    private fun revision(time: String, text: String) = StatusEdit(
        createdAt = LocalDateTime.parse("2025-10-26T$time"),
        createdAtPretty = "26.10.2025 $time",
        content = text,
        contentAsPlainText = text,
    )
}

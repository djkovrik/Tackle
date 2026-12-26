package com.sedsoftware.tackle.discover

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentDefault
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.integration.DiscoveryComponentDefault
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test

class DiscoveryFlowTest {
    @Test
    fun directoryAppliesOneAtomicRequestAndRetriesTheSameParameters() {
        val calls = runFixture("[]", null, "[]") { context, api, dispatcher ->
            val component = DiscoveryComponentDefault(
                context, api.discovery, { null }, DiscoveryComponent.Section.Directory(), dispatcher,
            ) {}
            component.model.awaitIdle { it.busy }
            component.onOpenFilters()
            checkNotNull(component.editor.value).run {
                local(true)
                reset()
                cancel()
            }
            component.onOpenFilters()
            checkNotNull(component.editor.value).run {
                local(true)
                active(false)
                applyFilters()
            }
            val failed = component.model.awaitIdle { it.busy }
            assertThat(failed.feedback).isEqualTo(DiscoveryComponent.Feedback.LOAD_FAILED)
            assertThat(failed.filterCount).isEqualTo(2)
            component.onRetry()
            assertThat(component.model.awaitIdle { it.busy }.feedback).isEqualTo(null)
        }
        val path = "GET /api/v1/directory?offset=0&limit=20&local="
        assertThat(calls).isEqualTo(listOf("${path}false&order=active", "${path}true&order=new", "${path}true&order=new"))
    }

    @Test
    fun tagFollowRetriesAfterServerFailureWithoutLosingTheLoadedTag() {
        val tag = """{"name":"kotlin","url":"https://example.org/tags/kotlin","history":[],"following":false}"""
        val calls = runFixture(tag, null, tag.replace("false", "true")) { context, api, dispatcher ->
            val component = DiscoveryComponentDefault(
                context, api.discovery, { null }, DiscoveryComponent.Section.Tag("kotlin"), dispatcher,
            ) {}
            val model = component.model
            assertThat(model.awaitIdle { it.busy }.tag?.following).isEqualTo(false)
            component.onSetFollowing(true)
            val failed = model.awaitIdle { it.busy }
            assertThat(failed.feedback).isEqualTo(DiscoveryComponent.Feedback.SAVE_FAILED)
            assertThat(failed.tag?.following).isEqualTo(false)
            component.onRetry()
            assertThat(model.awaitIdle { it.busy }.tag?.following).isEqualTo(true)
        }
        val follow = "POST /api/v1/tags/kotlin/follow"
        assertThat(calls).isEqualTo(listOf("GET /api/v1/tags/kotlin", follow, follow))
    }

    @Test
    fun ownerRemovalRequiresRevealAndManagementAndDeletesOnlyTheItem() {
        val detail = """
            {"collection":{"id":"71","account_id":"82","name":"Friends","discoverable":true,"sensitive":true,
            "items":[{"id":"13","account_id":"24","state":"accepted"},{"id":"15","account_id":"26","state":"accepted"}]}}
        """.trimIndent()
        val calls = runFixture(detail, "{}") { context, api, dispatcher ->
            val component = CollectionsComponentDefault(
                context, api.collections, "82", { COLLECTIONS_VERSION }, { error("Unexpected lookup") },
                dispatcher, onError = { throw it }, onDismiss = {}, initialCollectionId = "71",
            )
            component.model.awaitIdle { it.busy }
            component.onToggleManage()
            component.onRemove("13")
            component.onReveal()
            component.onToggleManage()
            component.onRemove("13")
            component.onToggleManage()
            component.onRemove("26")
            component.onRemove("15")
            val result = component.model.awaitIdle { it.busy }
            assertThat(result.selected?.items?.single()?.id).isEqualTo("13")
        }
        assertThat(calls).isEqualTo(listOf("GET /api/v1/collections/71", "DELETE /api/v1/collections/71/items/15"))
    }

    @Test
    fun collectionOpenedByIdRevokesTheSignedInMembersItemOnly() {
        val detail = """
            {"collection":{"id":"7","account_id":"8","name":"Friends","discoverable":true,"sensitive":false,
            "items":[{"id":"1","account_id":"2","state":"accepted"},{"id":"3","account_id":"4","state":"accepted"}]}}
        """.trimIndent()
        val calls = runFixture(detail, "{}") { context, api, dispatcher ->
            val component = CollectionsComponentDefault(
                componentContext = context,
                api = api.collections,
                viewerId = "4",
                mastodonApiVersion = { COLLECTIONS_VERSION },
                lookupAccount = { error("Unexpected lookup") },
                dispatcher = dispatcher,
                onError = { throw it },
                onDismiss = {},
                initialCollectionId = "7",
            )
            assertThat(component.model.awaitIdle { it.busy }.canRevoke).isEqualTo(true)
            component.onRevoke()
            assertThat(component.model.awaitIdle { it.busy }.canRevoke).isEqualTo(false)
            component.onRevoke()
        }
        assertThat(calls).isEqualTo(listOf("GET /api/v1/collections/7", "POST /api/v1/collections/7/items/3/revoke"))
    }

    private suspend fun <T : Any> Value<T>.awaitIdle(busy: (T) -> Boolean): T {
        val result = CompletableDeferred<T>()
        val subscription = subscribe { if (!busy(it)) result.complete(it) }
        return try {
            withTimeout(TIMEOUT_MS) { result.await() }
        } finally {
            subscription.cancel()
        }
    }

    private fun runFixture(
        vararg replies: String?,
        exercise: suspend (DefaultComponentContext, NetworkModule, CoroutineDispatcher) -> Unit,
    ): List<String> = runBlocking {
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val response = replies.getOrNull(calls.size)
            calls.add("${exchange.requestMethod} ${exchange.requestURI}")
            val bytes = (response ?: """{"error":"Unavailable"}""").encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(if (response == null) HTTP_UNAVAILABLE else HTTP_OK, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        val lifecycle = LifecycleRegistry()
        try {
            val api = NetworkModule(object : NetworkModuleDependencies {
                override val domainProvider = { "http://127.0.0.1:${server.address.port}" }
                override val tokenProvider = { "fixture" }
                override val authFlowFactory: Nothing get() = error("Unexpected login")
            })
            lifecycle.resume()
            exercise(DefaultComponentContext(lifecycle), api, coroutineContext[ContinuationInterceptor] as CoroutineDispatcher)
            calls.toList()
        } finally {
            lifecycle.destroy()
            server.stop(0)
        }
    }

    private companion object {
        const val COLLECTIONS_VERSION = 10
        const val TIMEOUT_MS = 10_000L
    }
}

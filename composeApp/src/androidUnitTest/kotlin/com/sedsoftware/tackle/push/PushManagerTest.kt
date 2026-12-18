package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.model.PushSubscription
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PushManagerTest {
    @Test
    fun permissionAndConfigurationGateRegistration() = scenario {
        val missing = PushManager(device, null, scope)
        missing.enable("beta", setOf("mention"), "all")
        assertEquals(PushStatus.UNAVAILABLE, missing.state.value.status)
        device.allowed = false
        manager.permissionChanged(showRationale = false, requestFinished = true)
        manager.enable("beta", setOf("mention"), "all")
        assertEquals(PushStatus.PERMISSION, manager.state.value.status)
        assertEquals(PushPermissionAction.RETRY, manager.state.value.permission)
        device.allowed = true
        manager.permissionChanged(showRationale = false, requestFinished = true)
        manager.enable("", setOf("mention"), "all")
        drain()
        assertTrue(engine.requestHistory.isEmpty())
        assertEquals(0, device.tokenReads)
        assertEquals(PushStatus.OFF, manager.state.value.status)
    }

    @Test
    fun denialRetryAndSettingsReturnDoNotEnrollOrReadAToken() = scenario {
        device.allowed = false
        manager.permissionChanged(showRationale = true, requestFinished = true)
        assertEquals(PushPermissionAction.RATIONALE, manager.state.value.permission)
        manager.permissionChanged(showRationale = false, requestFinished = true)
        assertEquals(PushPermissionAction.RETRY, manager.state.value.permission)
        manager.refresh()
        assertEquals(PushPermissionAction.RETRY, manager.state.value.permission)
        device.allowed = true
        manager.permissionChanged(showRationale = false)
        drain()
        assertEquals(PushStatus.OFF, manager.state.value.status)
        assertEquals(0, device.tokenReads)
        assertTrue(engine.requestHistory.isEmpty())
        assertNull(first.subscription)
    }

    @Test
    fun blockedSubscriptionCanRecoverOrBeDisabledWithoutEnrollingAgain() = scenario {
        val item = enroll()
        device.allowed = false
        manager.permissionChanged(showRationale = true)
        assertEquals(PushStatus.BLOCKED, manager.state.value.status)
        assertEquals(PushPermissionAction.RATIONALE, manager.state.value.permission)
        deliver(item)
        assertTrue(device.shown.isEmpty())
        device.allowed = true
        manager.permissionChanged(showRationale = false)
        assertEquals(PushStatus.ON, manager.state.value.status)
        assertTrue(manager.current(item.id))
        assertEquals(1, device.tokenReads)
        device.allowed = false
        manager.permissionChanged(showRationale = false)
        manager.disable()
        drain()
        assertEquals(PushStatus.PERMISSION, manager.state.value.status)
        assertNull(device.saved)
        assertNull(first.subscription)
    }

    @Test
    fun updatingEnrolledBetaToOrdinaryBuildKeepsLoginAndDropsOldDelivery() = scenario {
        val item = enroll()
        val login = device.account
        val ordinary = PushManager(device, null, scope)
        ordinary.receive(refresh(item))
        ordinary.rotate()
        ordinary.refresh()
        drain()
        assertEquals(PushStatus.UNAVAILABLE, ordinary.state.value.status)
        assertEquals(login, device.account)
        assertNull(device.saved)
        assertTrue(device.shown.isEmpty())
        assertEquals(1, device.tokenReads)
    }

    @Test
    fun missingLegacyKeyOrPushScopePreservesLoginWithoutStartingFcm() = scenario {
        first.appKey = ""
        val login = PushLogin("session-old", first, "", false)
        device.account = login
        manager.enable("beta", setOf("mention"), "all")
        drain()
        assertEquals(PushStatus.UNSUPPORTED, manager.state.value.status)
        first.failure = TackleException.RemoteServerException(null, 403, null)
        manager.enable("beta", setOf("mention"), "all")
        drain()
        assertEquals(PushStatus.UNSUPPORTED, manager.state.value.status)
        assertEquals(login, device.account)
        assertEquals(0, device.tokenReads)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun fakeFcmRotationKeepsKeysAndEndpointAndChecksPermissionAndPolicyOnDelivery() = scenario {
        val item = enroll()
        assertTrue(first.subscription!!.standard)
        assertEquals(item.endpoint, first.subscription!!.endpoint)
        assertEquals(item.keys.p256dh, first.publicKey)
        assertEquals(item.keys.auth, first.auth)
        deliver(item)
        manager.receive(refresh(item) + ("body" to "untrusted"))
        manager.receive(mapOf("installation_id" to item.id, "kind" to "webpush", "encoding" to "aesgcm"))
        device.allowed = false
        deliver(item)
        device.allowed = true
        device.fcm = "rotated"
        manager.rotate()
        drain()
        val (create, rotate) = engine.requestHistory
        assertEquals(create.url, rotate.url)
        assertEquals("Bearer ${item.secret}", rotate.headers[HttpHeaders.Authorization])
        assertNull(rotate.headers["X-Enroll-Code"])
        assertTrue((rotate.body as TextContent).text.contains("\"fcmToken\":\"rotated\""))
        manager.update(setOf("follow"), "none")
        drain()
        assertEquals(setOf("follow"), device.saved?.alerts)
        assertEquals(false, first.subscription?.alerts?.get("mention"))
        assertEquals("none", first.subscription?.policy)
        deliver(item)
        assertEquals(listOf(item.id), device.shown)
    }

    @Test
    fun rotationWhileCreatingSubscriptionUpdatesTheSameRoute() = scenario {
        first.beforeReply = {
            device.fcm = "changed"
            manager.rotate()
        }
        val item = enroll()
        val (create, rotate) = engine.requestHistory
        assertEquals(create.url, rotate.url)
        assertTrue((rotate.body as TextContent).text.contains("changed"))
        assertNull(rotate.headers["X-Enroll-Code"])
        assertTrue(manager.current(item.id))
    }

    @Test
    fun fakeFcmAuthenticatesBothPublishedVectorsBeforeShowingReminder() = scenario {
        val vectors = WebPushCryptoTest()
        val item = enroll()
        val examples = listOf(vectors.standardKeys to vectors.standard, vectors.legacyKeys to vectors.legacy)
        examples.forEach { (keys, message) ->
            device.saved = Installation(
                item.session, item.origin, item.id, item.secret, keys, item.endpoint, item.vapid, item.alerts, item.policy,
            )
            val restored = PushManager(device, RelayClient(origin, client), scope)
            val data = message + ("installation_id" to item.id)
            restored.receive(data + ("installation_id" to "wrong"))
            restored.receive(data + ("ciphertext" to "broken"))
            restored.receive(data)
            restored.disable()
            restored.receive(data)
            drain()
        }
        assertEquals(listOf(item.id, item.id), device.shown)
    }

    @Test
    fun logoutImmediatelyRejectsOldTapsAndMessagesBeforeCleanupAndSecondLogin() = scenario {
        val old = enroll()
        manager.disable()
        assertNull(device.saved)
        assertFalse(manager.current(old.id))
        assertNotNull(first.subscription)
        val second = FakeApi()
        device.account = PushLogin("session-B", second, "", false)
        val next = enroll()
        assertNull(first.subscription)
        assertEquals(1, first.deletes)
        assertFalse(second.subscription!!.standard)
        assertEquals(0, second.deletes)
        assertNotEquals(old.id, next.id)
        assertNotEquals(old.secret, next.secret)
        assertNotEquals(old.keys.p256dh, next.keys.p256dh)
        deliver(old)
        deliver(next)
        assertEquals(listOf(next.id), device.shown)
        device.account = null
        assertFalse(manager.current(next.id))
        deliver(next)
        assertEquals(listOf(next.id), device.shown)
    }

    @Test
    fun offlineLogoutCannotReactivateOrRotateTheInstallation() = scenario {
        val old = enroll()
        first.failure = IOException()
        offline = true
        manager.disable()
        device.account = null
        manager.rotate()
        drain()
        assertNull(device.saved)
        assertFalse(manager.current(old.id))
        assertEquals(1, device.tokenReads)
        assertEquals(HttpMethod.Delete, engine.requestHistory.last().method)
        deliver(old)
        assertTrue(device.shown.isEmpty())
    }

    @Test
    fun unauthorizedRefreshRevokesLocalDeliveryButNeverDeletesAnotherEndpoint() = scenario {
        val old = enroll()
        first.failure = TackleException.RemoteServerException(null, 401, null)
        manager.refresh()
        drain()
        assertFalse(manager.current(old.id))
        assertNull(device.saved)
        assertEquals(HttpMethod.Delete, engine.requestHistory.last().method)
        first.failure = null
        val next = enroll()
        first.subscription = first.subscription!!.copy(endpoint = "https://other.example/route")
        manager.disable()
        drain()
        assertFalse(manager.current(next.id))
        assertEquals(0, first.deletes)
        assertEquals("https://other.example/route", first.subscription?.endpoint)
    }

    @Test
    fun disableDuringPostCleansLateSuccessWithCapturedCredentialsOnly() = scenario {
        val second = FakeApi()
        first.beforeReply = {
            manager.disable()
            device.account = PushLogin("session-B", second, "vapid", true)
            manager.enable("beta", setOf("mention"), "all")
        }
        manager.enable("beta", setOf("mention"), "all")
        drain()
        val (put, delete, replace) = engine.requestHistory
        assertEquals(HttpMethod.Delete, delete.method)
        assertEquals(put.url, delete.url)
        assertEquals(put.headers[HttpHeaders.Authorization], delete.headers[HttpHeaders.Authorization])
        assertNotEquals(put.url, replace.url)
        assertEquals(1, first.deletes)
        assertNull(first.subscription)
        assertEquals(0, second.deletes)
        val saved = assertNotNull(device.saved)
        assertEquals("session-B", saved.session)
        assertEquals(second.subscription?.endpoint, saved.endpoint)
        assertTrue(manager.current(saved.id))
    }

    private fun scenario(test: suspend Fixture.() -> Unit) = runBlocking {
        withTimeout(15_000) {
            val fixture = Fixture(this)
            fixture.client.use { fixture.test() }
        }
    }

    private class Fixture(val scope: CoroutineScope) {
        val first = FakeApi()
        val device = FakeDevice(PushLogin("session-A", first, "vapid", true))
        var offline = false
        val origin = "https://relay.example"
        val engine = MockEngine { request ->
            val id = request.url.toString().substringAfterLast('/')
            when {
                offline -> respond("", HttpStatusCode.ServiceUnavailable)
                request.method == HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                else -> respond("""{"endpoint":"$origin/v1/webpush/route_$id"}""")
            }
        }
        val client = HttpClient(engine)
        val manager = PushManager(device, RelayClient(origin, client), scope)

        suspend fun drain() {
            // Revocation can enqueue another job while a refresh is finishing.
            val owner = scope.coroutineContext.job
            while (owner.children.any()) owner.children.toList().joinAll()
        }

        suspend fun enroll(): Installation {
            manager.enable("beta", setOf("mention"), "all")
            drain()
            assertEquals(PushStatus.ON, manager.state.value.status)
            return assertNotNull(device.saved)
        }

        fun refresh(item: Installation) = mapOf("kind" to "refresh", "installation_id" to item.id)
        fun deliver(item: Installation) = manager.receive(refresh(item))
    }

    private class FakeDevice(var account: PushLogin?) : PushDevice {
        var allowed = true
        var fcm = "initial"
        var tokenReads = 0
        var saved: Installation? = null
        val shown = mutableListOf<String>()

        override fun login() = account
        override fun load() = saved
        override fun save(value: Installation?) { saved = value }
        override fun permission() = if (allowed) PushPermissionAction.GRANTED else PushPermissionAction.REQUEST
        override fun token(): String {
            tokenReads++
            return fcm
        }
        override fun notifyUser(id: String) { shown.add(id) }
    }

    private class FakeApi : PushApi {
        var subscription: PushSubscription? = null
        var publicKey = ""
        var auth = ""
        var deletes = 0
        var failure: Exception? = null
        var beforeReply: () -> Unit = {}

        var appKey = "vapid="
        override suspend fun appVapidPublicKey() = appKey
        override suspend fun get(): PushSubscription? {
            failure?.let { throw it }
            return subscription
        }

        override suspend fun create(
            endpoint: String,
            p256dh: String,
            auth: String,
            standard: Boolean,
            alerts: Map<String, Boolean>,
            policy: String,
        ): PushSubscription {
            publicKey = p256dh
            this.auth = auth
            val result = PushSubscription("1", endpoint, "vapid=", standard, alerts, policy)
            subscription = result
            beforeReply()
            return result
        }

        override suspend fun update(alerts: Map<String, Boolean>, policy: String): PushSubscription =
            checkNotNull(subscription).copy(alerts = alerts, policy = policy).also { subscription = it }

        override suspend fun delete() {
            deletes++
            subscription = null
        }
    }
}

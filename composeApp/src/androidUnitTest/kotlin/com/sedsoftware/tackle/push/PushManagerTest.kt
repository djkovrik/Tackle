package com.sedsoftware.tackle.push

import com.google.android.gms.tasks.TaskCompletionSource
import com.sedsoftware.tackle.DeletionTask
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.model.PushSubscription
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PushManagerTest {
    @Test
    fun lostEnrollmentResponseAndFailedDeleteSurviveRestartAndBlockOverwritingTheOnlySecret() = scenario {
        losePutResponse = true
        manager.enable(setOf("mention"), "all")
        drain()
        val pending = assertNotNull(device.staged())
        assertEquals("", pending.endpoint)
        assertNull(device.saved)
        val restored = PushManager(device, RelayClient(origin, client), scope)
        restored.enable(setOf("follow"), "all")
        drain()
        assertEquals(pending, device.staged())
        assertEquals(1, device.tokenReads)
        restored.stopForDeletion()
        assertFailsWith<IOException> { restored.deleteRelay() }
        offline = false
        restored.deleteRelay()
        val last = engine.requestHistory.last()
        assertEquals(HttpMethod.Delete, last.method)
        assertEquals("$origin/v1/installations/${pending.id}", last.url.toString())
        assertEquals("Bearer ${pending.secret}", last.headers[HttpHeaders.Authorization])
        restored.eraseInstallation()
        assertNull(device.staged())
    }

    @Test
    fun disablingJustBeforeDeletionRetainsOnlyRevocationDataUntilConfirmed() = scenario {
        val item = enroll()
        offline = true
        manager.disable()
        assertNull(device.saved)
        assertEquals(item.id, device.staged()?.id)
        drain()
        val restored = PushManager(device, RelayClient(origin, client), scope)
        assertFalse(restored.current(item.id))
        restored.stopForDeletion()
        assertFailsWith<IOException> { restored.deleteRelay() }
        assertEquals(item.secret, device.staged()?.secret)
        offline = false
        restored.deleteRelay()
        restored.eraseInstallation()
        assertNull(device.staged())
    }

    @Test
    fun newLoginCannotEnrollUntilTimedOutFirebaseDeletionSettles() = scenario {
        val source = TaskCompletionSource<Void>()
        val deletion = DeletionTask { source.task }
        val guarded = PushManager(device, RelayClient(origin, client), scope) { deletion.running }
        guarded.stopForDeletion()
        val waiting = scope.launch(start = CoroutineStart.UNDISPATCHED) { deletion.await() }
        waiting.cancelAndJoin()
        guarded.eraseInstallation()
        device.account = PushLogin("session-B", FakeApi(), "vapid", true)
        guarded.sessionReady(null)
        guarded.enable(setOf("mention"), "all")
        drain()
        assertEquals(0, device.tokenReads)
        assertTrue(guarded.state.value.failed)
        assertTrue(engine.requestHistory.isEmpty())
        source.setResult(null)
        guarded.enable(setOf("mention"), "all")
        drain()
        assertEquals(1, device.tokenReads)
        assertEquals("session-B", device.saved?.session)
    }

    @Test
    fun deletionRetainsKeysUntilRetryAndBlocksBackgroundWorkEvenAfterRestart() = scenario {
        val item = enroll()
        device.deletionPending = true
        manager.stopForDeletion()
        manager.sessionEnded()
        assertEquals(item, device.saved)
        manager.deleteWebPush()
        assertNull(first.subscription)
        offline = true
        assertFailsWith<IOException> { manager.deleteRelay() }
        val restored = PushManager(device, RelayClient(origin, client), scope)
        restored.sessionReady(null)
        restored.refresh()
        restored.receive(refresh(item))
        assertNull(restored.rotate())
        restored.enable(setOf("follow"), "all")
        drain()
        assertEquals(1, device.tokenReads)
        assertTrue(device.shown.isEmpty())
        assertEquals(item, device.saved)
        assertEquals(2, engine.requestHistory.size)
        offline = false
        restored.stopForDeletion()
        restored.deleteWebPush()
        restored.deleteRelay()
        assertEquals(1, first.deletes)
        val (put, failed, retried) = engine.requestHistory
        assertEquals(put.url, retried.url)
        assertEquals(failed.headers[HttpHeaders.Authorization], retried.headers[HttpHeaders.Authorization])
        restored.eraseInstallation()
        device.deletionPending = false
        restored.sessionReady(null)
        assertNull(restored.rotate())
        assertNull(device.saved)
        assertNull(device.staged())
        assertFalse(restored.current(item.id))
        assertEquals(PushStatus.OFF, restored.state.value.status)
    }

    @Test
    fun deletionDuringEnrollmentKeepsPendingRouteForRevocation() = scenario {
        first.beforeReply = { device.deletionPending = true }
        manager.enable(setOf("mention"), "all")
        drain()
        assertNull(device.saved)
        assertNotNull(device.staged())
        manager.stopForDeletion()
        manager.deleteWebPush()
        manager.deleteRelay()
        manager.eraseInstallation()
        assertNull(first.subscription)
        assertNull(device.staged())
        val (put, delete) = engine.requestHistory
        assertEquals(put.url, delete.url)
    }

    @Test
    fun deletionNeverReadsANewTokenWhenNeverEnrolled() = scenario {
        manager.stopForDeletion()
        manager.deleteWebPush()
        manager.deleteRelay()
        manager.eraseInstallation()
        assertEquals(0, first.reads)
        assertEquals(0, device.tokenReads)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun deletionPropagatesUnauthorizedAndDoesNotTouchForeignSubscriptions() = scenario {
        val item = enroll()
        manager.stopForDeletion()
        first.failure = TackleException.RemoteServerException(null, 401, null)
        assertFailsWith<TackleException.RemoteServerException> { manager.deleteWebPush() }
        assertEquals(item, device.saved)
        first.failure = null
        first.subscription = first.subscription!!.copy(endpoint = "https://other.example/route")
        manager.deleteWebPush()
        manager.deleteRelay()
        assertEquals(0, first.deletes)
        manager.eraseInstallation()
        assertNull(device.saved)
    }

    @Test
    fun permissionAndConfigurationGateRegistration() = scenario {
        val missing = PushManager(device, null, scope)
        missing.enable(setOf("mention"), "all")
        assertEquals(PushStatus.UNAVAILABLE, missing.state.value.status)
        device.allowed = false
        manager.permissionChanged(showRationale = false, requestFinished = true)
        manager.enable(setOf("mention"), "all")
        assertEquals(PushStatus.PERMISSION, manager.state.value.status)
        assertEquals(PushPermissionAction.RETRY, manager.state.value.permission)
        device.allowed = true
        manager.permissionChanged(showRationale = false, requestFinished = true)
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
    fun switchingToUnconfiguredBuildKeepsLoginAndDropsOldDelivery() = scenario {
        val item = enroll()
        val login = device.account
        val unconfigured = PushManager(device, null, scope)
        unconfigured.receive(refresh(item))
        unconfigured.rotate()
        unconfigured.refresh()
        drain()
        assertEquals(PushStatus.UNAVAILABLE, unconfigured.state.value.status)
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
        manager.sessionReady(null)
        manager.enable(setOf("mention"), "all")
        drain()
        assertEquals(PushStatus.UNSUPPORTED, manager.state.value.status)
        first.failure = TackleException.RemoteServerException(null, 403, null)
        manager.enable(setOf("mention"), "all")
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
        assertNull(create.headers["X-Enroll-Code"])
        assertEquals("Bearer ${item.secret}", create.headers[HttpHeaders.Authorization])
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
        manager.sessionReady(null)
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
            manager.sessionReady(null)
            manager.enable(setOf("mention"), "all")
        }
        manager.enable(setOf("mention"), "all")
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

    @Test
    fun androidLaunchersRequireExplicitActionAndGrantDoesNotEnroll() = scenario {
        device.allowed = false
        controller.refresh()
        assertEquals(0, prompts)
        controller.permission()
        controller.permission()
        assertEquals(1, prompts)
        controller.updatePermission(requestFinished = true)
        assertEquals(PushPermissionAction.RETRY, manager.state.value.permission)
        controller.permission()
        rationale = true
        controller.updatePermission(requestFinished = true)
        assertEquals(PushPermissionAction.RATIONALE, manager.state.value.permission)
        device.allowed = true
        controller.updatePermission()
        assertEquals(PushStatus.OFF, manager.state.value.status)
        device.blocked = PushPermissionAction.CHANNEL_SETTINGS
        controller.updatePermission()
        controller.permission()
        controller.openSettings()
        device.blocked = PushPermissionAction.APP_SETTINGS
        controller.updatePermission()
        controller.openSettings()
        drain()
        assertEquals(listOf(true, false), settings)
        assertEquals(2, prompts)
        assertEquals(0, device.tokenReads)
        assertEquals(0, first.reads)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun blockedChannelKeepsSubscriptionAndRoutesOnlyToChannelSettings() = scenario {
        val item = enroll()
        device.blocked = PushPermissionAction.CHANNEL_SETTINGS
        controller.updatePermission()
        assertEquals(PushStatus.BLOCKED, manager.state.value.status)
        controller.permission()
        controller.openSettings()
        controller.update(setOf("poll"), "followed")
        drain()
        assertTrue(first.updates.isEmpty())
        assertEquals(listOf(true), settings)
        assertEquals(0, prompts)
        assertEquals(item, device.saved)
        device.blocked = null
        controller.updatePermission()
        assertEquals(PushStatus.ON, manager.state.value.status)
        assertEquals(1, device.tokenReads)
    }

    @Test
    fun failedRefreshStillAllowsLocalDisableWhenOnOrBlocked() = scenario {
        for ((attempt, blocked) in listOf(null, PushPermissionAction.CHANNEL_SETTINGS).withIndex()) {
            device.blocked = null
            first.failure = null
            controller.updatePermission()
            val installation = enroll()
            // The second opt-in first retries the previous failed unsubscribe with the same login.
            assertEquals(attempt, first.deletes)
            device.blocked = blocked
            first.failure = IOException()
            controller.refresh()
            drain()
            assertTrue(manager.state.value.reconcile)
            assertEquals(if (blocked == null) PushStatus.ON else PushStatus.BLOCKED, manager.state.value.status)
            val before = engine.requestHistory.size
            controller.disable()
            controller.disable()
            assertNull(device.saved)
            assertFalse(manager.current(installation.id))
            drain()
            assertEquals(before + 1, engine.requestHistory.size)
            assertEquals(HttpMethod.Delete, engine.requestHistory.last().method)
            assertEquals(attempt, first.deletes)
            assertEquals(installation.id, device.staged()?.id)
        }
    }

    @Test
    fun oneSnapshotWritesEveryFlagAndSourceOnceDespiteBusyDuplicates() = scenario {
        controller.enable(emptySet(), "all")
        assertFalse(manager.state.value.busy)
        val item = enroll()
        controller.update(emptySet(), "none")
        controller.update(setOf("unknown"), "all")
        controller.update(setOf("poll"), "invalid")
        controller.update(item.alerts, item.policy)
        assertFalse(manager.state.value.busy)
        val selected = mutableSetOf("poll", "admin.report")
        controller.update(selected, "followed")
        selected.clear()
        assertTrue(manager.state.value.busy)
        controller.update(setOf("mention"), "none")
        controller.disable()
        controller.refresh()
        drain()
        val expected = mapOf(
            "mention" to false, "follow" to false, "reblog" to false, "favourite" to false,
            "follow_request" to false, "status" to false, "poll" to true, "update" to false,
            "admin.sign_up" to false, "admin.report" to true,
        )
        assertEquals(listOf(expected to "followed"), first.updates)
        assertEquals(item.endpoint, device.saved?.endpoint)
        assertEquals(setOf("poll", "admin.report"), manager.state.value.alerts)
        assertEquals("followed", manager.state.value.policy)
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun lostReceiptAndFailedReadRequireReadOnlyReconciliation() = scenario {
        val old = enroll()
        first.afterUpdate = { throw IOException() }
        controller.update(setOf("follow"), "follower")
        drain()
        assertTrue(manager.state.value.reconcile)
        assertEquals(old, device.saved)
        controller.update(setOf("follow"), "follower")
        first.failure = IOException()
        controller.refresh()
        drain()
        assertTrue(manager.state.value.reconcile)
        controller.update(setOf("follow"), "follower")
        first.failure = null
        controller.refresh()
        controller.refresh()
        drain()
        assertEquals(4, first.reads)
        assertEquals(1, first.updates.size)
        assertEquals(1, engine.requestHistory.size)
        assertFalse(manager.state.value.reconcile)
        assertFalse(manager.state.value.failed)
        assertEquals("follower", device.saved?.policy)
        assertEquals(setOf("follow"), device.saved?.alerts)
    }

    @Test
    fun incompletePutReceiptCannotReplaceTheConfirmedBundleOrTriggerAnotherWrite() = scenario {
        val old = enroll()
        first.partialReceipt = true
        controller.update(setOf("poll"), "follower")
        drain()
        assertTrue(manager.state.value.reconcile)
        assertEquals(old, device.saved)
        val full = checkNotNull(first.subscription)
        first.subscription = full.copy(alerts = mapOf("mention" to false))
        controller.refresh()
        drain()
        assertEquals(old, device.saved)
        assertTrue(manager.state.value.reconcile)
        first.subscription = full
        controller.update(setOf("poll"), "follower")
        controller.refresh()
        drain()
        assertEquals(1, first.updates.size)
        assertEquals(4, first.reads)
        assertEquals("follower", manager.state.value.policy)
        assertEquals(setOf("poll"), manager.state.value.alerts)
        assertFalse(manager.state.value.reconcile)
    }

    @Test
    fun rejectedWritePreservesConfirmedBundleUntilExplicitRetry() = scenario {
        val old = enroll()
        first.reject = TackleException.RemoteServerException(null, 422, null)
        controller.update(setOf("poll"), "none")
        drain()
        assertEquals(old, device.saved)
        assertTrue(manager.state.value.failed)
        assertFalse(manager.state.value.reconcile)
        assertEquals(1, first.updates.size)
        first.reject = null
        controller.update(setOf("poll"), "none")
        drain()
        assertEquals(2, first.updates.size)
        assertEquals(first.updates.first(), first.updates.last())
        assertFalse(manager.state.value.failed)
        assertEquals("none", device.saved?.policy)
    }

    @Test
    fun remoteChangesWinOverStaleDraftBeforePut() = scenario {
        enroll()
        first.subscription = first.subscription!!.copy(alerts = PushState.types.associateWith { it == "poll" }, policy = "follower")
        controller.update(setOf("status"), "none")
        drain()
        assertTrue(first.updates.isEmpty())
        assertTrue(manager.state.value.conflict)
        assertTrue(manager.state.value.failed)
        assertEquals("follower", manager.state.value.policy)
        assertEquals(setOf("poll"), manager.state.value.alerts)
    }

    @Test
    fun changedLoginRejectsActionsAndLateReadEvenAfterSwitchingBack() = scenario {
        val revisions = object : SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
        }
        manager.sessionReady(revisions)
        val old = enroll()
        val displayed = manager.state.value
        val original = device.account
        val second = FakeApi()
        device.account = PushLogin("session-B", second, "", false)
        assertFalse(controller.current(displayed))
        controller.update(setOf("follow"), "none")
        controller.disable()
        assertEquals(old, device.saved)
        device.account = original
        first.afterRead = { revisions.sessionRevision.value += 2 }
        controller.update(setOf("follow"), "none")
        drain()
        assertTrue(first.updates.isEmpty())
        assertEquals(0, second.reads)
        assertFalse(controller.current(manager.state.value))
        first.afterRead = {}
        manager.sessionReady(revisions)
        drain()
        assertTrue(controller.current(manager.state.value))
        assertNotEquals(displayed.sessionEpoch, manager.state.value.sessionEpoch)
        assertFalse(controller.current(displayed))
        controller.dispatch(displayed) { disable() }
        assertEquals(PushStatus.ON, manager.state.value.status)
        val epoch = manager.state.value.sessionEpoch
        controller.disable()
        assertEquals(epoch, manager.state.value.sessionEpoch)
        manager.sessionEnded()
        assertNotEquals(epoch, manager.state.value.sessionEpoch)
        drain()
    }

    @Test
    fun stalePermissionAndEnrollmentAreRejectedEvenWithIdenticalVisibleState() = scenario {
        val original = device.account
        val before = manager.state.value
        device.allowed = false
        controller.updatePermission()
        val ask = manager.state.value
        manager.sessionEnded()
        device.account = PushLogin("session-B", FakeApi(), "", false)
        manager.sessionReady(null)
        manager.sessionEnded()
        device.account = original
        manager.sessionReady(null)
        controller.dispatch(ask) { permission() }
        controller.dispatch(ask) { openSettings() }
        device.allowed = true
        controller.updatePermission()
        controller.dispatch(before) { enable(setOf("mention"), "all") }
        drain()
        assertEquals(0, prompts)
        assertTrue(settings.isEmpty())
        assertEquals(0, first.reads)
        assertEquals(0, device.tokenReads)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun latePutAfterAccountRoundTripCannotCommitOrRevokeTheRestoredInstallation() = scenario {
        val revisions = object : SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
        }
        manager.sessionReady(revisions)
        val item = enroll()
        first.afterUpdate = {
            val original = device.account
            device.account = PushLogin("session-B", FakeApi(), "", false)
            revisions.sessionRevision.value++
            device.account = original
            revisions.sessionRevision.value++
        }
        controller.update(setOf("poll"), "follower")
        drain()
        assertEquals(item, device.saved)
        assertFalse(manager.current(item.id))
        assertEquals(0, first.deletes)
        manager.sessionReady(revisions)
        drain()
        assertTrue(manager.current(item.id))
        assertEquals(setOf("poll"), device.saved?.alerts)
        assertEquals("follower", device.saved?.policy)
        assertEquals(1, first.updates.size)
        assertEquals(1, engine.requestHistory.size)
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
        var losePutResponse = false
        val origin = "https://relay.example"
        val engine = MockEngine { request ->
            val id = request.url.toString().substringAfterLast('/')
            when {
                offline -> respond("", HttpStatusCode.ServiceUnavailable)
                losePutResponse && request.method == HttpMethod.Put -> {
                    offline = true
                    throw IOException()
                }
                request.method == HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                else -> respond("""{"endpoint":"$origin/v1/webpush/route_$id"}""")
            }
        }
        val client = HttpClient(engine)
        val manager = PushManager(device, RelayClient(origin, client), scope)

        var rationale = false
        var prompts = 0
        val settings = mutableListOf<Boolean>()
        val controller = AndroidPushController(manager, { rationale }, { prompts++ }, { settings.add(it) })

        suspend fun drain() {
            // Revocation can enqueue another job while a refresh is finishing.
            val owner = scope.coroutineContext.job
            while (owner.children.any()) owner.children.toList().joinAll()
        }

        suspend fun enroll(): Installation {
            manager.enable(setOf("mention"), "all")
            drain()
            assertEquals(PushStatus.ON, manager.state.value.status)
            return assertNotNull(device.saved)
        }

        fun refresh(item: Installation) = mapOf("kind" to "refresh", "installation_id" to item.id)
        fun deliver(item: Installation) = manager.receive(refresh(item))
    }

    private class FakeDevice(var account: PushLogin?) : PushDevice {
        override var deletionPending = false
        private var pending: Revocation? = null
        override fun stage(value: Revocation?) { pending = value }
        override fun staged() = pending
        var blocked: PushPermissionAction? = null
        var allowed = true
        var fcm = "initial"
        var tokenReads = 0
        var saved: Installation? = null
        val shown = mutableListOf<String>()

        override fun login() = account
        override fun load() = saved
        override fun save(value: Installation?) { saved = value }
        override fun permission() = blocked ?: if (allowed) PushPermissionAction.GRANTED else PushPermissionAction.REQUEST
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
        var reads = 0
        val updates = mutableListOf<Pair<Map<String, Boolean>, String>>()
        var reject: Exception? = null
        var partialReceipt = false
        var afterUpdate: () -> Unit = {}
        var afterRead: () -> Unit = {}
        var failure: Exception? = null
        var beforeReply: () -> Unit = {}

        var appKey = "vapid="
        override suspend fun appVapidPublicKey() = appKey
        override suspend fun get(): PushSubscription? {
            reads++
            failure?.let { throw it }
            afterRead()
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

        override suspend fun update(alerts: Map<String, Boolean>, policy: String): PushSubscription {
            updates.add(alerts to policy)
            reject?.let { throw it }
            val result = checkNotNull(subscription).copy(alerts = alerts, policy = policy)
            subscription = result
            afterUpdate()
            return if (partialReceipt) result.copy(alerts = mapOf("mention" to false)) else result
        }

        override suspend fun delete() {
            deletes++
            subscription = null
        }
    }
}

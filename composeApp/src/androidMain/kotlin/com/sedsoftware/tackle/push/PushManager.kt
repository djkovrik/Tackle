package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.model.PushSubscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom

@Serializable
internal class Installation(
    val session: String,
    val origin: String,
    val id: String,
    val secret: String,
    val keys: WebPushKeys,
    val endpoint: String,
    val vapid: String,
    val alerts: Set<String>,
    val policy: String,
    // A legacy server may omit later types, but a read must retain its previously advertised fields.
    private val supported: Set<String> = setOf("mention", "follow", "reblog", "favourite"),
    private val policySupported: Boolean = false,
) {
    fun updated(response: PushSubscription, fallback: String): Installation {
        check(response.endpoint == endpoint)
        check(response.alerts.keys.containsAll(supported))
        check(!policySupported || response.policy != null)
        val source = response.policy ?: fallback // Legacy servers omit policy.
        check(source in PushState.sources)
        return Installation(session, origin, id, secret, keys, endpoint, vapid,
            PushState.types.filter { response.alerts[it] == true }.toSet(), source,
            response.alerts.keys.intersect(PushState.types.toSet()), response.policy != null,
        )
    }
}

internal class PushLogin(val session: String, val api: PushApi, val vapid: String, val standard: Boolean)

// Revocation needs neither receiver keys nor the user's preferences, FCM token or OAuth credentials.
@Serializable
internal class Revocation(val session: String, val origin: String, val id: String, val secret: String, val endpoint: String)

internal fun Installation.revocation() = Revocation(session, origin, id, secret, endpoint)

internal interface PushDevice {
    val deletionPending: Boolean get() = false
    fun stopDelivery() = Unit
    fun stage(value: Revocation?)
    fun staged(): Revocation?
    fun login(): PushLogin?
    fun load(): Installation?
    fun save(value: Installation?)
    fun permission(): PushPermissionAction
    fun permitted(): Boolean = permission() == PushPermissionAction.GRANTED
    fun token(): String
    fun notifyUser(id: String)
}

// The application owns this object so an FCM wake-up and the UI share one revocation boundary.
internal class PushManager(
    private val device: PushDevice,
    private val relay: RelayClient?,
    private val scope: CoroutineScope,
    private val firebaseDeletionRunning: () -> Boolean = { false },
) {
    private val requests = Mutex()
    private var generation = 0L
    private var session = device.login()?.session
    private var revisions: SessionRevisionSource? = null
    private var boundRevision: Long? = null
    private var sessionEpoch = 0L
    private var active = device.load()
    private var stopped = false
    private val deleting get() = stopped || device.deletionPending
    val deletionInProgress get() = device.deletionPending
    private var rationale = false
    private var attempted = false
    val state = MutableStateFlow(localState())

    // Invalidate UI, token rotation and delivery immediately, then drain any in-flight PUT/POST.
    suspend fun stopForDeletion() {
        synchronized(this) {
            stopped = true
            generation++
            sessionEpoch++
            device.stopDelivery()
            publish(localState().copy(busy = true))
        }
        requests.withLock { }
    }

    suspend fun deleteWebPush(): Unit = requests.withLock {
        val item = registrationForDeletion() ?: return@withLock
        if (item.endpoint.isEmpty()) return@withLock // No subscription POST was issued.
        val login = checkNotNull(device.login()?.takeIf { it.session == item.session })
        if (login.api.get()?.endpoint == item.endpoint) login.api.delete()
    }

    suspend fun deleteRelay(): Unit = requests.withLock {
        val item = registrationForDeletion() ?: return@withLock
        val client = checkNotNull(relay?.takeIf { it.origin == item.origin })
        client.delete(item.id, item.secret)
    }

    @Synchronized
    private fun registrationForDeletion(): Revocation? {
        check(stopped)
        return active?.revocation() ?: device.staged()
    }

    @Synchronized
    fun eraseInstallation() {
        generation++
        sessionEpoch++
        session = null
        revisions = null
        boundRevision = null
        rationale = false
        attempted = false
        active = null
        device.stage(null)
        device.save(null)
        stopped = false
        publish(localState())
    }

    // The settings instance owned by Root observes identity writes, including A → B → A.
    @Synchronized
    fun sessionReady(source: SessionRevisionSource?) {
        if (deleting) return
        val next = device.login()?.session
        val changed = session != next || revisions?.sessionRevision?.value != boundRevision
        revisions = source
        boundRevision = source?.sessionRevision?.value
        if (changed) {
            session = next
            sessionEpoch++
            generation++
            publish(localState())
        }
        refresh()
    }

    @Synchronized
    fun sessionEnded() {
        session = null
        revisions = null
        boundRevision = null
        sessionEpoch++
        disable()
    }

    @Synchronized
    fun current(expected: PushState): Boolean =
        expected === state.value && matches(device.login()) &&
            (active == null || active?.session == session)

    private fun matches(login: PushLogin?): Boolean =
        !deleting && login != null && session == login.session && revisions?.sessionRevision?.value == boundRevision

    private fun publish(next: PushState) {
        val previous = state.value
        val candidate = next.copy(sessionEpoch = sessionEpoch, revision = previous.revision)
        if (candidate != previous) state.value = candidate.copy(revision = previous.revision + 1)
    }

    private fun localState(): PushState {
        if (relay == null) return PushState(PushStatus.UNAVAILABLE)
        val value = active?.takeIf { it.session == session }
        val action = permissionAction(device.permission(), rationale, attempted)
        val allowed = action == PushPermissionAction.GRANTED
        return when {
            value != null -> PushState(
                if (allowed) PushStatus.ON else PushStatus.BLOCKED, value.alerts, value.policy, permission = action,
            )
            !allowed -> PushState(PushStatus.PERMISSION, permission = action)
            else -> PushState(PushStatus.OFF, permission = action)
        }
    }

    // Re-read Android's state even on a false callback. No token lookup or subscription work here.
    @Synchronized
    fun permissionChanged(showRationale: Boolean, requestFinished: Boolean = false) {
        if (deleting) return
        rationale = showRationale
        attempted = attempted || requestFinished
        val previous = state.value
        if (previous.status == PushStatus.UNSUPPORTED) return
        val next = localState()
        if (next.permission == PushPermissionAction.GRANTED) attempted = false
        publish(next.copy(busy = previous.busy, failed = previous.failed, reconcile = previous.reconcile, conflict = previous.conflict))
    }

    @Synchronized
    fun current(id: String): Boolean {
        val value = active ?: return false
        return value.id == id && value.origin == relay?.origin && value.session == session && matches(device.login())
    }

    fun receive(data: Map<String, String>) {
        val item = synchronized(this) { active } ?: return
        if (data["installation_id"] != item.id || !current(item.id)) return
        val valid = when (data["kind"]) {
            "refresh" -> data.size == 2
            "webpush" -> WebPushCrypto.verify(item.keys, data)
            else -> false
        }
        synchronized(this) {
            if (valid && current(item.id) && device.permitted() && active?.policy != "none" &&
                active?.alerts?.isNotEmpty() == true
            ) device.notifyUser(item.id)
        }
    }

    @Synchronized
    fun refresh() {
        if (deleting) return
        val item = active
        if (item != null && !current(item.id)) {
            disable()
            return
        }
        if (item == null && !state.value.busy) publish(localState())
        if (item != null) request { login, _, _ ->
            val result = login.api.get()
            if (result?.endpoint == item.endpoint) item.updated(result, item.policy) else null
        }
    }

    @Synchronized
    fun rotate(): Job? {
        if (deleting) return null
        if (active == null && !state.value.busy) return null
        val epoch = generation
        return scope.launch {
            requests.withLock {
                // An onNewToken callback can race the first PUT. Wait for enrollment to commit.
                val item = synchronized(this@PushManager) { active?.takeIf { generation == epoch } } ?: return@withLock
                if (!current(item.id)) return@withLock
                runCatching {
                    // Fetch the latest value even if callbacks from Play Services arrived out of order.
                    val token = device.token()
                    if (current(item.id)) check(relay!!.put(item.id, item.secret, token, item.vapid) == item.endpoint)
                }.onFailure {
                    synchronized(this@PushManager) {
                        if (current(item.id)) publish(state.value.copy(failed = true))
                    }
                }
            }
        }
    }

    @Synchronized
    fun enable(alerts: Set<String>, policy: String) {
        if (active != null || !device.permitted() || !validChoices(alerts, policy)) return
        val selected = alerts.toSet()
        request { login, client, valid ->
            // A cancelled wait cannot cancel the SDK's token/FID deletion, even after a new login.
            check(!firebaseDeletionRunning())
            // Never overwrite the only bearer secret after an ambiguous PUT or failed disable.
            synchronized(this@PushManager) { device.staged() }?.let { previous ->
                revoke(previous, login.takeIf { it.session == previous.session })
                check(valid() && synchronized(this@PushManager) { device.staged() == null })
            }
            val previous = login.api.get()
            check(valid() && device.permitted())
            val vapid = login.vapid.ifBlank { previous?.serverKey.orEmpty() }
                .ifBlank { login.api.appVapidPublicKey() }.trimEnd('=')
            if (vapid.isEmpty()) throw MissingKey()
            check(valid() && device.permitted())
            val id = random()
            val secret = random()
            val keys = WebPushCrypto.generate()
            val token = device.token()
            check(valid() && device.permitted())
            var endpoint: String? = null
            fun pending(route: String) = Installation(login.session, client.origin, id, secret, keys, route, vapid, selected, policy)
            try {
                synchronized(this@PushManager) {
                    check(valid())
                    device.stage(pending("").revocation())
                }
                endpoint = client.put(id, secret, token, vapid)
                synchronized(this@PushManager) {
                    check(valid() && device.permitted())
                    device.stage(pending(endpoint).revocation())
                }
                val response = login.api.create(endpoint, keys.p256dh, keys.auth, login.standard, flags(selected), policy)
                check(response.serverKey.trimEnd('=') == vapid && device.permitted())
                pending(endpoint).updated(response, policy)
            } catch (failure: Exception) {
                revoke(pending(endpoint.orEmpty()).revocation(), login)
                throw failure
            }
        }
    }

    @Synchronized
    fun update(alerts: Set<String>, policy: String) {
        val item = active ?: return
        if (state.value.reconcile || !device.permitted() || !validChoices(alerts, policy)) return
        val selected = alerts.toSet()
        if (item.alerts == selected && item.policy == policy) return
        request { login, _, valid ->
            val remote = login.api.get() ?: return@request null
            if (remote.endpoint != item.endpoint) return@request null
            val confirmed = item.updated(remote, item.policy)
            // A different client may have changed the bundle since the editor opened.
            if (confirmed.alerts != item.alerts || confirmed.policy != item.policy) throw BundleConflict(confirmed)
            check(valid() && device.permitted())
            val response = try {
                login.api.update(flags(selected), policy)
            } catch (failure: TackleException.RemoteServerException) {
                if (failure.code in setOf<Int?>(400, 403, 422, 429)) throw RejectedUpdate()
                throw failure
            }
            // Compare against the GET so older servers can still return their supported subset.
            check(remote.policy == null || response.policy != null)
            check(PushState.types.none { it in remote.alerts && it !in response.alerts })
            confirmed.updated(response, policy)
        }
    }

    // Invalidate pending work before returning to Auth. Remote cleanup uses only captured credentials.
    @Synchronized
    fun disable() {
        if (!deleting) forget(removeRemote = true)
    }

    private fun forget(removeRemote: Boolean) {
        generation++
        val item = active
        active = null
        if (item != null) {
            device.stage(item.revocation())
            device.save(null)
        }
        publish(localState())
        if (item == null) return
        val login = if (removeRemote) device.login()?.takeIf { it.session == item.session } else null
        scope.launch { requests.withLock { revoke(item.revocation(), login) } }
    }

    @Synchronized
    private fun clearStaged(id: String) {
        if (!deleting && device.staged()?.id == id) device.stage(null)
    }

    private suspend fun revoke(item: Revocation, login: PushLogin?): Unit = coroutineScope {
        // A slow relay must not delay the last chance to use the old OAuth token.
        val removed = async {
            runCatching {
                checkNotNull(relay?.takeIf { it.origin == item.origin }).delete(item.id, item.secret)
            }.isSuccess
        }
        val unsubscribed = login == null || item.endpoint.isEmpty() || runCatching {
            if (login.api.get()?.endpoint == item.endpoint) login.api.delete()
            Unit
        }.isSuccess
        if (removed.await() && unsubscribed) clearStaged(item.id)
    }

    // Caller holds the local monitor. Network operations are serialized but never hold that monitor.
    private fun request(work: suspend (PushLogin, RelayClient, () -> Boolean) -> Installation?) {
        val client = relay ?: return
        val login = device.login() ?: return
        if (state.value.busy || !matches(login) || (active != null && active?.session != login.session)) return
        val enrolling = active == null
        val epoch = generation
        fun valid() = synchronized(this) { epoch == generation && matches(device.login()) }
        publish(localState().copy(busy = true, reconcile = state.value.reconcile))
        scope.launch {
            requests.withLock {
                if (!valid()) return@withLock
                val result = runCatching { work(login, client, ::valid) }
                val conflict = result.exceptionOrNull() as? BundleConflict
                val value = conflict?.confirmed ?: result.getOrNull()
                val cleanup = synchronized(this@PushManager) {
                    // A concurrent device deletion owns the staged credentials until explicit local erasure.
                    if (deleting) return@synchronized null
                    if (!valid()) return@synchronized value?.takeIf { enrolling }
                    val failure = result.exceptionOrNull()
                    val code = (failure as? TackleException.RemoteServerException)?.code
                    when {
                        value != null -> {
                            runCatching { device.save(value) }.onFailure {
                                if (enrolling) {
                                    active = null
                                    device.save(null)
                                }
                                publish(localState().copy(failed = true, reconcile = !enrolling))
                                return@synchronized value.takeIf { enrolling }
                            }
                            active = value
                            if (enrolling) device.stage(null)
                            publish(localState().copy(failed = conflict != null, conflict = conflict != null))
                        }
                        code == 401 -> {
                            forget(removeRemote = false)
                            publish(PushState(PushStatus.UNSUPPORTED))
                        }
                        failure == null -> forget(removeRemote = false)
                        active == null && (failure is MissingKey || code == 403) ->
                            publish(PushState(PushStatus.UNSUPPORTED))
                        else -> publish(localState().copy(
                            failed = true,
                            reconcile = !enrolling && failure !is RejectedUpdate,
                        ))
                    }
                    null
                }
                if (cleanup != null) revoke(cleanup.revocation(), login)
            }
        }
    }

    private class BundleConflict(val confirmed: Installation) : Exception()
    private class RejectedUpdate : Exception()

    private fun validChoices(alerts: Set<String>, policy: String): Boolean =
        alerts.isNotEmpty() && PushState.types.containsAll(alerts) && policy in PushState.sources

    private fun flags(alerts: Set<String>) = PushState.types.associateWith(alerts::contains)

    private fun random() = ByteArray(32).also(SecureRandom()::nextBytes).toByteString().base64Url().trimEnd('=')
    private class MissingKey : Exception()
}

package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.model.PushSubscription
import kotlinx.coroutines.CoroutineScope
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
) {
    fun updated(response: PushSubscription, fallback: String): Installation {
        check(response.endpoint == endpoint)
        return Installation(session, origin, id, secret, keys, endpoint, vapid,
            response.alerts.filterValues { it }.keys.toSet(), response.policy ?: fallback)
    }
}

internal class PushLogin(val session: String, val api: PushApi, val vapid: String, val standard: Boolean)

internal interface PushDevice {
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
) {
    private val requests = Mutex()
    private var generation = 0L
    private var active = device.load()
    private var rationale = false
    private var attempted = false
    val state = MutableStateFlow(localState())

    private fun localState(): PushState {
        if (relay == null) return PushState(PushStatus.UNAVAILABLE)
        val value = active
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
        rationale = showRationale
        attempted = attempted || requestFinished
        val previous = state.value
        if (previous.status == PushStatus.UNSUPPORTED) return
        val next = localState()
        if (next.permission == PushPermissionAction.GRANTED) attempted = false
        state.value = next.copy(busy = previous.busy, failed = previous.failed)
    }

    @Synchronized
    fun current(id: String): Boolean {
        val value = active ?: return false
        return value.id == id && value.origin == relay?.origin && value.session == device.login()?.session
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
        val item = active
        if (item != null && !current(item.id)) {
            disable()
            return
        }
        if (!state.value.busy) state.value = localState()
        if (item != null) request { login, _, _ ->
            val result = login.api.get()
            if (result?.endpoint == item.endpoint) item.updated(result, item.policy) else null
        }
    }

    @Synchronized
    fun rotate(): Job? {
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
                        if (current(item.id)) state.value = state.value.copy(failed = true)
                    }
                }
            }
        }
    }

    @Synchronized
    fun enable(code: String, alerts: Set<String>, policy: String) {
        if (active != null || !device.permitted() || code.isBlank()) return
        request { login, client, valid ->
            val previous = login.api.get()
            val vapid = login.vapid.ifBlank { previous?.serverKey.orEmpty() }
                .ifBlank { login.api.appVapidPublicKey() }.trimEnd('=')
            if (vapid.isEmpty()) throw MissingKey()
            val id = random()
            val secret = random()
            val keys = WebPushCrypto.generate()
            val token = device.token()
            check(valid() && device.permitted())
            var endpoint: String? = null
            try {
                endpoint = client.put(id, secret, token, vapid, code)
                check(valid() && device.permitted())
                val response = login.api.create(endpoint, keys.p256dh, keys.auth, login.standard, flags(alerts), policy)
                check(response.serverKey.trimEnd('=') == vapid && device.permitted())
                Installation(login.session, client.origin, id, secret, keys, endpoint, vapid, alerts, policy)
                    .updated(response, policy)
            } catch (failure: Exception) {
                runCatching { client.delete(id, secret) }
                if (endpoint != null) removeSubscription(login.api, endpoint)
                throw failure
            }
        }
    }

    @Synchronized
    fun update(alerts: Set<String>, policy: String) {
        val item = active ?: return
        request { login, _, valid ->
            if (login.api.get()?.endpoint != item.endpoint) return@request null
            check(valid())
            item.updated(login.api.update(flags(alerts), policy), policy)
        }
    }

    // Invalidate pending work before returning to Auth. Remote cleanup uses only captured credentials.
    @Synchronized
    fun disable() {
        generation++
        val item = active
        active = null
        if (item != null) device.save(null)
        state.value = localState()
        if (item == null) return
        val login = device.login()?.takeIf { it.session == item.session }
        scope.launch { requests.withLock { revoke(item, login) } }
    }

    private suspend fun revoke(item: Installation, login: PushLogin?) = coroutineScope {
        // A slow relay must not delay the last chance to use the old OAuth token.
        if (item.origin == relay?.origin) launch { runCatching { relay.delete(item.id, item.secret) } }
        if (login != null) removeSubscription(login.api, item.endpoint)
    }

    private suspend fun removeSubscription(api: PushApi, endpoint: String) {
        runCatching { if (api.get()?.endpoint == endpoint) api.delete() }
    }

    // Caller holds the local monitor. Network operations are serialized but never hold that monitor.
    private fun request(work: suspend (PushLogin, RelayClient, () -> Boolean) -> Installation?) {
        val client = relay ?: return
        val login = device.login() ?: return
        if (state.value.busy) return
        val epoch = generation
        fun valid() = synchronized(this) { epoch == generation && device.login()?.session == login.session }
        state.value = localState().copy(busy = true)
        scope.launch {
            requests.withLock {
                if (!valid()) return@withLock
                val result = runCatching { work(login, client, ::valid) }
                val value = result.getOrNull()
                val cleanup = synchronized(this@PushManager) {
                    if (!valid()) return@synchronized value
                    val failure = result.exceptionOrNull()
                    val code = (failure as? TackleException.RemoteServerException)?.code
                    when {
                        failure == null && value != null -> {
                            runCatching { device.save(value) }.onFailure {
                                active = null
                                device.save(null)
                                state.value = localState().copy(failed = true)
                                return@synchronized value
                            }
                            active = value
                            state.value = localState()
                        }
                        code == 401 -> {
                            disable()
                            state.value = PushState(PushStatus.UNSUPPORTED)
                        }
                        failure == null -> disable()
                        active == null && (failure is MissingKey || code == 403) ->
                            state.value = PushState(PushStatus.UNSUPPORTED)
                        else -> state.value = localState().copy(failed = true)
                    }
                    null
                }
                if (cleanup != null) revoke(cleanup, login)
            }
        }
    }

    private fun flags(alerts: Set<String>) = PushState.types.associateWith(alerts::contains)

    private fun random() = ByteArray(32).also(SecureRandom()::nextBytes).toByteString().base64Url().trimEnd('=')
    private class MissingKey : Exception()
}

package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus

/** Activity-scoped launchers. The application manager alone holds the installation and session. */
internal class AndroidPushController(
    private val push: PushManager,
    private val showRationale: () -> Boolean,
    private val launchRequest: () -> Unit,
    private val launchSettings: (channelBlocked: Boolean) -> Unit,
) : PushController {
    private var requesting = false
    override val state get() = push.state

    override fun current(expected: PushState) = push.current(expected)

    override fun dispatch(expected: PushState, action: PushController.() -> Unit) {
        synchronized(push) {
            if (current(expected)) action()
        }
    }

    fun updatePermission(requestFinished: Boolean = false) {
        if (requestFinished) requesting = false
        push.permissionChanged(showRationale(), requestFinished)
    }

    override fun refresh() {
        if (!current(state.value)) return
        updatePermission()
        push.refresh()
    }

    override fun enable(code: String, alerts: Set<String>, policy: String) = push.enable(code, alerts, policy)

    override fun update(alerts: Set<String>, policy: String) = push.update(alerts, policy)

    override fun disable() {
        val displayed = state.value
        if (!displayed.busy && current(displayed) &&
            (displayed.status == PushStatus.ON || displayed.status == PushStatus.BLOCKED)
        ) push.disable()
    }

    override fun permission() {
        val displayed = state.value
        updatePermission()
        if (!requesting && !displayed.busy && displayed.permission.canRequest() && current(displayed) &&
            (displayed.status == PushStatus.PERMISSION || displayed.status == PushStatus.BLOCKED)
        ) {
            requesting = true
            launchRequest()
        }
    }

    override fun openSettings() {
        val displayed = state.value
        updatePermission()
        if (!requesting && !displayed.busy && current(displayed) &&
            (displayed.status == PushStatus.PERMISSION || displayed.status == PushStatus.BLOCKED)
        ) launchSettings(displayed.permission == PushPermissionAction.CHANNEL_SETTINGS)
    }
}

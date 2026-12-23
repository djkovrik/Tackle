package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

// Only hosts with a push implementation expose the settings entry.
@Suppress("CompositionLocalAllowlist")
val LocalPushController = staticCompositionLocalOf<PushController?> { null }

interface PushController {
    val state: StateFlow<PushState>
    fun current(expected: PushState): Boolean = state.value === expected
    fun dispatch(expected: PushState, action: PushController.() -> Unit) {
        if (current(expected)) action()
    }
    fun refresh()
    fun permission()
    fun openSettings()
    fun enable(code: String, alerts: Set<String>, policy: String)
    fun update(alerts: Set<String>, policy: String)
    fun disable()
}

enum class PushStatus { UNAVAILABLE, UNSUPPORTED, PERMISSION, OFF, ON, BLOCKED }

enum class PushPermissionAction { REQUEST, RATIONALE, RETRY, APP_SETTINGS, CHANNEL_SETTINGS, GRANTED }

data class PushState(
    val status: PushStatus,
    val alerts: Set<String> = setOf("mention", "follow", "reblog", "favourite"),
    val policy: String = "all",
    val busy: Boolean = false,
    val failed: Boolean = false,
    val permission: PushPermissionAction = PushPermissionAction.REQUEST,
    val sessionEpoch: Long = 0,
    val revision: Long = 0,
    val reconcile: Boolean = false,
    val conflict: Boolean = false,
) {
    companion object {
        val sources = listOf("all", "followed", "follower", "none")

        // Subscription fields common to all supported server versions.
        val types = listOf(
            "mention", "follow", "reblog", "favourite", "follow_request", "status", "poll", "update", "admin.sign_up", "admin.report",
        )
    }
}

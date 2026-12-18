package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction

internal fun notificationAccess(
    missingRuntimePermission: Boolean,
    appEnabled: Boolean,
    channelBlocked: Boolean,
): PushPermissionAction = when {
    // On Android 13+ the app switch also reads as off before permission has been requested.
    missingRuntimePermission -> PushPermissionAction.REQUEST
    !appEnabled -> PushPermissionAction.APP_SETTINGS
    channelBlocked -> PushPermissionAction.CHANNEL_SETTINGS
    else -> PushPermissionAction.GRANTED
}

internal fun permissionAction(
    access: PushPermissionAction,
    showRationale: Boolean,
    attempted: Boolean,
): PushPermissionAction = when {
    access != PushPermissionAction.REQUEST -> access
    showRationale -> PushPermissionAction.RATIONALE
    // No rationale can mean dismissal or a suppressed prompt. Keep both manual paths available.
    attempted -> PushPermissionAction.RETRY
    else -> PushPermissionAction.REQUEST
}

internal fun PushPermissionAction.canRequest(): Boolean =
    this == PushPermissionAction.REQUEST || this == PushPermissionAction.RATIONALE || this == PushPermissionAction.RETRY

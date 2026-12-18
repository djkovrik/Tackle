package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushSettings
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun previewController(initial: PushState) = object : PushController {
    override val state = MutableStateFlow(initial)
    override fun refresh() = Unit
    override fun permission() = Unit
    override fun openSettings() = Unit
    override fun enable(code: String, alerts: Set<String>, policy: String) = Unit
    override fun update(alerts: Set<String>, policy: String) = Unit
    override fun disable() = Unit
}

@Preview
@Composable
private fun PreviewPushEntry() = ScreenPreview {
    CompositionLocalProvider(LocalPushController provides previewController(PushState(PushStatus.OFF))) {
        val component = NotificationsTabComponentPreview(initialSection = Section.ALERTS)
        MainContent(MainComponentPreview(MainComponent.Child.NotificationsTab(component)))
    }
}

// Dialogs have a separate window, so render the same surface at phone dialog width.
@Composable
private fun PushDialogPreview(state: PushState) = ScreenPreview {
    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
        PushSettings(previewController(state)) {}
    }
}

@Preview
@Composable
private fun PreviewPushSetup() = PushDialogPreview(PushState(PushStatus.OFF))

@Preview
@Composable
private fun PreviewPushActive() = PushDialogPreview(PushState(PushStatus.ON, policy = "followed"))

@Preview
@Composable
private fun PreviewPushBlocked() = PushDialogPreview(PushState(PushStatus.BLOCKED, permission = PushPermissionAction.APP_SETTINGS))

@Preview
@Composable
private fun PreviewPushRationale() = PushDialogPreview(PushState(PushStatus.PERMISSION, permission = PushPermissionAction.RATIONALE))

@Preview
@Composable
private fun PreviewPushUnavailable() = PushDialogPreview(PushState(PushStatus.UNAVAILABLE))

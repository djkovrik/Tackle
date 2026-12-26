package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.notifications.PushCategory
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushDraft
import com.sedsoftware.tackle.compose.ui.notifications.PushPanel
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushPicker
import com.sedsoftware.tackle.compose.ui.notifications.PushPrompt
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val PUSH_WIDTH = 320
private const val PUSH_SCALE = 1.6f
private val inactivePush = PushState(PushStatus.OFF, permission = PushPermissionAction.GRANTED)
private val activePush = PushState(PushStatus.ON, permission = PushPermissionAction.GRANTED)
private val editedPush = PushDraft(PushState.types.toSet(), "followed")
private val permissionRequired = PushState(PushStatus.PERMISSION)
private val blockedPush = PushState(PushStatus.BLOCKED, permission = PushPermissionAction.APP_SETTINGS)
private val rationalePush = permissionRequired.copy(permission = PushPermissionAction.RATIONALE)
private val unavailablePush = PushState(PushStatus.UNAVAILABLE)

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
    CompositionLocalProvider(LocalPushController provides previewController(inactivePush)) {
        val component = NotificationsTabComponentPreview(initialSection = Section.ALERTS)
        MainContent(MainComponentPreview(MainComponent.Child.NotificationsTab(component)))
    }
}

@Composable
private fun PushPreview(narrow: Boolean = true, content: @Composable BoxScope.() -> Unit) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            val density = if (narrow) Density(constraints.maxWidth.toFloat() / PUSH_WIDTH, PUSH_SCALE) else LocalDensity.current
            CompositionLocalProvider(LocalDensity provides density) {
                content()
            }
        }
    }
}

@Composable
private fun PushScreen(
    state: PushState,
    draft: PushDraft = PushDraft(state.alerts, state.policy),
    narrow: Boolean = true,
) = PushPreview(narrow) {
    Surface(Modifier.fillMaxSize()) {
        PushPanel(state, draft)
    }
}

// Render production overlay content in the Paparazzi window.
@Composable
private fun PushChoices(draft: PushDraft) = PushPreview {
    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shape = TackleShapes.sheet) {
        PushPicker(draft)
    }
}

@Composable
private fun PushConfirmation(disable: Boolean) = PushPreview {
    PushPrompt(disable, {}, {})
}

@Preview
@Composable
private fun PreviewPushSetup() = PushScreen(inactivePush, narrow = false)

@Preview
@Composable
private fun PreviewPushActive() = PushScreen(activePush.copy(policy = "followed"), narrow = false)

@Preview
@Composable
private fun PreviewPushBlocked() = PushScreen(blockedPush, narrow = false)

@Preview
@Composable
private fun PreviewPushRationale() = PushScreen(rationalePush, narrow = false)

@Preview
@Composable
private fun PreviewPushUnavailable() = PushScreen(unavailablePush, narrow = false)

@Preview
@Composable
private fun PreviewCandidatePushSetupRu160() = PushScreen(inactivePush)

@Preview
@Composable
private fun PreviewCandidatePushSetupEn160() = PushScreen(inactivePush)

@Preview
@Composable
private fun PreviewCandidatePushActiveRu160() = PushScreen(activePush)

@Preview
@Composable
private fun PreviewCandidatePushActiveEn160() = PushScreen(activePush)

@Preview
@Composable
private fun PreviewCandidatePushPermissionRu160() = PushScreen(permissionRequired)

@Preview
@Composable
private fun PreviewCandidatePushPermissionEn160() = PushScreen(permissionRequired)

@Preview
@Composable
private fun PreviewCandidatePushRationaleRu160() = PushScreen(rationalePush)

@Preview
@Composable
private fun PreviewCandidatePushRationaleEn160() = PushScreen(rationalePush)

@Preview
@Composable
private fun PreviewCandidatePushRetryRu160() = PushScreen(permissionRequired.copy(permission = PushPermissionAction.RETRY))

@Preview
@Composable
private fun PreviewCandidatePushRetryEn160() = PushScreen(permissionRequired.copy(permission = PushPermissionAction.RETRY))

@Preview
@Composable
private fun PreviewCandidatePushAppBlockedRu160() = PushScreen(blockedPush)

@Preview
@Composable
private fun PreviewCandidatePushAppBlockedEn160() = PushScreen(blockedPush)

@Preview
@Composable
private fun PreviewCandidatePushChannelBlockedRu160() =
    PushScreen(blockedPush.copy(permission = PushPermissionAction.CHANNEL_SETTINGS))

@Preview
@Composable
private fun PreviewCandidatePushChannelBlockedEn160() =
    PushScreen(blockedPush.copy(permission = PushPermissionAction.CHANNEL_SETTINGS))

@Preview
@Composable
private fun PreviewCandidatePushChannelOffRu160() =
    PushScreen(permissionRequired.copy(permission = PushPermissionAction.CHANNEL_SETTINGS))

@Preview
@Composable
private fun PreviewCandidatePushChannelOffEn160() =
    PushScreen(permissionRequired.copy(permission = PushPermissionAction.CHANNEL_SETTINGS))

@Preview
@Composable
private fun PreviewCandidatePushUnavailableRu160() = PushScreen(unavailablePush)

@Preview
@Composable
private fun PreviewCandidatePushUnavailableEn160() = PushScreen(unavailablePush)

@Preview
@Composable
private fun PreviewCandidatePushUnsupportedRu160() = PushScreen(PushState(PushStatus.UNSUPPORTED))

@Preview
@Composable
private fun PreviewCandidatePushUnsupportedEn160() = PushScreen(PushState(PushStatus.UNSUPPORTED))

@Preview
@Composable
private fun PreviewCandidatePushDirtyRu160() = PushScreen(activePush, editedPush)

@Preview
@Composable
private fun PreviewCandidatePushDirtyEn160() = PushScreen(activePush, editedPush)

@Preview
@Composable
private fun PreviewCandidatePushNoneRu160() = PushScreen(activePush, editedPush.copy(policy = "none"))

@Preview
@Composable
private fun PreviewCandidatePushNoneEn160() = PushScreen(activePush, editedPush.copy(policy = "none"))

@Preview
@Composable
private fun PreviewCandidatePushSourceRu160() = PushChoices(editedPush.copy(picker = PushCategory.SOURCE))

@Preview
@Composable
private fun PreviewCandidatePushSourceEn160() = PushChoices(editedPush.copy(picker = PushCategory.SOURCE))

@Preview
@Composable
private fun PreviewCandidatePushTypesRu160() =
    PushChoices(editedPush.copy(picker = PushCategory.TYPES, selection = activePush.alerts))

@Preview
@Composable
private fun PreviewCandidatePushTypesEn160() =
    PushChoices(editedPush.copy(picker = PushCategory.TYPES, selection = activePush.alerts))

@Preview
@Composable
private fun PreviewCandidatePushEmptyRu160() =
    PushChoices(editedPush.copy(picker = PushCategory.TYPES, selection = emptySet()))

@Preview
@Composable
private fun PreviewCandidatePushEmptyEn160() =
    PushChoices(editedPush.copy(picker = PushCategory.TYPES, selection = emptySet()))

@Preview
@Composable
private fun PreviewCandidatePushSavingRu160() = PushScreen(activePush.copy(busy = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushSavingEn160() = PushScreen(activePush.copy(busy = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushSaveErrorRu160() = PushScreen(activePush.copy(failed = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushSaveErrorEn160() = PushScreen(activePush.copy(failed = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushEnrollErrorRu160() = PushScreen(inactivePush.copy(failed = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushEnrollErrorEn160() = PushScreen(inactivePush.copy(failed = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushReconcileRu160() = PushScreen(activePush.copy(failed = true, reconcile = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushReconcileEn160() = PushScreen(activePush.copy(failed = true, reconcile = true), editedPush)

@Preview
@Composable
private fun PreviewCandidatePushDisableRu160() = PushConfirmation(disable = true)

@Preview
@Composable
private fun PreviewCandidatePushDisableEn160() = PushConfirmation(disable = true)

@Preview
@Composable
private fun PreviewCandidatePushDiscardRu160() = PushConfirmation(disable = false)

@Preview
@Composable
private fun PreviewCandidatePushDiscardEn160() = PushConfirmation(disable = false)

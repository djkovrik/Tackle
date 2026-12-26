package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.notifications.ClearNotificationsPrompt
import com.sedsoftware.tackle.compose.ui.notifications.NotificationsTabContent
import com.sedsoftware.tackle.compose.ui.notifications.alertCommands
import com.sedsoftware.tackle.compose.ui.notifications.queueCommands
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.integration.AlertRequestsComponentPreview
import com.sedsoftware.tackle.notifications.integration.AlertsComponentPreview
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val weekend = "We’re meeting at the west gate for Saturday’s ride. See you there!".let { text ->
    StatusPreviewStubs.status.copy(account = readers.last(), content = text, contentAsPlainText = text, text = text)
}
private val alerts = listOf(
    Alert("group-a", "37", "favourite", readers.take(2), status = weekend, count = 8, createdAt = "2026-12-10T10:15:00Z"),
    Alert("group-b", "36", "follow_request", listOf(readers[2])),
)
private val requests = listOf(AlertRequest("7", readers.last(), 4, weekend), AlertRequest("8", readers[2], 1))

@Composable
private fun AlertsPreview(
    section: Section = Section.ALERTS,
    feed: AlertsComponent.Model = AlertsComponent.Model(),
    rows: List<Alert> = emptyList(),
    filters: AlertRequestsComponent.Model = AlertRequestsComponent.Model(),
) = ScreenPreview {
    val component = NotificationsTabComponentPreview(
        initialSection = section,
        alerts = AlertsComponentPreview(feed, rows),
        alertRequests = AlertRequestsComponentPreview(filters),
    )
    MainContent(MainComponentPreview(MainComponent.Child.NotificationsTab(component)))
}

@Preview
@Composable
private fun PreviewAlerts() = AlertsPreview(feed = AlertsComponent.Model(unread = 8, hasMore = true), rows = alerts)

@Preview
@Composable
private fun PreviewAlertsDetails() = AlertsPreview(
    feed = AlertsComponent.Model(type = "favourite", detailsKey = "group-a", participants = readers.take(2), hasMoreAccounts = true),
    rows = alerts.take(1),
)

@Preview
@Composable
private fun PreviewAlertsRetry() = AlertsPreview(feed = AlertsComponent.Model(positionFailed = true), rows = alerts.takeLast(1))

@Preview
@Composable
private fun PreviewAlertsError() = AlertsPreview(feed = AlertsComponent.Model(failed = true))

@Preview
@Composable
private fun PreviewAlertsEmpty() = AlertsPreview()

@Preview
@Composable
private fun PreviewAlertsRequests() = AlertsPreview(
    Section.REQUESTS,
    filters = AlertRequestsComponent.Model(items = requests, selected = setOf("7", "8"), hasMore = true),
)

@Preview
@Composable
private fun PreviewAlertsRequestDetails() = AlertsPreview(
    Section.REQUESTS,
    filters = AlertRequestsComponent.Model(items = requests, detail = requests.first()),
)

@Preview
@Composable
private fun PreviewAlertsPending() = AlertsPreview(
    Section.REQUESTS,
    filters = AlertRequestsComponent.Model(accepted = true, mergePending = true),
)

@Preview
@Composable
private fun PreviewAlertsPolicy() = AlertsPreview(
    Section.POLICY,
    filters = AlertRequestsComponent.Model(
        policy = AlertPolicy(AlertRule.ACCEPT, AlertRule.ACCEPT, AlertRule.FILTER, AlertRule.FILTER, AlertRule.DROP),
    ),
)

private enum class AlertsScene { Feed, Queues, Clear, AllMenu, FilteredMenu, Zero, Unknown }

// Render popup contents in the snapshot window after settling, as in the D05.4 catalog.
@Composable
private fun AlertNavigation(scene: AlertsScene) = ScreenPreview {
    val type = when (scene) {
        AlertsScene.Feed -> "quoted_update"
        AlertsScene.FilteredMenu -> "mention"
        else -> null
    }
    val count = when (scene) {
        AlertsScene.Zero -> 0
        AlertsScene.Unknown -> null
        else -> 12
    }
    val model = AlertsComponent.Model(type = type, unread = count)
    val rows = if (type != null) listOf(alerts.last().copy(type = type)) else alerts
    val component = NotificationsTabComponentPreview(initialSection = Section.ALERTS, alerts = AlertsComponentPreview(model, rows))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    when (scene) {
                        AlertsScene.Feed -> NotificationsTabContent(component)
                        AlertsScene.Clear -> ClearNotificationsPrompt({}, {})
                        else -> {
                            val groups = if (scene == AlertsScene.Queues) listOf(queueCommands(component))
                            else alertCommands(component, model, true, if (scene == AlertsScene.AllMenu) ({}) else null) {}
                            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shape = TackleShapes.sheet) {
                                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                    MenuHandle()
                                    MenuRows(scene.name, groups, MenuPresentation.Sheet, {}, {}, focusFirst = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateAlertsFeedRu160() = AlertNavigation(AlertsScene.Feed)

@Preview
@Composable
private fun PreviewCandidateAlertsFeedEn160() = AlertNavigation(AlertsScene.Feed)

@Preview
@Composable
private fun PreviewCandidateAlertsQueuesRu160() = AlertNavigation(AlertsScene.Queues)

@Preview
@Composable
private fun PreviewCandidateAlertsQueuesEn160() = AlertNavigation(AlertsScene.Queues)

@Preview
@Composable
private fun PreviewCandidateAlertsClearRu160() = AlertNavigation(AlertsScene.Clear)

@Preview
@Composable
private fun PreviewCandidateAlertsClearEn160() = AlertNavigation(AlertsScene.Clear)

@Preview
@Composable
private fun PreviewCandidateAlertsAllMenuRu160() = AlertNavigation(AlertsScene.AllMenu)

@Preview
@Composable
private fun PreviewCandidateAlertsAllMenuEn160() = AlertNavigation(AlertsScene.AllMenu)

@Preview
@Composable
private fun PreviewCandidateAlertsFilteredMenuRu160() = AlertNavigation(AlertsScene.FilteredMenu)

@Preview
@Composable
private fun PreviewCandidateAlertsFilteredMenuEn160() = AlertNavigation(AlertsScene.FilteredMenu)

@Preview
@Composable
private fun PreviewCandidateAlertsZeroEn160() = AlertNavigation(AlertsScene.Zero)

@Preview
@Composable
private fun PreviewCandidateAlertsUnknownEn160() = AlertNavigation(AlertsScene.Unknown)

package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.main.MainContent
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

@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_added
import tackle.shared.compose.generated.resources.alerts_all
import tackle.shared.compose.generated.resources.alerts_collection
import tackle.shared.compose.generated.resources.alerts_empty
import tackle.shared.compose.generated.resources.alerts_error
import tackle.shared.compose.generated.resources.alerts_favourite
import tackle.shared.compose.generated.resources.alerts_follow_type
import tackle.shared.compose.generated.resources.alerts_mention
import tackle.shared.compose.generated.resources.alerts_poll
import tackle.shared.compose.generated.resources.alerts_quote
import tackle.shared.compose.generated.resources.alerts_quoted_update
import tackle.shared.compose.generated.resources.alerts_reblog
import tackle.shared.compose.generated.resources.alerts_report
import tackle.shared.compose.generated.resources.alerts_severed
import tackle.shared.compose.generated.resources.alerts_sign_up
import tackle.shared.compose.generated.resources.alerts_status
import tackle.shared.compose.generated.resources.alerts_update
import tackle.shared.compose.generated.resources.alerts_warning
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.home_position_error
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.requests_title

private const val POSITION_SETTLE_MS = 500L

internal val alertTypeLabels = mapOf(
    null to Res.string.alerts_all,
    "mention" to Res.string.alerts_mention,
    "status" to Res.string.alerts_status,
    "reblog" to Res.string.alerts_reblog,
    "follow" to Res.string.alerts_follow_type,
    "follow_request" to Res.string.requests_title,
    "favourite" to Res.string.alerts_favourite,
    "poll" to Res.string.alerts_poll,
    "update" to Res.string.alerts_update,
    "quote" to Res.string.alerts_quote,
    "quoted_update" to Res.string.alerts_quoted_update,
    "added_to_collection" to Res.string.alerts_added,
    "collection_update" to Res.string.alerts_collection,
    "admin.sign_up" to Res.string.alerts_sign_up,
    "admin.report" to Res.string.alerts_report,
    "severed_relationships" to Res.string.alerts_severed,
    "moderation_warning" to Res.string.alerts_warning,
)

@Composable
internal fun AlertsContent(component: AlertsComponent, state: LazyListState) {
    val model by component.model.subscribeAsState()
    val children by component.items.subscribeAsState()
    val alerts = children.items
    key(model.type) {
        if (model.positionFailed) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.home_position_error), Modifier.weight(1f))
                TextButton(component::onRetry, Modifier.testTag("alerts-marker-retry"), enabled = !model.loading) {
                    Text(stringResource(Res.string.common_retry))
                }
            }
        }
        AlertReturnScope { navigation ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("alerts-feed"),
                state = state,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(alerts, key = { _, alert -> alert.key }) { index, alert ->
                    Column(Modifier.fillMaxWidth().testTag("alerts-row-${alert.key}")) {
                        AlertRow(component, alert, model, navigation)
                        HorizontalDivider()
                    }
                    if (index == alerts.lastIndex) AlertsFooter(component, model, false)
                }
                if (alerts.isEmpty()) item { AlertsFooter(component, model, true) }
            }
        }
        ChildItemsLifecycleController(
            items = component.items,
            lazyListState = state,
            forwardPreloadCount = 1,
            backwardPreloadCount = 1,
            itemIndexConverter = { it },
        )
        if (model.type == null) AlertPosition(component, state, model.restoreKey, alerts)
    }
}

@Composable
private fun AlertPosition(component: AlertsComponent, state: LazyListState, target: String?, alerts: List<Alert>) {
    LaunchedEffect(component, target, alerts) {
        if (target != null) {
            val index = alerts.indexOfFirst { it.key == target }
            if (index >= 0) {
                state.scrollToItem(index)
                component.onRestored()
            }
        } else {
            // Ignore first layout, including a restored anchor clamped by the bottom of a short page.
            snapshotFlow {
                val top = state.layoutInfo.visibleItemsInfo.firstOrNull()
                // A filter switch can leave the previous layout visible until the next measure.
                if (state.isScrollInProgress || top == null) null else alerts.getOrNull(top.index)?.key?.takeIf { it == top.key }
            }.dropWhile { it == null }.drop(1).collectLatest { key ->
                if (key != null) {
                    delay(POSITION_SETTLE_MS)
                    component.onPositionChanged(key)
                }
            }
        }
    }
}

@Composable
private fun AlertsFooter(component: AlertsComponent, model: Model, empty: Boolean) {
    when {
        model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
        model.failed -> Retry(stringResource(Res.string.alerts_error), component::onRetry, enabled = true)
        model.hasMore -> TextButton(component::onLoadMore, Modifier.testTag("alerts-more")) {
            Text(stringResource(Res.string.reactions_load_more))
        }
        empty -> Text(stringResource(Res.string.alerts_empty), Modifier.padding(20.dp))
    }
}

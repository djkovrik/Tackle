package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section

@OptIn(ExperimentalDecomposeApi::class)
@Composable
internal fun NotificationsTabContent(component: NotificationsTabComponent, modifier: Modifier = Modifier) = key(component) {
    val section by component.section.subscribeAsState()
    val model by component.alerts.model.subscribeAsState()
    val rows by component.alerts.items.subscribeAsState()
    // Keep the keyed LazyListState alive while another section owns the viewport.
    val feed = key(model.type) {
        rememberSaveable(saver = alertPosition(rows.items)) { LazyListState() }
    }
    val sections = rememberSaveableStateHolder()
    var previous by remember { mutableStateOf(Section.ALERTS) }
    val back = { component.onSectionClick(Section.ALERTS) }
    val keys = if (section == Section.ALERTS || section == Section.FOLLOW) Modifier else Modifier.featureBack(back)
    Column(modifier.fillMaxSize().statusBarsPadding().then(keys)) {
        sections.SaveableStateProvider(section.name) {
            when (section) {
                Section.ALERTS -> {
                    MulberryTheme {
                        AlertsToolbar(component, model, rows.items.isNotEmpty(), previous)
                        AlertsContent(component.alerts, feed)
                    }
                }
                Section.REQUESTS -> AlertRequestsContent(component.alertRequests, back)
                Section.POLICY -> AlertPolicyContent(component.alertRequests, back)
                Section.FOLLOW -> FollowRequestsContent(component)
            }
        }
    }
    SideEffect { previous = section }
}

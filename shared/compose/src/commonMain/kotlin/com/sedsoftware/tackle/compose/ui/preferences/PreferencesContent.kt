package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.preferences_clear
import tackle.shared.compose.generated.resources.preferences_clear_failed
import tackle.shared.compose.generated.resources.preferences_clear_retry
import tackle.shared.compose.generated.resources.preferences_cleared
import tackle.shared.compose.generated.resources.preferences_clearing
import tackle.shared.compose.generated.resources.preferences_details
import tackle.shared.compose.generated.resources.preferences_load_failed
import tackle.shared.compose.generated.resources.preferences_loading
import tackle.shared.compose.generated.resources.preferences_refresh
import tackle.shared.compose.generated.resources.preferences_storage
import tackle.shared.compose.generated.resources.preferences_storage_details
import tackle.shared.compose.generated.resources.preferences_title
import tackle.shared.compose.generated.resources.preferences_use_server
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun PreferencesContent(component: PreferencesComponent, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        titleResource = Res.string.preferences_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = onBack,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ServerPreferences(model, component)
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                ImageCache(model, component::onClearCache)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun ServerPreferences(model: Model, component: PreferencesComponent) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(model.accountLabel)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = model.useServerPreferences,
                role = Role.Switch,
                onValueChange = component::onUseServerPreferencesChange,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.preferences_use_server), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = model.useServerPreferences, onCheckedChange = null)
        }
        Text(
            text = stringResource(Res.string.preferences_details),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (model.loadFailed) StatusMessage(Res.string.preferences_load_failed, failed = true)
        ActionButton(
            busy = model.loading,
            progress = Res.string.preferences_loading,
            label = if (model.loadFailed) Res.string.common_retry else Res.string.preferences_refresh,
            onClick = component::onRefresh,
        )
    }
}

@Composable
private fun ImageCache(model: Model, onClearCache: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(Res.string.preferences_storage))
        Text(
            text = stringResource(Res.string.preferences_storage_details),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            model.clearFailed -> StatusMessage(Res.string.preferences_clear_failed, failed = true)
            model.cleared -> StatusMessage(Res.string.preferences_cleared, failed = false)
        }
        ActionButton(
            busy = model.clearing,
            progress = Res.string.preferences_clearing,
            label = if (model.clearFailed) Res.string.preferences_clear_retry else Res.string.preferences_clear,
            onClick = onClearCache,
        )
    }
}

@Composable
private fun ActionButton(busy: Boolean, progress: StringResource, label: StringResource, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = !busy) {
        if (busy) {
            StatusMessage(progress, failed = false)
        } else {
            Text(stringResource(label))
        }
    }
}

@Composable
private fun StatusMessage(message: StringResource, failed: Boolean) {
    Text(
        text = stringResource(message),
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

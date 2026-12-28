package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.preferences_session
import tackle.shared.compose.generated.resources.preferences_account
import tackle.shared.compose.generated.resources.preferences_cache_summary
import tackle.shared.compose.generated.resources.preferences_clear
import tackle.shared.compose.generated.resources.preferences_clear_failed
import tackle.shared.compose.generated.resources.preferences_clear_retry
import tackle.shared.compose.generated.resources.preferences_cleared
import tackle.shared.compose.generated.resources.preferences_clearing
import tackle.shared.compose.generated.resources.preferences_confirm
import tackle.shared.compose.generated.resources.preferences_confirm_title
import tackle.shared.compose.generated.resources.preferences_details
import tackle.shared.compose.generated.resources.preferences_device
import tackle.shared.compose.generated.resources.preferences_load_failed
import tackle.shared.compose.generated.resources.preferences_loading
import tackle.shared.compose.generated.resources.preferences_refresh
import tackle.shared.compose.generated.resources.preferences_storage
import tackle.shared.compose.generated.resources.preferences_storage_details
import tackle.shared.compose.generated.resources.privacy_title
import tackle.shared.compose.generated.resources.preferences_title
import tackle.shared.compose.generated.resources.preferences_use_server
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun PreferencesContent(
    component: PreferencesComponent,
    isCurrent: () -> Boolean = { true },
    onPrivacy: () -> Unit = {},
    onBack: () -> Unit,
) = MulberryTheme {
    key(component) {
        val model by component.model.subscribeAsState()
        val back = { if (isCurrent()) onBack() }
        TackleScreenLayout(
            modifier = Modifier.featureBack(back),
            topBar = { PreferencesHeader(stringResource(Res.string.preferences_title), back) },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (model.expiredSession) {
                        Text(stringResource(Res.string.preferences_session), Modifier.padding(16.dp).testTag("preferences.expired"))
                    } else {
                        ServerPreferences(model, component, isCurrent)
                        HorizontalDivider()
                        MulberryButton(
                            stringResource(Res.string.privacy_title), { if (isCurrent()) onPrivacy() },
                            Modifier.padding(16.dp).testTag("preferences.privacy"),
                            priority = ButtonPriority.Text, trailingIcon = AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreferencesHeader(title: String, back: () -> Unit, focus: CacheFocus? = null) {
    val description = stringResource(Res.string.status_content_description_back)
    Column {
        Row(Modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, (focus?.other ?: Modifier).testTag("preferences.back").semantics { contentDescription = description }) {
                AtlasGlyph(AtlasIcon.EDITOR_BACK)
            }
            BoxWithConstraints(Modifier.weight(1f).padding(6.dp)) {
                val type = MaterialTheme.typography
                val measurer = rememberTextMeasurer()
                val words = title.split(' ')
                val style = listOf(type.titleLarge, type.titleMedium).firstOrNull { candidate ->
                    words.all { measurer.measure(it, candidate).size.width <= constraints.maxWidth }
                } ?: type.titleSmall
                Text(title, Modifier.semantics { heading() }, style = style)
            }
        }
        HorizontalDivider()
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text, Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ServerPreferences(model: Model, component: PreferencesComponent, isCurrent: () -> Boolean) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(stringResource(Res.string.preferences_account))
        Text(model.accountLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MulberryChoice(
            stringResource(Res.string.preferences_use_server), ChoiceKind.Switch, model.useServerPreferences,
            { if (isCurrent()) component.onUseServerPreferencesChange(it) }, Modifier.testTag("preferences.toggle"),
            supportingText = stringResource(Res.string.preferences_details),
        )
        if (model.loadFailed) StatusMessage(stringResource(Res.string.preferences_load_failed), "preferences.error", true)
        val label = when {
            model.loading -> Res.string.preferences_loading
            model.loadFailed -> Res.string.common_retry
            else -> Res.string.preferences_refresh
        }
        val tag = when {
            model.loading -> "preferences.loading"
            model.loadFailed -> "preferences.loadRetry"
            else -> "preferences.ready"
        }
        MulberryButton(
            stringResource(label), { if (isCurrent()) component.onRefresh() },
            Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Polite },
            priority = ButtonPriority.Text, enabled = !model.loading,
        )
    }
}

internal class CacheFocus {
    var restore = false
    val other = Modifier.onFocusChanged { if (it.isFocused) restore = false }
}

@Composable
internal fun ImageCache(
    model: Model,
    focus: CacheFocus = remember { CacheFocus() },
    size: String? = null,
    onClearCache: () -> Unit,
) {
    val origin = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(stringResource(Res.string.preferences_device))
        Text(size ?: stringResource(Res.string.preferences_storage), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(Res.string.preferences_cache_summary),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            model.clearFailed -> StatusMessage(stringResource(Res.string.preferences_clear_failed), "preferences.failed", true)
            model.cleared -> StatusMessage(stringResource(Res.string.preferences_cleared), "preferences.cleared", false)
        }
        val label = when {
            model.clearing -> Res.string.preferences_clearing
            model.clearFailed -> Res.string.preferences_clear_retry
            else -> Res.string.preferences_clear
        }
        MulberryButton(
            stringResource(label), onClearCache,
            Modifier.focusRequester(origin).testTag(if (model.clearing) "preferences.clearing" else "preferences.clear")
                .semantics { liveRegion = LiveRegionMode.Polite },
            priority = ButtonPriority.Text, enabled = !model.clearing,
        )
    }
    LaunchedEffect(model.confirmation, model.clearing) {
        if (model.confirmation != null) {
            focus.restore = true
        } else if (!model.clearing && focus.restore) {
            withFrameNanos { }
            if (focus.restore) origin.requestFocus()
            focus.restore = false
        }
    }
}

@Composable
private fun StatusMessage(message: String, tag: String, failed: Boolean) {
    Text(
        message, Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Polite },
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CachePrompt(onCancel: () -> Unit, onConfirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 432.dp).padding(16.dp).featureBack(onCancel), shape = TackleShapes.media) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(Res.string.preferences_confirm_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(Res.string.preferences_storage_details), style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), onCancel,
                    Modifier.focusRequester(focus).testTag("preferences.cancel"), priority = ButtonPriority.Text,
                )
                MulberryButton(stringResource(Res.string.preferences_confirm), onConfirm, Modifier.testTag("preferences.confirm"))
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

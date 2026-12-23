package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Confirmation
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.moderation_all_accounts
import tackle.shared.compose.generated.resources.moderation_block
import tackle.shared.compose.generated.resources.moderation_block_detail
import tackle.shared.compose.generated.resources.moderation_block_domain
import tackle.shared.compose.generated.resources.moderation_check
import tackle.shared.compose.generated.resources.moderation_domain_detail
import tackle.shared.compose.generated.resources.moderation_load_error
import tackle.shared.compose.generated.resources.moderation_muting
import tackle.shared.compose.generated.resources.moderation_off
import tackle.shared.compose.generated.resources.moderation_only_account
import tackle.shared.compose.generated.resources.moderation_posts_notifications
import tackle.shared.compose.generated.resources.moderation_posts_only
import tackle.shared.compose.generated.resources.moderation_report
import tackle.shared.compose.generated.resources.moderation_restrictions
import tackle.shared.compose.generated.resources.moderation_safety
import tackle.shared.compose.generated.resources.moderation_save_error
import tackle.shared.compose.generated.resources.moderation_saved
import tackle.shared.compose.generated.resources.moderation_sent
import tackle.shared.compose.generated.resources.moderation_session
import tackle.shared.compose.generated.resources.moderation_unblock
import tackle.shared.compose.generated.resources.moderation_unblock_detail
import tackle.shared.compose.generated.resources.moderation_unblock_domain
import tackle.shared.compose.generated.resources.moderation_undomain_detail
import tackle.shared.compose.generated.resources.moderation_unmute
import tackle.shared.compose.generated.resources.moderation_unmute_detail
import tackle.shared.compose.generated.resources.report_read_error
import tackle.shared.compose.generated.resources.report_retry_read
import tackle.shared.compose.generated.resources.status_content_description_back

internal class ModerationEvents(private val component: ModerationComponent, val model: Model) {
    var mounted = true
    val enabled get() = !model.busy && model.uncertain == null && model.confirmation == null && model.report?.modal != true

    // An IME can send several replacements before the next composition.
    fun comment(value: String) {
        val current = component.model.value
        if (!mounted || current.reportId != model.reportId || current.report == null) return
        if (component.accepts(current)) component.onComment(value)
    }

    fun perform(action: ModerationComponent.() -> Unit) {
        if (mounted && component.accepts(model) && !model.busy) component.action()
    }
}

@Composable
internal fun Restrictions(component: ModerationComponent, model: Model, onBack: () -> Unit) = MulberryTheme {
    val events = remember(component, model) { ModerationEvents(component, model) }
    DisposableEffect(events) { onDispose { events.mounted = false } }
    val prompt = model.confirmation
    val navigate: () -> Unit = {
        if (model.expiredSession) {
            if (events.mounted && component.canNavigate && component.model.value === model) onBack()
        } else events.perform {
            if (prompt != null) onCancel(prompt) else onBack()
        }
    }
    TackleScreenLayout(
        modifier = Modifier.featureBack(navigate),
        topBar = {
            val back = stringResource(Res.string.status_content_description_back)
            Row(Modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(navigate, Modifier.testTag("moderation-back").semantics { contentDescription = back }) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                Text(
                    stringResource(if (model.handle == null) Res.string.moderation_restrictions else Res.string.moderation_safety),
                    Modifier.weight(1f).testTag("moderation-title").semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                HorizontalDivider()
                when {
                    model.expiredSession -> Text(stringResource(Res.string.moderation_session), Modifier.padding(TackleSpacing.screenEdge))
                    model.handle == null -> ModerationLists(events)
                    else -> ModerationActions(events)
                }
            }
        }
    }
    if (prompt != null) Dialog(onDismissRequest = navigate) {
        ModerationPrompt(prompt, navigate) { events.perform { onConfirm(prompt) } }
    }
}

private fun Action.sameControl(restore: Action?): Boolean = when (this) {
    Action.BLOCK, Action.UNBLOCK -> restore == Action.BLOCK || restore == Action.UNBLOCK
    Action.BLOCK_DOMAIN, Action.UNBLOCK_DOMAIN -> restore == Action.BLOCK_DOMAIN || restore == Action.UNBLOCK_DOMAIN
    else -> restore == this
}

@Composable
private fun ModerationActions(events: ModerationEvents) {
    val model = events.model
    val flags = model.relationship
    val edge = TackleSpacing.screenEdge
    val origin = remember { FocusRequester() }
    var restore by remember { mutableStateOf<Action?>(null) }
    fun trigger(action: Action): Modifier =
        if (action.sameControl(restore)) Modifier.focusRequester(origin) else Modifier

    fun choose(action: Action) = events.perform {
        restore = action
        onAction(action)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("@${model.handle}", Modifier.padding(edge).testTag("moderation-handle"), style = MaterialTheme.typography.titleMedium)
        HorizontalDivider()
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (model.reportSent || model.feedback == Feedback.SAVED) {
            val message = if (model.reportSent) Res.string.moderation_sent else Res.string.moderation_saved
            val tag = if (model.reportSent) {
                val result = remember { FocusRequester() }
                LaunchedEffect(flags != null) { result.requestFocus() }
                Modifier.testTag("moderation-sent").focusRequester(result).focusable()
            } else Modifier
            Text(stringResource(message), tag.padding(edge).semantics { liveRegion = LiveRegionMode.Polite })
        }
        when {
            model.uncertain != null -> ModerationRetry(events)
            flags == null -> if (!model.busy) ModerationRetry(events)
            else -> {
                val selected = when {
                    !flags.muting -> Action.UNMUTE
                    flags.mutingNotifications -> Action.MUTE_WITH_NOTIFICATIONS
                    else -> Action.MUTE
                }
                MutingRows(selected, events.enabled, ::trigger, ::choose)
                val account = if (flags.blocking) Action.UNBLOCK else Action.BLOCK
                BlockAction(account, null, events.enabled, ::trigger) { choose(account) }
                model.domain?.let {
                    val domain = if (flags.domainBlocking) Action.UNBLOCK_DOMAIN else Action.BLOCK_DOMAIN
                    BlockAction(domain, it, events.enabled, ::trigger) { choose(domain) }
                }
                LaunchedEffect(model) {
                    if (events.enabled && restore != null) {
                        withFrameNanos { }
                        origin.requestFocus()
                        restore = null
                    }
                }
            }
        }
        HorizontalDivider()
        ModerationButton(
            stringResource(Res.string.moderation_report),
            Modifier.padding(horizontal = edge).fillMaxWidth().testTag("moderation-report"),
            enabled = events.enabled && !model.reportSent,
        ) { events.perform { onOpenReport() } }
    }
}

@Composable
private fun MutingRows(selected: Action, enabled: Boolean, trigger: (Action) -> Modifier, choose: (Action) -> Unit) {
    val edge = TackleSpacing.screenEdge
    Column(Modifier.selectableGroup().padding(horizontal = edge, vertical = 8.dp)) {
        Text(
            stringResource(Res.string.moderation_muting), Modifier.padding(vertical = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(Action.UNMUTE, Action.MUTE, Action.MUTE_WITH_NOTIFICATIONS).forEach { action ->
            Row(
                trigger(action).fillMaxWidth().testTag("moderation-$action")
                    .focusProperties { canFocus = enabled }.selectable(selected == action, enabled, Role.RadioButton) {
                        if (action != selected) choose(action)
                    }.tackleActionSize().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected == action, onClick = null, enabled = enabled)
                val label = when (action) {
                    Action.UNMUTE -> Res.string.moderation_off
                    Action.MUTE -> Res.string.moderation_posts_only
                    else -> Res.string.moderation_posts_notifications
                }
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun BlockAction(action: Action, domain: String?, enabled: Boolean, trigger: (Action) -> Modifier, click: () -> Unit) {
    HorizontalDivider()
    Column(Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp)) {
        if (domain != null) Text(domain, style = MaterialTheme.typography.titleSmall)
        ModerationButton(
            stringResource(action.label()), trigger(action).fillMaxWidth().testTag("moderation-$action"), enabled, action.danger(), click,
        )
        Text(
            stringResource(if (domain == null) Res.string.moderation_only_account else Res.string.moderation_all_accounts),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ModerationButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    click: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Text(
        label, modifier.focusProperties { canFocus = enabled }
            .clickable(enabled = enabled, role = Role.Button, onClick = click).tackleActionSize().padding(vertical = 10.dp),
        style = MaterialTheme.typography.labelLarge,
        color = when {
            !enabled -> colors.onSurfaceVariant
            danger -> colors.error
            else -> colors.primary
        },
    )
}

@Composable
internal fun ModerationRetry(events: ModerationEvents) {
    val uncertain = events.model.uncertain
    val (error, retry) = when {
        uncertain != null -> Res.string.moderation_save_error to Res.string.moderation_check
        events.model.needsRelationship -> Res.string.report_read_error to Res.string.report_retry_read
        else -> Res.string.moderation_load_error to Res.string.common_retry
    }
    Column(Modifier.padding(TackleSpacing.screenEdge)) {
        if (uncertain != null) Text(uncertain.target, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(error),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error,
        )
        ModerationButton(
            stringResource(retry),
            Modifier.testTag(if (uncertain == null) "moderation-retry" else "moderation-check"),
            enabled = !events.model.busy,
        ) { events.perform { onRetry() } }
    }
}

private fun Action.danger() = this == Action.BLOCK || this == Action.BLOCK_DOMAIN

internal fun Action.label(): StringResource = when (this) {
    Action.UNMUTE -> Res.string.moderation_unmute
    Action.BLOCK -> Res.string.moderation_block
    Action.UNBLOCK -> Res.string.moderation_unblock
    Action.BLOCK_DOMAIN -> Res.string.moderation_block_domain
    Action.UNBLOCK_DOMAIN -> Res.string.moderation_unblock_domain
    else -> error("Mute options apply immediately")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModerationPrompt(prompt: Confirmation, cancel: () -> Unit, confirm: () -> Unit) {
    val detail = when (prompt.action) {
        Action.UNMUTE -> Res.string.moderation_unmute_detail
        Action.BLOCK -> Res.string.moderation_block_detail
        Action.UNBLOCK -> Res.string.moderation_unblock_detail
        Action.BLOCK_DOMAIN -> Res.string.moderation_domain_detail
        Action.UNBLOCK_DOMAIN -> Res.string.moderation_undomain_detail
        else -> return
    }
    Surface(shape = TackleShapes.media) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val title = stringResource(prompt.action.label())
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(prompt.target)
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.End)) {
                ModerationButton(stringResource(Res.string.common_cancel), Modifier.testTag("moderation-cancel"), click = cancel)
                ModerationButton(title, Modifier.testTag("moderation-confirm"), danger = prompt.action.danger(), click = confirm)
            }
        }
    }
}

package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.filters_account
import tackle.shared.compose.generated.resources.filters_blur
import tackle.shared.compose.generated.resources.filters_change_failed
import tackle.shared.compose.generated.resources.filters_check_hint
import tackle.shared.compose.generated.resources.filters_day
import tackle.shared.compose.generated.resources.filters_hide
import tackle.shared.compose.generated.resources.filters_home
import tackle.shared.compose.generated.resources.filters_hour
import tackle.shared.compose.generated.resources.filters_keep
import tackle.shared.compose.generated.resources.filters_never
import tackle.shared.compose.generated.resources.filters_notifications
import tackle.shared.compose.generated.resources.filters_public
import tackle.shared.compose.generated.resources.filters_thread
import tackle.shared.compose.generated.resources.filters_unsupported
import tackle.shared.compose.generated.resources.filters_warn
import tackle.shared.compose.generated.resources.filters_week
import tackle.shared.compose.generated.resources.profile_discard
import tackle.shared.compose.generated.resources.profile_discard_action

@Composable
internal fun FiltersContent(component: FiltersComponent, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    val browser = rememberFilterBrowser(component, model)
    val draft = model.draft
    if (draft !is Draft.Group) FilterBrowser(component, model, browser, onBack)
    if (draft == null) return

    MulberryTheme {
        key(component, model.editorId) {
            val actions = remember(model) { EditorActions(component, model) }
            DisposableEffect(actions) { onDispose { actions.mounted = false } }
            when (draft) {
                is Draft.Group -> GroupForm(model, draft, actions)
                else -> RuleOverlay(model, actions)
            }
            if (model.confirmDiscard) {
                FilterConfirmation(stringResource(Res.string.profile_discard), Res.string.profile_discard_action, actions::discard)
            }
        }
    }
}

// A retained click belongs to one render. Text input may send several changes before the next frame.
internal class EditorActions(private val component: FiltersComponent, private val model: Model) {
    var mounted = true

    private fun current() = mounted && component.canNavigate() && component.model.value === model

    fun active() = current() && !model.busy && !model.confirmDiscard

    fun back() {
        if (active()) component.onBack()
    }

    fun discard(confirm: Boolean) {
        if (current() && model.confirmDiscard) component.onDiscard(confirm)
    }

    fun save() {
        if (active() && model.canSave) component.onSave()
    }

    fun edit(draft: Draft) {
        if (active() && !model.needsCheck) component.onEdit(draft)
    }

    fun updateGroup(change: (Draft.Group) -> Draft.Group) = update { if (it is Draft.Group) change(it) else it }

    fun update(change: (Draft) -> Draft) {
        val current = component.model.value
        if (!mounted || !component.canNavigate()) return
        if (current.editorId != model.editorId || current.requestNumber != model.requestNumber) return
        if (!current.busy && !current.confirmDiscard && !current.needsCheck) current.draft?.let { component.onEdit(change(it)) }
    }
}

@Composable
internal fun EditorFeedback(model: Model) {
    if (model.busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (model.failed || model.needsCheck) {
        Text(
            stringResource(if (model.needsCheck) Res.string.filters_check_hint else Res.string.filters_change_failed),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun FilterConfirmation(title: String, action: StringResource, decide: (Boolean) -> Unit) {
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    val finish: (Boolean) -> Unit = { confirmed ->
        if (active) {
            active = false
            decide(confirmed)
        }
    }
    AlertDialog(
        onDismissRequest = { finish(false) },
        text = { Text(title) },
        confirmButton = { TextButton(onClick = { finish(true) }) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = { finish(false) }) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

internal fun FilterAction.label(): StringResource = when (this) {
    FilterAction.WARN -> Res.string.filters_warn
    FilterAction.HIDE -> Res.string.filters_hide
    FilterAction.BLUR -> Res.string.filters_blur
    FilterAction.UNKNOWN -> Res.string.filters_unsupported
}

internal fun FilterContext.label(): StringResource = when (this) {
    FilterContext.HOME -> Res.string.filters_home
    FilterContext.PUBLIC -> Res.string.filters_public
    FilterContext.ACCOUNT -> Res.string.filters_account
    FilterContext.THREAD -> Res.string.filters_thread
    FilterContext.NOTIFICATIONS -> Res.string.filters_notifications
    FilterContext.UNKNOWN -> Res.string.filters_unsupported
}

internal fun Expiry.label(): StringResource = when (this) {
    Expiry.KEEP -> Res.string.filters_keep
    Expiry.NEVER -> Res.string.filters_never
    Expiry.HOUR -> Res.string.filters_hour
    Expiry.DAY -> Res.string.filters_day
    Expiry.WEEK -> Res.string.filters_week
}

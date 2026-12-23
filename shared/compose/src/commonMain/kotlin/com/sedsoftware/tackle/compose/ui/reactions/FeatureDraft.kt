package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.feature_open_address
import tackle.shared.compose.generated.resources.feature_open_tag
import tackle.shared.compose.generated.resources.feature_uncertain
import tackle.shared.compose.generated.resources.featured_add
import tackle.shared.compose.generated.resources.featured_change_error
import tackle.shared.compose.generated.resources.featured_follow
import tackle.shared.compose.generated.resources.featured_tag
import tackle.shared.compose.generated.resources.profile_address

// Draft text belongs to the component so switching routes and Desktop close can observe pending edits.
internal class FeatureDraft {
    val editor = FocusRequester()
    var focusId by mutableStateOf<String?>(null)
    var focusEditor by mutableStateOf(false)
    var focusRetry by mutableStateOf(false)
}

internal fun Modifier.featureBack(back: () -> Unit) = onPreviewKeyEvent {
    if (it.key == Key.Escape) {
        if (it.type == KeyEventType.KeyUp) back()
        true
    } else false
}

internal data class FeatureInputState(
    val text: String,
    val tag: Boolean,
    val adding: Boolean,
    val enabled: Boolean,
    val busy: Boolean,
    val submitting: Boolean,
    val failureCount: Int,
    val failed: Boolean,
    val checking: Boolean,
    val validation: StringResource?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeatureInput(
    draft: FeatureDraft,
    state: FeatureInputState,
    open: () -> Unit,
    cancel: () -> Unit,
    edit: (String) -> Unit,
    submit: () -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    val anchor = Modifier.focusRequester(draft.editor)
    if (draft.focusEditor && state.enabled) LaunchedEffect(state.adding) {
        withFrameNanos { }
        draft.editor.requestFocus()
        draft.focusEditor = false
    }
    if (!state.adding) {
        Row(
            anchor.fillMaxWidth().testTag("feature.open")
                .clickable(enabled = state.enabled, role = Role.Button, onClick = open)
                .tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            AtlasGlyph(AtlasIcon.EDITOR_ADD, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
            Text(
                stringResource(if (state.tag) Res.string.feature_open_tag else Res.string.feature_open_address),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
    } else {
        val retry = remember { FocusRequester() }
        val valid = state.enabled && (state.failed || state.validation == null)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MulberryTextField(
                value = state.text,
                onValueChange = edit,
                label = stringResource(if (state.tag) Res.string.featured_tag else Res.string.profile_address),
                modifier = anchor.testTag("feature.input"),
                readOnly = state.busy,
                errorMessage = state.validation?.takeIf { state.tag && state.text.isNotEmpty() }?.let { stringResource(it) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid && !state.failed) submit() }),
            )
            if (!state.tag) {
                Text(
                    stringResource(Res.string.featured_follow), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.failed) FeatureError(state.checking)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel),
                    cancel,
                    size = ButtonSize.Compact, priority = ButtonPriority.Text, enabled = !state.busy,
                )
                key(state.failed, state.checking, state.failureCount, state.text) {
                    MulberryButton(
                        stringResource(if (state.failed) Res.string.common_retry else Res.string.featured_add), submit,
                        Modifier.focusRequester(retry).testTag(if (state.failed) "feature.retry" else "feature.submit"),
                        size = ButtonSize.Compact, enabled = valid, loading = state.submitting,
                    )
                }
            }
        }
        if (state.failed && valid && draft.focusRetry) LaunchedEffect(state.checking, state.failureCount) {
            withFrameNanos { }
            retry.requestFocus()
            draft.focusRetry = false
        }
    }
    HorizontalDivider()
}

@Composable
internal fun FeatureError(checking: Boolean) {
    Text(
        stringResource(if (checking) Res.string.feature_uncertain else Res.string.featured_change_error),
        Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun rememberFeatureFocus(draft: FeatureDraft, id: String): FocusRequester {
    val focus = remember { FocusRequester() }
    if (draft.focusId == id) LaunchedEffect(id) {
        withFrameNanos { }
        focus.requestFocus()
        draft.focusId = null
    }
    return focus
}

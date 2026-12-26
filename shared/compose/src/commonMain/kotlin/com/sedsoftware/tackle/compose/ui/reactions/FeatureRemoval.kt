package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.feature_address_detail
import tackle.shared.compose.generated.resources.feature_remove
import tackle.shared.compose.generated.resources.feature_remove_address
import tackle.shared.compose.generated.resources.feature_remove_tag
import tackle.shared.compose.generated.resources.feature_tag_detail

internal data class FeatureRemoval(
    val name: String,
    val tag: Boolean,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val checking: Boolean = false,
    val failureCount: Int = 0,
)

@Composable
internal fun FeatureRemovalDialog(removal: FeatureRemoval, cancel: () -> Unit, confirm: () -> Unit) {
    val dismiss = { if (!removal.busy) cancel() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FeatureRemovalCard(removal, dismiss, confirm, interactive = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeatureRemovalCard(removal: FeatureRemoval, cancel: () -> Unit, confirm: () -> Unit, interactive: Boolean) {
    val stay = remember { FocusRequester() }
    val action = remember { FocusRequester() }
    if (interactive && !removal.busy) LaunchedEffect(removal) {
        withFrameNanos { }
        if (removal.failed) action.requestFocus() else stay.requestFocus()
    }
    Surface(Modifier.padding(16.dp).widthIn(max = 320.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            Modifier.featureBack(cancel).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val title = if (removal.tag) stringResource(Res.string.feature_remove_tag, removal.name)
            else stringResource(Res.string.feature_remove_address)
            val detail = if (removal.tag) stringResource(Res.string.feature_tag_detail)
            else stringResource(Res.string.feature_address_detail, removal.name)
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
            if (removal.failed) FeatureError(removal.checking)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), cancel, Modifier.focusRequester(stay).testTag("feature.cancel"),
                    ButtonSize.Compact, ButtonPriority.Text, enabled = !removal.busy,
                )
                key(removal) {
                    MulberryButton(
                        stringResource(if (removal.failed) Res.string.common_retry else Res.string.feature_remove),
                        confirm, Modifier.focusRequester(action).testTag(if (removal.failed) "feature.retry" else "feature.confirm"),
                        ButtonSize.Compact, if (removal.checking) ButtonPriority.Text else ButtonPriority.DestructiveText,
                        loading = removal.busy,
                    )
                }
            }
        }
    }
}

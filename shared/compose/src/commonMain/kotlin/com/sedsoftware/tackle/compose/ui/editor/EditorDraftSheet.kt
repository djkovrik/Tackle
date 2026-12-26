package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.contentDescription
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_warning_body
import tackle.shared.compose.generated.resources.editor_warning_disable
import tackle.shared.compose.generated.resources.editor_warning_keep
import tackle.shared.compose.generated.resources.editor_warning_title

@Composable
internal fun EditorDraftDialog(dismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().pointerInput(dismiss) { detectTapGestures { dismiss() } })
            content()
        }
    }
}

@Composable
internal fun EditorDraftSheet(
    title: String,
    dismiss: () -> Unit,
    closeLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.widthIn(max = sheetMaxWidth(desktopMax = 560.dp)).fillMaxWidth().semantics { paneTitle = title }
            .onPreviewKeyEvent {
                if (it.key == Key.Escape || it.key == Key.Back) {
                    if (it.type == KeyEventType.KeyUp) dismiss()
                    true
                } else false
            },
        shape = TackleShapes.sheet,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            if (closeLabel == null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(dismiss, Modifier.tackleActionSize().semantics { contentDescription = closeLabel }) {
                        AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL)
                    }
                }
            }
            content()
        }
    }
}

@Composable
internal fun WarningDecision(decide: (Boolean) -> Unit) {
    val keep = remember { FocusRequester() }
    EditorDraftSheet(stringResource(Res.string.editor_warning_title), { decide(false) }) {
        Text(stringResource(Res.string.editor_warning_body))
        MulberryButton(
            stringResource(Res.string.editor_warning_keep), { decide(false) },
            Modifier.fillMaxWidth().focusRequester(keep).testTag("warning:keep"),
        )
        MulberryButton(
            stringResource(Res.string.editor_warning_disable), { decide(true) },
            Modifier.fillMaxWidth().testTag("warning:disable"), priority = ButtonPriority.DestructiveText,
        )
        LaunchedEffect(Unit) { keep.requestFocus() }
    }
}

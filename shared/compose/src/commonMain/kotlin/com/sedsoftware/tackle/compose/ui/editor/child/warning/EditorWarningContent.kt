package com.sedsoftware.tackle.compose.ui.editor.child.warning

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer
import com.sedsoftware.tackle.compose.ui.editor.DraftFocus
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_warning_clear
import tackle.shared.compose.generated.resources.editor_warning_empty
import tackle.shared.compose.generated.resources.editor_warning_hint

@Composable
internal fun EditorWarningContent(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    inputFocus: FocusRequester? = null,
    draftFocus: DraftFocus? = null,
    onTextInput: (String) -> Unit = {},
    onTextClear: () -> Unit = {},
) {
    val label = stringResource(Res.string.editor_warning_hint)
    val clear = stringResource(Res.string.editor_warning_clear)
    val focus = inputFocus ?: remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), TackleShapes.media, colors.warningContainer, colors.onWarningContainer) {
        Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.tackleActionSize()) {
                AtlasGlyph(AtlasIcon.EDITOR_ALERT)
                Text(label, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.labelLarge)
                if (text.isNotEmpty() || inputFocus != null) {
                    IconButton(
                        enabled = enabled && !readOnly,
                        onClick = {
                            focus.requestFocus()
                            onTextClear()
                        },
                        modifier = Modifier.tackleActionSize().testTag("warning:clear").semantics { contentDescription = clear },
                    ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
                }
            }
            BasicTextField(
                value = text,
                onValueChange = onTextInput,
                enabled = enabled,
                readOnly = readOnly,
                maxLines = 4,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.onWarningContainer),
                modifier = Modifier.fillMaxWidth().then(draftFocus?.track(focus) ?: Modifier.focusRequester(focus)).testTag("warning:input")
                    .semantics { contentDescription = label }.tackleActionSize().padding(end = 8.dp),
            )
            if (text.isBlank()) {
                Text(
                    stringResource(Res.string.editor_warning_empty),
                    modifier = Modifier.testTag("warning:guidance").padding(end = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

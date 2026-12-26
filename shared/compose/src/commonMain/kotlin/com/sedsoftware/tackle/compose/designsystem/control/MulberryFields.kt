package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.search_clear

// D05.2 A. Material handles the notch, label transition and focus/error strokes.
@Composable
internal fun MulberryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    errorMessage: String? = null,
    showErrorText: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    placeholder: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().semantics { if (errorMessage != null) error(errorMessage) },
        enabled = enabled,
        readOnly = readOnly,
        label = { Text(label) },
        placeholder = placeholder?.let { hint -> @Composable { Text(hint) } },
        trailingIcon = trailingIcon,
        isError = errorMessage != null,
        supportingText = errorMessage?.takeIf { showErrorText }?.let { message ->
            @Composable { Text(message, style = MaterialTheme.typography.bodySmall) }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = TackleShapes.control,
    )
}

// D05.2 C. Preserve the accessible name when the placeholder disappears.
@Composable
internal fun MulberrySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val searchFocus = remember { FocusRequester() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        interactionSource = interactions,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = keyboardActions,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = modifier.fillMaxWidth().focusRequester(searchFocus).semantics { contentDescription = label }
            .alpha(if (enabled) 1f else DISABLED_OPACITY)
            .background(colors.secondaryContainer, TackleShapes.control)
            .then(if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier)
            .tackleActionSize(),
    ) { input ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            AtlasGlyph(AtlasIcon.MATERIAL_SEARCH, Modifier.padding(start = 12.dp, end = 8.dp), colors.onSurfaceVariant)
            Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (value.isEmpty()) {
                    Text(
                        label,
                        Modifier.clearAndSetSemantics {},
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                input()
            }
            if (value.isNotEmpty()) {
                val clear = stringResource(Res.string.search_clear)
                val clearInteractions = remember { MutableInteractionSource() }
                val clearFocused by clearInteractions.collectIsFocusedAsState()
                Box(
                    modifier = Modifier.clip(TackleShapes.control).semantics { contentDescription = clear }
                        .clickable(
                            enabled = enabled, role = Role.Button,
                            interactionSource = clearInteractions, indication = LocalIndication.current,
                        ) {
                            if (enabled) {
                                onValueChange("")
                                searchFocus.requestFocus()
                            }
                        }
                        .tackleActionSize()
                        .then(if (clearFocused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL, tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

// The caller supplies the server-specific count or limit when available.
@Composable
internal fun MulberryAboutField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    counter: String? = null,
    readOnly: Boolean = false,
    invalid: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        interactionSource = interactions,
        readOnly = readOnly,
        minLines = 3,
        maxLines = maxLines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_OPACITY),
    ) { input ->
        Column {
            Text(
                text = label,
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    invalid -> colors.error
                    focused -> colors.primary
                    else -> colors.onSurfaceVariant
                },
                textDecoration = if (focused) TextDecoration.Underline else TextDecoration.None,
            )
            Box(Modifier.fillMaxWidth().background(colors.secondaryContainer, TackleShapes.control).padding(16.dp, 12.dp)) {
                input()
            }
            if (counter != null) {
                Text(
                    text = counter,
                    modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private const val DISABLED_OPACITY = 0.5f

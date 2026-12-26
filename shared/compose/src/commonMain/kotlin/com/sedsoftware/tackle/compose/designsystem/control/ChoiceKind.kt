package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize

internal enum class ChoiceKind { Checkbox, Switch, Radio }

// D05.3 B. Wrap mutually exclusive rows in a selectableGroup and hoist the selected value.
@Composable
internal fun MulberryChoice(
    label: String,
    kind: ChoiceKind,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val action = when (kind) {
        ChoiceKind.Radio -> Modifier.selectable(checked, enabled, Role.RadioButton) {
            if (enabled && !checked) onCheckedChange(true)
        }
        else -> Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = if (kind == ChoiceKind.Switch) Role.Switch else Role.Checkbox,
            onValueChange = { if (enabled) onCheckedChange(it) },
        )
    }
    Row(
        modifier = modifier.fillMaxWidth().clip(TackleShapes.control)
            .onFocusChanged { focused = it.isFocused }
            .then(action).tackleActionSize()
            .then(if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier)
            .alpha(if (enabled) 1f else DISABLED_OPACITY).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (kind != ChoiceKind.Switch) ChoiceMark(kind, checked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supportingText != null) Text(supportingText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (kind == ChoiceKind.Switch) ChoiceMark(kind, checked)
    }
}

@Composable
internal fun ChoiceMark(kind: ChoiceKind, checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = if (kind == ChoiceKind.Checkbox) RoundedCornerShape(6.dp) else CircleShape
    val frame = when {
        !checked -> Modifier.border(1.5.dp, colors.outline, shape)
        kind == ChoiceKind.Radio -> Modifier.border(2.dp, colors.primary, shape)
        else -> Modifier.background(colors.primary, shape)
    }
    when (kind) {
        ChoiceKind.Switch -> Box(
            Modifier.size(40.dp, 24.dp).then(frame).padding(4.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(16.dp).background(if (checked) colors.onPrimary else colors.outline, CircleShape))
        }
        ChoiceKind.Radio -> Box(Modifier.size(20.dp).then(frame), contentAlignment = Alignment.Center) {
            if (checked) Box(Modifier.size(10.dp).background(colors.primary, CircleShape))
        }
        ChoiceKind.Checkbox -> Box(Modifier.size(20.dp).then(frame), contentAlignment = Alignment.Center) {
            if (checked) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, Modifier.size(18.dp), colors.onPrimary)
        }
    }
}

private const val DISABLED_OPACITY = 0.5f

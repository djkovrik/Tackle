package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.clickableOnce

private const val DISABLED_OPACITY = 0.5f

@Composable
internal fun statusCountStyle(): TextStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")

@Composable
internal fun TackleStatusButton(
    icon: AtlasIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: StatusCount? = null,
    stacked: Boolean = false,
    checked: Boolean? = null,
    enabled: Boolean = true,
) {
    val color = if (checked == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val interactions = rememberPostPress(enabled)
    val action = if (enabled) Modifier.clickableOnce(interactions, onClick) else Modifier.clickable(enabled = false) {}
    val glyph = Modifier.size(20.dp).postPress(interactions)
    val target = modifier.semantics {
        role = if (checked == null) Role.Button else Role.Checkbox
        contentDescription = label
        if (checked != null) toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        count?.exact?.let { stateDescription = it }
    }.then(action).tackleActionSize().alpha(if (enabled) 1f else DISABLED_OPACITY)
    val counter: @Composable () -> Unit = {
        if (count != null && count.visible.isNotEmpty()) {
            // The parent already announces the exact count, including in detail view.
            Box(Modifier.clearAndSetSemantics {}) {
                Text(
                    count.visible, color = color,
                    modifier = if (stacked) Modifier.fillMaxWidth() else Modifier.width(count.width),
                    style = statusCountStyle(), textAlign = TextAlign.Center,
                )
            }
        }
    }
    Box(target, contentAlignment = if (stacked) Alignment.TopCenter else Alignment.Center) {
        if (stacked) {
            Column(Modifier.padding(top = 14.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AtlasGlyph(icon, glyph, color)
                counter()
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = TackleSpacing.step),
                horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AtlasGlyph(icon, glyph, color)
                counter()
            }
        }
    }
}

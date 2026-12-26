package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.ui.alternatetext.alternateTextAction
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.reading_show_media
import tackle.shared.compose.generated.resources.status_hidden_media
import tackle.shared.compose.generated.resources.status_hidden_photos
import tackle.shared.compose.generated.resources.status_hide_text
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_read_alt
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_media
import tackle.shared.compose.generated.resources.status_sensitive_photos
import tackle.shared.compose.generated.resources.status_sensitive_show
import tackle.shared.compose.generated.resources.status_show_text

@Composable
internal fun SpoilerWarning(label: String, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val action = stringResource(if (expanded) Res.string.status_hide_text else Res.string.status_show_text)
    Row(
        modifier.fillMaxWidth().padding(bottom = TackleSpacing.postBlock)
            .clip(TackleShapes.media).background(colors.warningContainer)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = TackleSpacing.step).tackleActionSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
    ) {
        Text(label, Modifier.weight(1f), color = colors.onWarningContainer, style = MaterialTheme.typography.labelLarge)
        Box(
            Modifier.background(colors.primary, TackleShapes.control).heightIn(min = 36.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (expanded) Res.string.status_sensitive_hide else Res.string.status_sensitive_show),
                color = colors.onPrimary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaWarning(sensitive: Boolean, photoCount: Int, onShow: () -> Unit, onRead: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val label = if (photoCount > 0) {
        stringResource(if (sensitive) Res.string.status_sensitive_photos else Res.string.status_hidden_photos, photoCount)
    } else {
        stringResource(if (sensitive) Res.string.status_sensitive_media else Res.string.status_hidden_media)
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = TackleSpacing.postBlock)
            .background(colors.warningContainer, TackleShapes.media)
            .padding(horizontal = 12.dp, vertical = TackleSpacing.step),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.align(Alignment.CenterVertically),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
        ) {
            AtlasGlyph(AtlasIcon.EDITOR_ALERT, tint = colors.onWarningContainer)
            Text(label, color = colors.onWarningContainer, style = MaterialTheme.typography.labelLarge)
        }
        // Keep the two actions together when the caption needs its own line.
        Row(Modifier.align(Alignment.CenterVertically), horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step)) {
            if (onRead != null) {
                val read = stringResource(Res.string.status_read_alt)
                val ripple = rememberActionRipple()
                Box(
                    Modifier.alternateTextAction(ripple.source, onRead)
                        .semantics { contentDescription = read }.tackleActionSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(Res.string.status_image_alt),
                        Modifier.border(1.dp, colors.onWarningContainer, TackleShapes.control)
                            .then(ripple.indication(TackleShapes.control)).padding(5.dp, 3.dp),
                        color = colors.onWarningContainer,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            val show = stringResource(Res.string.reading_show_media)
            MaterialTheme(colorScheme = colors.copy(primary = colors.onWarningContainer, onPrimary = colors.warningContainer)) {
                MulberryButton(
                    text = stringResource(Res.string.status_sensitive_show),
                    onClick = onShow,
                    size = ButtonSize.Compact,
                    modifier = Modifier.semantics { contentDescription = show },
                )
            }
        }
    }
}

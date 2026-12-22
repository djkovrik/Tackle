package com.sedsoftware.tackle.compose.ui.editor.child.header.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_language_recommended

@Composable
internal fun LanguageSelectorItem(
    checked: Boolean,
    default: Boolean,
    language: String,
    code: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val known = language.isNotBlank() && !language.equals(code, ignoreCase = true)
    Row(
        modifier.fillMaxWidth().testTag("editor:language:${code.lowercase()}")
            .background(if (checked) colors.secondaryContainer else Color.Transparent)
            .selectable(checked, role = Role.RadioButton, onClick = onClick)
            .tackleActionSize().padding(horizontal = TackleSpacing.quoteInset, vertical = TackleSpacing.postBlock),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (known) language else code.uppercase(),
                color = if (checked) colors.primary else colors.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (default && !checked) {
                Text(
                    stringResource(Res.string.editor_language_recommended),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (known) {
            Text(
                code.uppercase(), Modifier.widthIn(max = 92.dp),
                color = if (checked) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
            )
        }
        Box(Modifier.size(20.dp)) {
            if (checked) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, tint = colors.primary)
        }
    }
}

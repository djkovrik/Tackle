package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getContentDescription
import com.sedsoftware.tackle.compose.extension.getIcon
import com.sedsoftware.tackle.compose.model.EditorToolbarItem
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun EditorToolbar(
    items: List<EditorToolbarItem>,
    modifier: Modifier = Modifier,
    onClick: (EditorToolbarItem.Type) -> Unit = {},
) {
    Row(modifier = modifier) {
        items.forEach { item ->
            val label = stringResource(item.type.getContentDescription())
            val glyph = item.type.getIcon()
            IconButton(
                enabled = item.enabled,
                onClick = { onClick(item.type) },
                modifier = Modifier.tackleActionSize().semantics {
                    contentDescription = label
                    selected = item.active
                },
            ) {
                if (item.active && item.enabled) AtlasGlyph(glyph, tint = MaterialTheme.colorScheme.primary)
                else AtlasGlyph(glyph)
            }
        }
    }
}

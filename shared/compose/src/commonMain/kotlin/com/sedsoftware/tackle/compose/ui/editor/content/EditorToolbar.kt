package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.ui.semantics.onClick as semanticClick
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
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
    scheduleButton: FocusRequester? = null,
    warningButton: FocusRequester? = null,
    onClick: (EditorToolbarItem.Type) -> Unit = {},
) {
    Row(modifier = modifier) {
        items.forEach { item ->
            val label = stringResource(item.type.getContentDescription())
            val glyph = item.type.getIcon()
            val active = remember(item) { mutableStateOf(true) }
            DisposableEffect(item) { onDispose { active.value = false } }
            val requester = when (item.type) {
                EditorToolbarItem.Type.WARNING -> warningButton
                EditorToolbarItem.Type.SCHEDULE -> scheduleButton
                else -> null
            }
            val focus = requester?.let { Modifier.focusRequester(it) } ?: Modifier
            val invokeTool: () -> Boolean = {
                val accepted = active.value && item.enabled
                if (accepted) onClick(item.type)
                accepted
            }
            IconButton(
                enabled = item.enabled,
                onClick = { invokeTool() },
                modifier = focus.testTag("editor:tool:${item.type}").tackleActionSize().semantics {
                    contentDescription = label
                    selected = item.active
                    // Bind the action to this state. IconButton otherwise forwards a saved action to the latest toggle.
                    semanticClick(action = invokeTool)
                },
            ) {
                if (item.active && item.enabled) AtlasGlyph(glyph, tint = MaterialTheme.colorScheme.primary)
                else AtlasGlyph(glyph)
            }
        }
    }
}

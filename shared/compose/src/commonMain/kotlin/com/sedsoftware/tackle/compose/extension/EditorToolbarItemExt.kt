package com.sedsoftware.tackle.compose.extension

import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.model.EditorToolbarItem
import org.jetbrains.compose.resources.StringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_content_description_attach
import tackle.shared.compose.generated.resources.editor_content_description_emoji
import tackle.shared.compose.generated.resources.editor_content_description_poll
import tackle.shared.compose.generated.resources.editor_content_description_schedule
import tackle.shared.compose.generated.resources.editor_content_description_warning

internal fun EditorToolbarItem.Type.getIcon(): AtlasIcon = when (this) {
    EditorToolbarItem.Type.ATTACH -> AtlasIcon.EDITOR_ATTACHMENT
    EditorToolbarItem.Type.EMOJIS -> AtlasIcon.EDITOR_EMOJI
    EditorToolbarItem.Type.POLL -> AtlasIcon.EDITOR_CHART
    EditorToolbarItem.Type.WARNING -> AtlasIcon.EDITOR_ALERT
    EditorToolbarItem.Type.SCHEDULE -> AtlasIcon.EDITOR_SCHEDULED
}

internal fun EditorToolbarItem.Type.getContentDescription(): StringResource = when (this) {
    EditorToolbarItem.Type.ATTACH -> Res.string.editor_content_description_attach
    EditorToolbarItem.Type.EMOJIS -> Res.string.editor_content_description_emoji
    EditorToolbarItem.Type.POLL -> Res.string.editor_content_description_poll
    EditorToolbarItem.Type.WARNING -> Res.string.editor_content_description_warning
    EditorToolbarItem.Type.SCHEDULE -> Res.string.editor_content_description_schedule
}

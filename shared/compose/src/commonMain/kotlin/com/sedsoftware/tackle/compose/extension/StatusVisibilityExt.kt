package com.sedsoftware.tackle.compose.extension

import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import org.jetbrains.compose.resources.StringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_status_visibility_direct
import tackle.shared.compose.generated.resources.editor_status_visibility_direct_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_private
import tackle.shared.compose.generated.resources.editor_status_visibility_private_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_public
import tackle.shared.compose.generated.resources.editor_status_visibility_public_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_unlisted
import tackle.shared.compose.generated.resources.editor_status_visibility_unlisted_desc

internal fun StatusVisibility.audienceIcon(): AtlasIcon = when (this) {
    StatusVisibility.PUBLIC, StatusVisibility.UNKNOWN -> AtlasIcon.VISIBILITY_PUBLIC
    StatusVisibility.PRIVATE -> AtlasIcon.VISIBILITY_PRIVATE
    StatusVisibility.DIRECT -> AtlasIcon.VISIBILITY_DIRECT
    StatusVisibility.UNLISTED -> AtlasIcon.VISIBILITY_UNLISTED
}

internal fun StatusVisibility.getTitle(): StringResource = when (this) {
    StatusVisibility.PUBLIC -> Res.string.editor_status_visibility_public
    StatusVisibility.UNLISTED -> Res.string.editor_status_visibility_unlisted
    StatusVisibility.PRIVATE -> Res.string.editor_status_visibility_private
    StatusVisibility.DIRECT -> Res.string.editor_status_visibility_direct
    StatusVisibility.UNKNOWN -> Res.string.editor_status_visibility_public
}

internal fun StatusVisibility.getDescription(): StringResource = when (this) {
    StatusVisibility.PUBLIC -> Res.string.editor_status_visibility_public_desc
    StatusVisibility.UNLISTED -> Res.string.editor_status_visibility_unlisted_desc
    StatusVisibility.PRIVATE -> Res.string.editor_status_visibility_private_desc
    StatusVisibility.DIRECT -> Res.string.editor_status_visibility_direct_desc
    StatusVisibility.UNKNOWN -> Res.string.editor_status_visibility_public_desc
}

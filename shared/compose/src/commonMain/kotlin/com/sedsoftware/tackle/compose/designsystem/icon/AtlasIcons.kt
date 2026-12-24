package com.sedsoftware.tackle.compose.designsystem.icon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.a2_spark
import tackle.shared.compose.generated.resources.status_action_boost
import tackle.shared.compose.generated.resources.status_action_undo_boost
import tackle.shared.compose.generated.resources.status_add_favourite
import tackle.shared.compose.generated.resources.status_menu_bookmark
import tackle.shared.compose.generated.resources.status_menu_unbookmark
import tackle.shared.compose.generated.resources.status_remove_favourite

// The parent owns the accessible name, including any visible text or counts.
@Composable
internal fun AtlasGlyph(icon: AtlasIcon, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val directional = icon == AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT || icon == AtlasIcon.EDITOR_BACK
    val mirror = directional && LocalLayoutDirection.current == LayoutDirection.Rtl
    Icon(
        painter = painterResource(icon.resource),
        contentDescription = null,
        modifier = modifier.size(24.dp).scale(if (mirror) -1f else 1f, 1f),
        tint = tint,
    )
}

internal enum class PostToggle(
    val normal: AtlasIcon,
    val active: AtlasIcon,
    val add: StringResource,
    val remove: StringResource,
) {
    BOOST(AtlasIcon.STATUS_REBLOG, AtlasIcon.STATUS_REBLOG_ACTIVE, Res.string.status_action_boost, Res.string.status_action_undo_boost),
    FAVOURITE(
        AtlasIcon.STATUS_FAVORITE, AtlasIcon.STATUS_FAVORITE_ACTIVE,
        Res.string.status_add_favourite, Res.string.status_remove_favourite,
    ),
    BOOKMARK(AtlasIcon.STATUS_BOOKMARK, AtlasIcon.STATUS_BOOKMARKED, Res.string.status_menu_bookmark, Res.string.status_menu_unbookmark),
}

@Composable
internal fun PostToggleIcon(
    action: PostToggle,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val label = stringResource(if (checked) action.remove else action.add)
    Box(
        modifier = modifier.semantics { contentDescription = label }
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        AtlasGlyph(
            icon = if (checked) action.active else action.normal,
            modifier = Modifier.size(20.dp),
            tint = if (checked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}

@Composable
internal fun SparkIllustration(modifier: Modifier = Modifier) {
    Image(painterResource(Res.drawable.a2_spark), contentDescription = null, modifier = modifier.size(96.dp))
}

package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.platformMenu
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.public_profile_posts

private val choices = listOf(ProfileSection.POSTS, ProfileSection.REPLIES, ProfileSection.MEDIA, ProfileSection.PINNED)

internal fun ProfileSection.feedTitle() = if (this == ProfileSection.POSTS) Res.string.public_profile_posts else title()

@Composable
internal fun ProfileSections(
    selected: ProfileSection,
    postsMode: ProfileSection,
    focus: FocusRequester,
    selection: Int,
    select: (ProfileSection) -> Unit,
) {
    val labels = choices.associateWith { stringResource(it.feedTitle()) }
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val density = LocalDensity.current
    val arrow = 16.dp
    val gap = 4.dp
    val inset = 10.dp
    val widths = labels.mapValues { (_, label) -> with(density) { measure.measure(label, style).size.width.toDp() } }
    val longest = maxOf(widths.getValue(ProfileSection.POSTS), widths.getValue(ProfileSection.REPLIES))
    val tabs = listOf(postsMode, ProfileSection.MEDIA, ProfileSection.PINNED)
    val minimum = tabs.map { if (it == postsMode) longest + arrow + gap else widths.getValue(it) }.map { it + inset * 2 }
    val required = minimum.reduce { a, b -> a + b }
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).testTag("public.sections")) {
        val compact = required > maxWidth
        val extra = (maxWidth - required) / tabs.size
        var expanded by remember(compact) { mutableStateOf(false) }
        var restore by remember { mutableStateOf(false) }
        if (selection != 0) LaunchedEffect(selection) { focus.requestFocus() }
        val current = if (compact) listOf(selected) else tabs
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            current.forEachIndexed { index, section ->
                val active = section == selected
                val picker = compact || (active && section == postsMode)
                val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
                val tag = if (compact) "public.picker" else "public.tab.${section.name}"
                val size = if (compact) Modifier else Modifier.width(minimum[index] + extra)
                Box(
                    size.testTag(tag)
                        .then(if (active) Modifier.focusRequester(focus) else Modifier)
                        .semantics { if (picker) stateDescription = state }
                        .selectable(active, role = if (picker) Role.Button else Role.Tab) {
                            if (picker) expanded = true else select(section)
                        }.heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.padding(horizontal = if (compact) 16.dp else inset, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            labels.getValue(section), Modifier.weight(1f, fill = false),
                            style = if (compact) MaterialTheme.typography.titleMedium else style, color = color,
                        )
                        if (picker) AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE, Modifier.size(arrow), color)
                    }
                    if (active && !compact) HorizontalDivider(Modifier.align(Alignment.BottomCenter), 3.dp, color)
                }
            }
        }
        HorizontalDivider(Modifier.align(Alignment.TopCenter))
        if (expanded) {
            val commands = sectionCommands(compact, selected, select)
            MenuPopup(
                labels.getValue(selected), listOf(commands), platformMenu,
                dismiss = {
                    expanded = false
                    restore = true
                },
                choose = { command ->
                    if (expanded) {
                        expanded = false
                        command.onClick()
                    }
                },
            )
        } else if (restore) {
            LaunchedEffect(Unit) {
                focus.requestFocus()
                restore = false
            }
        }
    }
}

@Composable
internal fun sectionCommands(compact: Boolean, selected: ProfileSection, select: (ProfileSection) -> Unit): List<MenuCommand> {
    val options = if (compact) choices else choices.take(2)
    return options.map { section ->
        MenuCommand(stringResource(section.feedTitle()), section.icon(), checked = section == selected) { select(section) }
    }
}

private fun ProfileSection.icon() = when (this) {
    ProfileSection.MEDIA -> AtlasIcon.EDITOR_FILE_IMAGE
    ProfileSection.REPLIES -> AtlasIcon.STATUS_REPLY
    ProfileSection.PINNED -> AtlasIcon.STATUS_PINNED
    else -> AtlasIcon.TAB_PUBLICATIONS
}

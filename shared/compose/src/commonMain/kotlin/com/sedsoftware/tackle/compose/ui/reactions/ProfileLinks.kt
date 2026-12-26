package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.ProfileList
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.familiar_more
import tackle.shared.compose.generated.resources.familiar_open
import tackle.shared.compose.generated.resources.familiar_title
import tackle.shared.compose.generated.resources.familiar_two
import tackle.shared.compose.generated.resources.profile_featured_tags
import tackle.shared.compose.generated.resources.profile_tag_more
import tackle.shared.compose.generated.resources.profile_tag_posts

private const val AVATAR_LIMIT = 3
private val avatarOverlap = 9.dp

@Composable
internal fun Modifier.profileLink(
    action: String? = null,
    source: MutableInteractionSource? = null,
    open: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier
    val target = focusProperties { canFocus = true }.onFocusChanged { focused = it.isFocused }
    val link = if (source == null) {
        target.clickable(role = Role.Button, onClickLabel = action, onClick = open)
    } else {
        target.clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = action, onClick = open)
    }
    return link.then(ring)
}

private fun Account.linkName() = displayName.ifBlank { username }.ifBlank { handle() }

@Composable
internal fun FamiliarSummary(
    component: AccountProfileComponent,
    model: Model,
    focus: FocusRequester,
    headerOffset: () -> Int,
) {
    val people = model.familiarFollowers
    val first = people.first().linkName()
    val caption = when (people.size) {
        1 -> first
        2 -> stringResource(Res.string.familiar_two, first, people[1].linkName())
        else -> stringResource(Res.string.familiar_more, first, people[1].linkName(), people.size - 2)
    }
    val action = if (people.size == 1) stringResource(Res.string.familiar_open, people.single().handle()) else null
    val target = if (model.returnFocus?.list == ProfileList.FAMILIAR) Modifier.focusRequester(focus) else Modifier
    Column {
        HorizontalDivider()
        Row(
            target.fillMaxWidth().testTag("public.readers").profileLink(action) {
                if (people.size == 1) component.onFamiliarClick(people.single().id, model, headerOffset())
                else component.onProfileList(ProfileList.FAMILIAR, model)
            }.heightIn(min = 56.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(-avatarOverlap)) {
                people.take(AVATAR_LIMIT).forEach {
                    ProfileAvatar(it, Modifier.size(32.dp).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.familiar_title), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(caption, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Chevron()
        }
    }
}

@Composable
private fun Chevron() {
    AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(20.dp))
}

@Composable
internal fun tagDescription(model: Model, tag: String) =
    stringResource(Res.string.profile_tag_posts, model.account?.handle().orEmpty(), tag)

private val tagGap = 6.dp
private val tagInset = 10.dp
private val targetSize = 48.dp

// Reserve the actual width of each possible suffix, including digit transitions.
internal fun visibleTags(tags: List<String>, available: Int, gap: Int, width: (String) -> Int): Int {
    var used = 0
    var fit = 0
    for ((index, tag) in tags.withIndex()) {
        used += width("#$tag") + if (index == 0) 0 else gap
        if (used > available) break
        val hidden = tags.lastIndex - index
        if (hidden == 0 || used + gap + width("+$hidden") <= available) fit = index + 1
    }
    return fit
}

@Composable
private fun tagStyle() = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)

@Composable
internal fun ProfileFeaturedTags(
    component: AccountProfileComponent,
    model: Model,
    focus: FocusRequester,
    headerOffset: () -> Int,
) {
    val tags = model.featuredTags
    val measure = rememberTextMeasurer()
    val style = tagStyle()
    val open = { component.onProfileList(ProfileList.TAGS, model) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = with(LocalDensity.current) {
            visibleTags(tags, constraints.maxWidth, tagGap.roundToPx()) { text ->
                val label = measure.measure(text, style, softWrap = false).size.width
                maxOf(targetSize.roundToPx(), label + 2 * tagInset.roundToPx())
            }
        }
        val returning = model.returnFocus?.takeIf { it.list == ProfileList.TAGS && model.profileList == null }
        val selected = returning?.key?.let { tags.indexOf(it) }?.takeIf { it in 0 until count }
        val overflow = if (returning != null && selected == null) Modifier.focusRequester(focus) else Modifier
        if (count == 0) {
            Row(
                overflow.fillMaxWidth().testTag("public.tags").profileLink(open = open)
                    .heightIn(min = targetSize),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.profile_featured_tags), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(tags.size.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Chevron()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(tagGap)) {
                repeat(count) { index ->
                    val tag = tags[index]
                    val restore = selected == index || (returning != null && selected == null && count == tags.size && index == 0)
                    val modifier = if (restore) Modifier.focusRequester(focus) else Modifier
                    TagButton("#$tag", tagDescription(model, tag), modifier.testTag("public.tag.$index")) {
                        component.onFeaturedTagClick(tag, model, headerOffset())
                    }
                }
                val hidden = tags.size - count
                if (hidden > 0) TagButton(
                    "+$hidden", stringResource(Res.string.profile_tag_more, hidden), overflow.testTag("public.more"), open,
                )
            }
        }
    }
}

@Composable
private fun TagButton(label: String, description: String, modifier: Modifier = Modifier, open: () -> Unit) {
    val ripple = rememberActionRipple()
    Box(
        modifier.sizeIn(minWidth = targetSize, minHeight = targetSize).semantics { contentDescription = description }
            .profileLink(source = ripple.source, open = open),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.widthIn(min = targetSize).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
                .then(ripple.indication(MaterialTheme.shapes.medium)).padding(horizontal = tagInset, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = tagStyle(), color = MaterialTheme.colorScheme.primary, softWrap = false)
        }
    }
}

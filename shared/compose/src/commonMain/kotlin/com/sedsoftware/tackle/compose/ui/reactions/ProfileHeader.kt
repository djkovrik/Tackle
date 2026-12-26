package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.status.CountFormat
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.social_followed_by
import tackle.shared.compose.generated.resources.profile_new
import tackle.shared.compose.generated.resources.public_profile_moved
import tackle.shared.compose.generated.resources.public_profile_posts
import tackle.shared.compose.generated.resources.status_count_decimal
import tackle.shared.compose.generated.resources.status_count_million
import tackle.shared.compose.generated.resources.status_count_thousand

internal const val PROFILE_COUNT_SLOTS = 3

internal fun String.profileImage(folder: String): String? = trim().takeUnless {
    it.isBlank() || it.substringBefore('?').substringBefore('#').endsWith("/$folder/original/missing.png")
}

@Composable
internal fun ProfileIdentity(
    account: Account,
    failed: Boolean,
    onCoverError: (String) -> Unit,
    followedBy: Boolean,
    action: @Composable () -> Unit,
) {
    val cover = account.headerStatic.profileImage("headers")
    val covered = cover != null && !failed
    Column {
        Box(Modifier.fillMaxWidth()) {
            if (cover != null && !failed) {
                TackleImage(
                    cover, null, null, Modifier.fillMaxWidth().height(96.dp).testTag("public.cover"),
                    contentScale = ContentScale.Crop, onImageError = { onCoverError(account.headerStatic) },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge).padding(top = if (covered) 68.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = if (covered) Alignment.Top else Alignment.CenterVertically,
            ) {
                ProfileAvatar(account, Modifier.size(72.dp).border(3.dp, MaterialTheme.colorScheme.surface, CircleShape))
                Box(Modifier.weight(1f).padding(top = if (covered) 40.dp else 0.dp), contentAlignment = Alignment.CenterEnd) {
                    action()
                }
            }
        }
        Column(Modifier.padding(horizontal = TackleSpacing.screenEdge).padding(top = 8.dp)) {
            Text(
                account.displayName.ifBlank { account.username }, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                account.handle(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (followedBy) {
                Text(
                    stringResource(Res.string.social_followed_by),
                    Modifier.padding(top = 4.dp).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun Account.handle() = "@" + acct.ifBlank { username }.removePrefix("@")

@Composable
internal fun ProfileAvatar(account: Account, modifier: Modifier = Modifier) {
    val image = account.avatarStatic.profileImage("avatars")
    var failed by remember(image) { mutableStateOf(false) }
    Box(
        modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (image == null || failed) {
            Text(account.displayName.ifBlank { account.username }.initial(), color = MaterialTheme.colorScheme.onSecondaryContainer)
        } else {
            TackleImage(image, null, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onImageError = { failed = true })
        }
    }
}

@Composable
internal fun MovedRow(target: Account, modifier: Modifier = Modifier, open: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.medium
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
    val action = stringResource(Res.string.profile_new)
    Row(
        modifier.fillMaxWidth().testTag("public.moved").clip(shape).background(MaterialTheme.colorScheme.secondaryContainer)
            .onFocusChanged { focused = it.isFocused }.focusProperties { canFocus = true }
            .clickable(role = Role.Button, onClickLabel = action, onClick = open)
            .then(ring).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProfileAvatar(target, Modifier.size(36.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.public_profile_moved), fontWeight = FontWeight.SemiBold)
            Text(target.handle(), style = MaterialTheme.typography.bodyMedium)
        }
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(20.dp))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ProfileCounts(account: Account, open: (ProfileSection) -> Unit) {
    val format = CountFormat(
        stringResource(Res.string.status_count_decimal),
        stringResource(Res.string.status_count_thousand),
        stringResource(Res.string.status_count_million),
    )
    val entries = listOf(
        ProfileSection.POSTS to account.statusesCount,
        ProfileSection.FOLLOWING to account.followingCount,
        ProfileSection.FOLLOWERS to account.followersCount,
    )
    val labels = entries.map { (section, _) ->
        stringResource(if (section == ProfileSection.POSTS) Res.string.public_profile_posts else section.title())
    }
    val values = entries.map { format.compact(it.second).ifEmpty { "0" } }
    val labelStyle = MaterialTheme.typography.bodySmall
    val numberStyle = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val valueWidth = maxWidth / 2
        val gutter = 2.dp
        val slot = with(androidx.compose.ui.platform.LocalDensity.current) {
            constraints.maxWidth / entries.size - 2 * gutter.roundToPx()
        }
        val vertical = labels.any { measurer.measure(it, labelStyle).size.width > slot } ||
            values.any { measurer.measure(it, numberStyle).size.width > slot }
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (vertical) 1 else entries.size) {
            entries.forEachIndexed { index, (section, count) ->
                val label = labels[index]
                val item = Modifier.weight(1f).testTag("public.${section.name}")
                    .clickable(role = Role.Button) { open(section) }.heightIn(min = 48.dp).padding(vertical = 6.dp)
                val value = Modifier.clearAndSetSemantics { contentDescription = "$label, $count" }
                if (vertical) {
                    Row(item, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(values[index], value.widthIn(max = valueWidth), style = numberStyle, textAlign = TextAlign.End)
                    }
                } else {
                    Column(item.padding(horizontal = gutter), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(values[index], value, style = numberStyle)
                        Text(label, style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

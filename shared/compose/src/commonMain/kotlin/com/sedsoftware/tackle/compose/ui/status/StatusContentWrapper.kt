package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.audienceIcon
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.history.LocalHistoryFocus
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_time_now
import tackle.shared.compose.generated.resources.history_link
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_info_edited
import tackle.shared.compose.generated.resources.status_is_bookmarked
import tackle.shared.compose.generated.resources.status_open_profile

@Composable
internal fun StatusContentWrapper(
    model: StatusComponent.Model,
    onAuthorClick: () -> Unit,
    onSpoilerExpandedChange: (Boolean) -> Unit,
    onDeleteDecision: (StatusComponent.DeleteConfirmation, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    authorModifier: Modifier = Modifier,
    onReplyClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onFavouriteClick: () -> Unit = {},
    onReblogClick: () -> Unit = {},
    onShareClick: () -> Unit = {},
    onMenuRequest: (Boolean) -> Unit = {},
    onMenuActionClick: (StatusContextAction) -> Unit = {},
    text: @Composable () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    val expanded = model.expandPost(LocalReadingPreferences.current)
    Column(
        modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postVertical).fillMaxWidth(),
    ) {
        StatusTopLabels(model.rebloggedBy, model.status.pinned)
        AuthorHeader(model.status, onAuthorClick, onHistoryClick, authorModifier)
        StatusReplyLabel(model.status, expanded)

        if (model.status.spoilerText.isEmpty()) {
            text()
        } else {
            key(model.status.id, model.status.spoilerText, model.status.content, model.filters) {
                SpoilerText(model.status.spoilerText, expanded, onSpoilerExpandedChange, text)
            }
        }

        if (expanded) content()

        if (model.extendedInfo) StatusMetadata(model.status)

        StatusActionsRow(model, onReplyClick, onReblogClick, onFavouriteClick, onShareClick, model.extendedInfo) {
            PostMenu(model, onMenuRequest, onMenuActionClick, onDeleteDecision)
        }
        if (model.deleteFailed) DeleteFailure()
    }
}

@Composable
private fun StatusMetadata(status: Status) {
    val details = listOfNotNull(
        status.createdAtPretty.takeIf { it.isNotBlank() },
        if (status.editedAt != null || !status.editedAtPretty.isNullOrBlank()) stringResource(Res.string.status_info_edited) else null,
        status.application?.name?.takeIf { it.isNotBlank() },
    )
    if (details.isNotEmpty()) {
        Text(
            text = details.joinToString(" · "),
            modifier = Modifier.padding(top = TackleSpacing.postBlock),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AuthorHeader(
    status: Status,
    onAuthorClick: () -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account = status.account
    val colors = MaterialTheme.colorScheme
    val date = remember(status.createdAtShort) { status.createdAtShort.getSimplifiedDate() }
    val time = if (date.first == -1) stringResource(Res.string.common_time_now) else "${date.first}${stringResource(date.second)}"
    Row(
        modifier.fillMaxWidth().padding(bottom = TackleSpacing.postBlock)
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.status_open_profile), onClick = onAuthorClick)
            .tackleActionSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TackleImage(
            imageUrl = account.avatar,
            imageParams = null,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).testTag("status-avatar").clip(TackleShapes.avatar),
        )
        Column(Modifier.weight(1f).padding(start = TackleSpacing.postBlock).alignBy(LastBaseline)) {
            Text(
                account.displayName.ifBlank { account.username },
                style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val visibility = status.visibility.audienceIcon()
                AtlasGlyph(visibility, Modifier.size(14.dp), colors.onSurfaceVariant)
                Text(
                    "@${account.acct}",
                    Modifier.weight(1f).padding(horizontal = TackleSpacing.step),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        PostTime(status, time, onHistoryClick, Modifier.alignBy(LastBaseline))
    }
}

// Center the two lines on the avatar. The history target spans both lines without
// making its 48 dp touch area the height of the name line.
@Composable
private fun PostTime(status: Status, time: String, onHistoryClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    val titleHeight = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }
    val firstLine = metadataLine()
    val bookmarkSlot = if (status.bookmarked) {
        val timeWidth = rememberTextMeasurer().measure(time, style).size.width
        Modifier.widthIn(min = with(LocalDensity.current) { timeWidth.toDp() }.coerceAtLeast(20.dp)).wrapContentSize()
    } else Modifier
    Box(modifier.heightIn(min = TackleSpacing.minimumTarget), contentAlignment = Alignment.CenterEnd) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (status.editedAt != null) {
                HistoryLink(onHistoryClick, status.bookmarked || status.muted)
            }
            if (status.muted || status.bookmarked) {
                Row(firstLine, verticalAlignment = Alignment.CenterVertically) {
                    if (status.muted) AtlasGlyph(AtlasIcon.STATUS_MUTED, Modifier.size(16.dp), colors.primary)
                    if (status.bookmarked) {
                        val label = stringResource(Res.string.status_is_bookmarked)
                        AtlasGlyph(
                            AtlasIcon.STATUS_BOOKMARKED,
                            bookmarkSlot.size(20.dp).semantics { contentDescription = label },
                            colors.primary,
                        )
                    }
                }
            }
        }
        Box(Modifier.padding(top = titleHeight)) {
            Text(time, modifier = bookmarkSlot, color = colors.onSurfaceVariant, style = style)
        }
    }
}

@Composable
private fun metadataLine(): Modifier = with(LocalDensity.current) {
    Modifier.padding(bottom = MaterialTheme.typography.bodySmall.lineHeight.toDp())
        .heightIn(min = MaterialTheme.typography.titleMedium.lineHeight.toDp())
}

@Composable
private fun HistoryLink(onHistoryClick: () -> Unit, hasTrailingIcon: Boolean) {
    val focus = LocalHistoryFocus.current
    val trigger = remember(onHistoryClick) { FocusRequester() }
    DisposableEffect(focus, trigger) {
        onDispose {
            if (focus != null && focus.origin === trigger) focus.origin = null
        }
    }
    Box(
        modifier = Modifier.focusRequester(trigger).clickable(
            role = Role.Button,
            onClickLabel = stringResource(Res.string.history_title),
            onClick = {
                focus?.origin = trigger
                onHistoryClick()
            },
        ).tackleActionSize(),
        contentAlignment = if (hasTrailingIcon) Alignment.Center else Alignment.CenterEnd,
    ) {
        Box(metadataLine(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(Res.string.history_link),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}

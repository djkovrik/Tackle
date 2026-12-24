package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
    content: @Composable () -> Unit = {},
) {
    val expanded = model.expandPost(LocalReadingPreferences.current)
    Column(
        modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postVertical).fillMaxWidth(),
    ) {
        StatusTopLabels(model.rebloggedBy, model.status.pinned)
        AuthorHeader(model.status, onAuthorClick, onHistoryClick, authorModifier)
        StatusReplyLabel(model.status, expanded)

        if (model.status.spoilerText.isNotEmpty()) {
            SpoilerWarning(model.status.spoilerText, expanded) { onSpoilerExpandedChange(!expanded) }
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
    val timeStyle = MaterialTheme.typography.bodySmall
    val bookmarkSlot = if (status.bookmarked) {
        val timeWidth = rememberTextMeasurer().measure(time, timeStyle).size.width
        Modifier.widthIn(min = with(LocalDensity.current) { timeWidth.toDp() }.coerceAtLeast(20.dp)).wrapContentSize()
    } else Modifier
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
            modifier = Modifier.size(40.dp).clip(TackleShapes.avatar),
        )
        Column(Modifier.weight(1f).padding(start = TackleSpacing.postBlock)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    account.displayName.ifBlank { account.username },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (status.editedAt != null) HistoryLink(onHistoryClick, status.bookmarked || status.muted)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                val visibility = status.visibility.audienceIcon()
                AtlasGlyph(visibility, Modifier.size(14.dp), colors.onSurfaceVariant)
                Text(
                    "@${account.acct}",
                    Modifier.weight(1f).padding(horizontal = TackleSpacing.step),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(time, modifier = bookmarkSlot, color = colors.onSurfaceVariant, style = timeStyle)
            }
        }
    }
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
    Text(
        stringResource(Res.string.history_link),
        modifier = Modifier.focusRequester(trigger).clickable(
            role = Role.Button,
            onClickLabel = stringResource(Res.string.history_title),
            onClick = {
                focus?.origin = trigger
                onHistoryClick()
            },
        ).tackleActionSize().wrapContentSize(if (hasTrailingIcon) Alignment.Center else Alignment.CenterEnd),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelMedium,
        textDecoration = TextDecoration.Underline,
    )
}

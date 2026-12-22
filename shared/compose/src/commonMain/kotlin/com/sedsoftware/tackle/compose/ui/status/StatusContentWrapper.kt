package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_time_now
import tackle.shared.compose.generated.resources.history_link
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_info_created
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
    showExtendedInfo: Boolean = false,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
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
        AuthorHeader(model.status, onAuthorClick, onHistoryClick)
        StatusReplyLabel(model.status, expanded)

        if (model.status.spoilerText.isNotEmpty()) {
            SpoilerWarning(model.status.spoilerText, expanded) { onSpoilerExpandedChange(!expanded) }
        }

        if (expanded) content()

        // Extended info footer
        if (showExtendedInfo) {
            Column(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
            ) {
                // Created
                Row(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = "${stringResource(resource = Res.string.status_info_created)}:",
                        color = contentColor,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        modifier = Modifier,
                    )
                    Text(
                        text = model.status.createdAtPretty,
                        color = contentColor,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp),
                    )

                    Spacer(modifier = Modifier.weight(weight = 1f, fill = true))

                    // App name
                    if (!model.status.application?.name.isNullOrEmpty()) {
                        Text(
                            text = model.status.application?.name.orEmpty(),
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier,
                        )
                    }
                }

                // Edited
                if (model.status.editedAtPretty != null) {
                    Row {
                        Text(
                            text = "${stringResource(resource = Res.string.status_info_edited)}:",
                            color = contentColor,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier,
                        )

                        Text(
                            text = model.status.editedAtPretty.orEmpty(),
                            color = contentColor,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }

        StatusActionsRow(model, onReplyClick, onReblogClick, onFavouriteClick, onShareClick, showExtendedInfo) {
            PostMenu(model, onMenuRequest, onMenuActionClick, onDeleteDecision)
        }
        if (model.deleteFailed) DeleteFailure()
    }
}

@Composable
private fun AuthorHeader(status: Status, onAuthorClick: () -> Unit, onHistoryClick: () -> Unit) {
    val account = status.account
    val colors = MaterialTheme.colorScheme
    val date = remember(status.createdAtShort) { status.createdAtShort.getSimplifiedDate() }
    val time = if (date.first == -1) stringResource(Res.string.common_time_now) else "${date.first}${stringResource(date.second)}"
    Row(
        Modifier.fillMaxWidth().padding(bottom = TackleSpacing.postBlock)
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
                if (status.bookmarked) {
                    val label = stringResource(Res.string.status_is_bookmarked)
                    AtlasGlyph(AtlasIcon.STATUS_BOOKMARKED, Modifier.size(20.dp).semantics { contentDescription = label }, colors.primary)
                }
                if (status.muted) AtlasGlyph(AtlasIcon.STATUS_MUTED, Modifier.size(16.dp), colors.primary)
                if (status.editedAt != null) {
                    Text(
                        stringResource(Res.string.history_link),
                        modifier = Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(Res.string.history_title),
                            onClick = onHistoryClick,
                        ).tackleActionSize().wrapContentSize(),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val visibility = when (status.visibility) {
                    StatusVisibility.DIRECT -> AtlasIcon.VISIBILITY_DIRECT
                    StatusVisibility.PRIVATE -> AtlasIcon.VISIBILITY_PRIVATE
                    StatusVisibility.UNLISTED -> AtlasIcon.VISIBILITY_UNLISTED
                    else -> AtlasIcon.VISIBILITY_PUBLIC
                }
                AtlasGlyph(visibility, Modifier.size(14.dp), colors.onSurfaceVariant)
                Text(
                    "@${account.acct}",
                    Modifier.weight(1f).padding(horizontal = TackleSpacing.step),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(time, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

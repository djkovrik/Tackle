package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.extension.getIcon
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.compose.widget.TackleStatusButton
import com.sedsoftware.tackle.compose.widget.TackleWarningContainer
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_time_now
import tackle.shared.compose.generated.resources.history_link
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_action_boost
import tackle.shared.compose.generated.resources.status_action_reply
import tackle.shared.compose.generated.resources.status_action_share
import tackle.shared.compose.generated.resources.status_action_undo_boost
import tackle.shared.compose.generated.resources.status_add_favourite
import tackle.shared.compose.generated.resources.status_bookmarked
import tackle.shared.compose.generated.resources.status_boosted
import tackle.shared.compose.generated.resources.status_favorite
import tackle.shared.compose.generated.resources.status_info_created
import tackle.shared.compose.generated.resources.status_info_edited
import tackle.shared.compose.generated.resources.status_is_bookmarked
import tackle.shared.compose.generated.resources.status_more
import tackle.shared.compose.generated.resources.status_more_actions
import tackle.shared.compose.generated.resources.status_muted
import tackle.shared.compose.generated.resources.status_open_profile
import tackle.shared.compose.generated.resources.status_pinned
import tackle.shared.compose.generated.resources.status_reblog
import tackle.shared.compose.generated.resources.status_remove_favourite
import tackle.shared.compose.generated.resources.status_reply
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show
import tackle.shared.compose.generated.resources.status_share

@Composable
internal fun StatusContentWrapper(
    model: StatusComponent.Model,
    onAuthorClick: () -> Unit,
    onSpoilerExpandedChange: (Boolean) -> Unit,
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
    val simplifiedDate: Pair<Int, StringResource> = remember(model.status.createdAtShort) {
        model.status.createdAtShort.getSimplifiedDate()
    }
    val expanded = model.expandPost(LocalReadingPreferences.current)

    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
    ) {
        if (model.rebloggedBy.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                Image(
                    painter = painterResource(resource = Res.drawable.status_reblog),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(color = MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier.size(size = 12.dp),
                )

                Text(
                    text = "${model.rebloggedBy} ${stringResource(resource = Res.string.status_boosted)}",
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(bottom = 16.dp)
                .fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        onClickLabel = stringResource(Res.string.status_open_profile),
                        onClick = onAuthorClick,
                    ),
            ) {
                // Avatar
                TackleImage(
                    imageUrl = model.status.account.avatar,
                    imageParams = null,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size = 54.dp)
                        .clip(shape = CircleShape)
                )

                Column(
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .fillMaxWidth()
                ) {
                    // Name
                    Text(
                        text = model.status.account.displayName.takeIf { it.isNotEmpty() }
                            ?: model.status.account.username,
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier,
                    ) {
                        // Visibility
                        Image(
                            painter = painterResource(resource = model.status.visibility.getIcon()),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(
                                color = contentColor.copy(
                                    alpha = 0.75f
                                )
                            ),
                            modifier = Modifier.size(size = 14.dp),
                        )

                        // Tag
                        Text(
                            text = "@${model.status.account.acct}",
                            color = contentColor.copy(
                                alpha = 0.75f,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )

                    }
                }
            }

            Column {
                AnimatedVisibility(
                    visible = model.status.pinned,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Image(
                        painter = painterResource(resource = Res.drawable.status_pinned),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(color = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .alpha(alpha = 0.8f)
                            .size(size = 14.dp),
                    )
                }

                AnimatedVisibility(
                    visible = model.status.bookmarked,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Image(
                        painter = painterResource(resource = Res.drawable.status_bookmarked),
                        contentDescription = stringResource(Res.string.status_is_bookmarked),
                        colorFilter = ColorFilter.tint(color = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .alpha(alpha = 0.8f)
                            .size(size = 14.dp),
                    )
                }

                AnimatedVisibility(
                    visible = model.status.muted,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Image(
                        painter = painterResource(resource = Res.drawable.status_muted),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(color = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .alpha(alpha = 0.8f)
                            .size(size = 14.dp),
                    )
                }
            }

            if (model.status.editedAt != null) {
                Text(
                    text = stringResource(Res.string.history_link),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(Res.string.history_title),
                            onClick = onHistoryClick,
                        )
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .wrapContentSize(),
                )
            }

            // Time
            Text(
                text = if (simplifiedDate.first != -1) {
                    "${simplifiedDate.first}${stringResource(simplifiedDate.second)}"
                } else {
                    stringResource(Res.string.common_time_now)
                },
                color = contentColor,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
            )

            val moreActions = stringResource(Res.string.status_more_actions)
            Box {
                TackleStatusButton(
                    iconRes = Res.drawable.status_more,
                    modifier = Modifier.semantics { contentDescription = moreActions },
                    normalColor = contentColor,
                    showCounter = false,
                    onClick = { onMenuRequest.invoke(true) },
                )
                DropdownMenu(
                    expanded = model.menuVisible,
                    shape = MaterialTheme.shapes.small,
                    onDismissRequest = { onMenuRequest.invoke(false) },
                ) {
                    model.menuActions.forEach { action -> StatusMenuItem(action, onMenuActionClick) }
                }
            }
        }

        // Spoiler warning
        if (model.status.spoilerText.isNotEmpty()) {
            TackleWarningContainer(
                indicatorWidth = 6.dp,
                indicatorColor = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(color = MaterialTheme.colorScheme.secondaryContainer)
                        .clickableOnce { onSpoilerExpandedChange(!expanded) }
                        .padding(all = 8.dp)
                ) {
                    Text(
                        text = model.status.spoilerText,
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    Text(
                        text = stringResource(
                            resource = if (expanded) {
                                Res.string.status_sensitive_hide
                            } else {
                                Res.string.status_sensitive_show
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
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

        // Footer
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
        ) {
            val replyAction = stringResource(Res.string.status_action_reply)
            TackleStatusButton(
                iconRes = Res.drawable.status_reply,
                modifier = Modifier.semantics { contentDescription = replyAction },
                counter = model.status.repliesCount,
                normalColor = contentColor,
                onClick = onReplyClick,
            )

            val boostAction = stringResource(
                if (model.status.reblogged) Res.string.status_action_undo_boost else Res.string.status_action_boost
            )
            TackleStatusButton(
                iconRes = Res.drawable.status_reblog,
                modifier = Modifier.semantics { contentDescription = boostAction },
                counter = model.status.reblogsCount,
                enabled = model.reblogAvailable,
                toggled = model.status.reblogged,
                normalColor = contentColor,
                onClick = onReblogClick,
            )

            val favouriteAction = stringResource(
                if (model.status.favourited) Res.string.status_remove_favourite else Res.string.status_add_favourite
            )
            TackleStatusButton(
                iconRes = Res.drawable.status_favorite,
                modifier = Modifier.semantics { contentDescription = favouriteAction },
                counter = model.status.favouritesCount,
                normalColor = contentColor,
                toggled = model.status.favourited,
                onClick = onFavouriteClick,
            )

            val shareAction = stringResource(Res.string.status_action_share)
            TackleStatusButton(
                iconRes = Res.drawable.status_share,
                modifier = Modifier.semantics { contentDescription = shareAction },
                showCounter = false,
                normalColor = contentColor,
                onClick = onShareClick,
            )
        }
    }
}

@Composable
internal fun StatusMenuItem(action: StatusContextAction, onClick: (StatusContextAction) -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = stringResource(action.getTitle()),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        onClick = { onClick(action) },
    )
}

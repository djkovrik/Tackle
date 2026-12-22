package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggle
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.compose.widget.TackleWarningContainer
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_time_now
import tackle.shared.compose.generated.resources.history_link
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_action_reply
import tackle.shared.compose.generated.resources.status_action_share
import tackle.shared.compose.generated.resources.status_info_created
import tackle.shared.compose.generated.resources.status_info_edited
import tackle.shared.compose.generated.resources.status_is_bookmarked
import tackle.shared.compose.generated.resources.status_more_actions
import tackle.shared.compose.generated.resources.status_open_profile
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show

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
    val expanded = model.expandPost(LocalReadingPreferences.current)
    Column(
        modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postVertical).fillMaxWidth(),
    ) {
        StatusTopLabels(model.rebloggedBy, model.status.pinned)
        AuthorHeader(model.status, onAuthorClick, onHistoryClick)
        StatusReplyLabel(model.status, expanded)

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

        PostActions(model, onReplyClick, onReblogClick, onFavouriteClick, onShareClick, onMenuRequest, onMenuActionClick)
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
                    AtlasGlyph(AtlasIcon.STATUS_BOOKMARKED, Modifier.size(16.dp).semantics { contentDescription = label }, colors.primary)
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

@Composable
private fun PostActions(
    model: StatusComponent.Model,
    onReply: () -> Unit,
    onBoost: () -> Unit,
    onFavourite: () -> Unit,
    onShare: () -> Unit,
    onMenuRequest: (Boolean) -> Unit,
    onMenuAction: (StatusContextAction) -> Unit,
) {
    val status = model.status
    val boost = PostToggle.BOOST
    val favourite = PostToggle.FAVOURITE
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall
    val density = LocalDensity.current
    val targetWidth = with(density) { TackleSpacing.minimumTarget.roundToPx() }
    val iconAndGap = with(density) { 20.dp.roundToPx() + TackleSpacing.step.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep the last two targets independent of the length of any count.
        val cell = (constraints.maxWidth - 2 * targetWidth) / 3
        val stacked = listOf(status.repliesCount, status.reblogsCount, status.favouritesCount).any {
            it > 0 && measurer.measure(it.toString(), style).size.width + iconAndGap > cell
        }
        Row(Modifier.fillMaxWidth()) {
            PostAction(
                AtlasIcon.STATUS_REPLY, stringResource(Res.string.status_action_reply), onReply,
                Modifier.weight(1f), status.repliesCount, stacked,
            )
            PostAction(
                if (status.reblogged) boost.active else boost.normal,
                stringResource(if (status.reblogged) boost.remove else boost.add),
                onBoost, Modifier.weight(1f), status.reblogsCount, stacked, status.reblogged, model.reblogAvailable,
            )
            PostAction(
                if (status.favourited) favourite.active else favourite.normal,
                stringResource(if (status.favourited) favourite.remove else favourite.add),
                onFavourite, Modifier.weight(1f), status.favouritesCount, stacked, status.favourited,
            )
            PostAction(AtlasIcon.STATUS_SHARE, stringResource(Res.string.status_action_share), onShare)
            Box {
                PostAction(AtlasIcon.STATUS_MORE, stringResource(Res.string.status_more_actions), { onMenuRequest(true) })
                DropdownMenu(
                    expanded = model.menuVisible,
                    shape = MaterialTheme.shapes.small,
                    onDismissRequest = { onMenuRequest(false) },
                ) {
                    model.menuActions.forEach { action -> StatusMenuItem(action, onMenuAction) }
                }
            }
        }
    }
}

private const val DISABLED_OPACITY = 0.5f

@Composable
private fun PostAction(
    icon: AtlasIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    stacked: Boolean = false,
    checked: Boolean? = null,
    enabled: Boolean = true,
) {
    val color = if (checked == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val action = if (enabled) Modifier.clickableOnce(onClick) else Modifier.clickable(enabled = false) {}
    val target = modifier.semantics {
        role = if (checked == null) Role.Button else Role.Checkbox
        contentDescription = label
        if (checked != null) toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        if (count != null) stateDescription = count.toString()
    }.then(action).tackleActionSize().alpha(if (enabled) 1f else DISABLED_OPACITY)
    val counter: @Composable () -> Unit = {
        if (count != null && count > 0) {
            Text(
                count.toString(), color = color,
                modifier = if (stacked) Modifier.fillMaxWidth() else Modifier,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
    Box(target, contentAlignment = Alignment.Center) {
        if (stacked) {
            Column(Modifier.padding(top = 14.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AtlasGlyph(icon, Modifier.size(20.dp), color)
                counter()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step), verticalAlignment = Alignment.CenterVertically) {
                AtlasGlyph(icon, Modifier.size(20.dp), color)
                counter()
            }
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

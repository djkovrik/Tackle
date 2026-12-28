package com.sedsoftware.tackle.compose.ui.statuslist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction.Scope
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.publications_available_local
import tackle.shared.compose.generated.resources.publications_available_remote
import tackle.shared.compose.generated.resources.publications_local_posts
import tackle.shared.compose.generated.resources.publications_permission_feed
import tackle.shared.compose.generated.resources.publications_permission_feeds
import tackle.shared.compose.generated.resources.publications_permission_server
import tackle.shared.compose.generated.resources.publications_remote_posts
import tackle.shared.compose.generated.resources.publications_restricted
import tackle.shared.compose.generated.resources.publications_restricted_local
import tackle.shared.compose.generated.resources.publications_restricted_remote
import tackle.shared.compose.generated.resources.publications_trending

@Composable
internal fun RestrictedFeed(
    restriction: PublicFeedRestriction,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    headingModifier: Modifier = Modifier,
) {
    val visit = rememberCoroutineScope()
    val title = when (restriction.scope) {
        Scope.ALL -> Res.string.publications_restricted
        Scope.LOCAL -> Res.string.publications_restricted_local
        Scope.REMOTE -> Res.string.publications_restricted_remote
    }
    val action = when (restriction.scope) {
        Scope.ALL -> Res.string.publications_trending
        Scope.LOCAL -> Res.string.publications_remote_posts.takeIf { restriction.alternativeAvailable }
        Scope.REMOTE -> Res.string.publications_local_posts.takeIf { restriction.alternativeAvailable }
    }
    MulberryEmpty(
        title = stringResource(title),
        description = restriction.description(),
        placement = StatePlacement.Screen,
        modifier = modifier,
        headingModifier = headingModifier,
        action = action?.let { MessageAction(stringResource(it)) { if (visit.isActive) onAction() } },
    )
}

@Composable
private fun PublicFeedRestriction.description(): String = when {
    scope == Scope.ALL && server.isNotBlank() -> stringResource(Res.string.publications_permission_server, server)
    scope == Scope.ALL -> stringResource(Res.string.publications_permission_feeds)
    !alternativeAvailable -> stringResource(Res.string.publications_permission_feed)
    scope == Scope.LOCAL -> stringResource(Res.string.publications_available_remote)
    else -> stringResource(Res.string.publications_available_local)
}

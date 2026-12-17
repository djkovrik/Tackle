package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.custom.navigation.BottomNavigationBar
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.profile.ProfileContent
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentPreview
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentPreview
import com.sedsoftware.tackle.publications.integration.PublicationsTabComponentPreview
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val statuses: List<Status> = listOf(StatusPreviewStubs.status, StatusPreviewStubs.statusWithLongTexts)
    .mapIndexed { index, status ->
        status.copy(id = "preview-$index", account = status.account.copy(avatar = "", avatarStatic = ""))
    }

@Composable
private fun MainTabPreview(child: MainComponent.Child) = ScreenPreview {
    MainContent(MainComponentPreview(child))
}

@Preview
@Composable
private fun PreviewHomeTimeline() = MainTabPreview(MainComponent.Child.HomeTab(HomeTabComponentPreview(statuses)))

@Preview
@Composable
private fun PreviewHomePositionRetry() = MainTabPreview(
    MainComponent.Child.HomeTab(HomeTabComponentPreview(statuses, positionFailed = true))
)

@Preview
@Composable
private fun PreviewStatusBoostedAuthor() = ScreenPreview {
    StatusContent(StatusComponentPreview(status = statuses.first(), rebloggedBy = "Alex Reed"))
}

@Preview
@Composable
private fun PreviewPublicationsLocal() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(statuses, local = true))
)

@Preview
@Composable
private fun PreviewPublicationsFederated() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(statuses))
)

@Preview
@Composable
private fun PreviewPublicationsRemote() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(statuses, local = false))
)

@Preview
@Composable
private fun PreviewExploreTab() = MainTabPreview(MainComponent.Child.ExploreTab(ExploreTabComponentPreview()))

@Preview
@Composable
private fun PreviewNotificationsTab() = MainTabPreview(MainComponent.Child.NotificationsTab(NotificationsTabComponentPreview()))

@Preview
@Composable
private fun PreviewFollowRequests() {
    val model = NotificationsTabComponent.Model(items = readers, hasMore = true)
    MainTabPreview(MainComponent.Child.NotificationsTab(NotificationsTabComponentPreview(model)))
}

@Preview
@Composable
private fun PreviewFollowRequestNotifications() {
    val model = NotificationsTabComponent.Model(
        items = readers,
        notifications = true,
        outcomes = mapOf(readers.first().id to true, readers[1].id to false),
        unverified = setOf(readers.last().id),
        failed = true,
    )
    MainTabPreview(MainComponent.Child.NotificationsTab(NotificationsTabComponentPreview(model)))
}

@Preview
@Composable
private fun PreviewProfileTab() = ApprovalPreview(Approval(locked = false))

@Preview
@Composable
private fun PreviewProfileApprovalEnabled() = ApprovalPreview(Approval(locked = true))

@Preview
@Composable
private fun PreviewProfileApprovalLoadError() = ApprovalPreview(Approval(failed = true))

@Preview
@Composable
private fun PreviewProfileApprovalSaveError() = ApprovalPreview(Approval(locked = true, failed = true))

@Preview
@Composable
private fun PreviewProfileApprovalSaving() = ApprovalPreview(Approval(locked = false, busy = true))

@Preview
@Composable
private fun PreviewProfileApprovalLoading() = ApprovalPreview(Approval(busy = true))

@Composable
private fun ApprovalPreview(state: Approval) =
    MainTabPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview(approvalState = state)))

@Preview
@Composable
private fun PreviewProfileLogout() = ScreenPreview {
    Column {
        ProfileContent(ProfileTabComponentPreview(), confirming = true, onConfirmationChange = {}, modifier = Modifier.weight(1f))
        BottomNavigationBar(activeTab = MainScreenTab.PROFILE)
    }
}

@Preview
@Composable
private fun PreviewFavourites() = ScreenPreview {
    val posts = statuses.map { it.copy(favourited = true) }
    StatusWrappedListContent(StatusListComponentPreview(posts, timeline = Timeline.Favourites))
}

@Preview
@Composable
private fun PreviewBookmarks() = ScreenPreview {
    val posts = statuses.map { it.copy(bookmarked = true) }
    StatusWrappedListContent(StatusListComponentPreview(posts, timeline = Timeline.Bookmarks))
}

@Preview
@Composable
private fun PreviewFavouritesEmpty() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.Favourites, emptyPlaceholderVisible = true))
}

@Preview
@Composable
private fun PreviewBookmarksRetry() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.Bookmarks, failed = true))
}

@Preview
@Composable
private fun PreviewHashtagTimeline() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(statuses, timeline = Timeline.HashTag("mastodon")))
}

@Preview
@Composable
private fun PreviewProfilePosts() = ScreenPreview {
    val text = "Thank you @alex@cycling.social and @alex@studio.social for sharing the route!"
    val post = statuses.first().copy(content = text, contentAsPlainText = text, text = text)
    StatusWrappedListContent(StatusListComponentPreview(listOf(post), timeline = Timeline.Account("1", ProfileSection.POSTS)))
}

@Preview
@Composable
private fun PreviewProfileReplies() = ScreenPreview {
    val timeline = Timeline.Account("1", ProfileSection.REPLIES)
    StatusWrappedListContent(StatusListComponentPreview(statuses.take(1), timeline = timeline, failed = true))
}

@Preview
@Composable
private fun PreviewProfileMedia() = ScreenPreview {
    val timeline = Timeline.Account("1", ProfileSection.MEDIA)
    StatusWrappedListContent(StatusListComponentPreview(timeline = timeline, emptyPlaceholderVisible = true))
}

@Preview
@Composable
private fun PreviewProfilePinned() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.Account("1", ProfileSection.PINNED), failed = true))
}

@Preview
@Composable
private fun PreviewListTimeline() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(statuses, timeline = Timeline.List("7")), title = "Photography")
}

@Preview
@Composable
private fun PreviewListTimelineEmpty() = ScreenPreview {
    StatusWrappedListContent(
        StatusListComponentPreview(timeline = Timeline.List("7"), emptyPlaceholderVisible = true),
        title = "Photography",
    )
}

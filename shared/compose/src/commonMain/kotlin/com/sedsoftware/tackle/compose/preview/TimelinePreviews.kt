package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.custom.navigation.BottomNavigationBar
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.profile.ProfileContent
import com.sedsoftware.tackle.compose.ui.profile.ProfilePage
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentPreview
import com.sedsoftware.tackle.home.HomeTabComponent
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
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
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

@Composable
private fun HomeFeedPreview(timeline: StatusListComponentPreview) {
    val home = object : HomeTabComponent by HomeTabComponentPreview(emptyList()) {
        override val homeTimeline = timeline
    }
    MainTabPreview(MainComponent.Child.HomeTab(home))
}

@Preview
@Composable
private fun PreviewHomeFirstLoad() = HomeFeedPreview(StatusListComponentPreview(initialProgressVisible = true))

@Preview
@Composable
private fun PreviewHomeEmptyFeed() = HomeFeedPreview(StatusListComponentPreview(emptyPlaceholderVisible = true))

@Preview
@Composable
private fun PreviewHomeFirstFailure() = HomeFeedPreview(StatusListComponentPreview(failed = true))

@Preview
@Composable
private fun PreviewHomeRateLimited() = HomeFeedPreview(
    StatusListComponentPreview(
        failed = true,
        readError = TackleException.RemoteServerException(description = null, code = 429, message = null, retryAfter = "30"),
    )
)

@Preview
@Composable
private fun PreviewHomeServerFailure() = HomeFeedPreview(
    StatusListComponentPreview(
        statuses = statuses,
        refreshFailed = true,
        readError = TackleException.RemoteServerException(description = null, code = 503, message = null),
    )
)

@Preview
@Composable
private fun PreviewHomeRefreshFailure() = HomeFeedPreview(StatusListComponentPreview(statuses, refreshFailed = true))

@Preview
@Composable
private fun PreviewHomePageFailure() = HomeFeedPreview(StatusListComponentPreview(statuses.take(1), failed = true))

@Preview
@Composable
private fun PreviewHomePageLoading() = HomeFeedPreview(StatusListComponentPreview(statuses.take(1), loadMoreProgressVisible = true))

@Preview
@Composable
private fun PreviewHomeIconRail() = WideHomePreview(720)

@Preview
@Composable
private fun PreviewHomeLabelledRail() = WideHomePreview(960)

@Preview
@Composable
private fun PreviewHomeRailLargeText() = WideHomePreview(960, fontScale = 2f)

@Composable
private fun WideHomePreview(widthDp: Int, fontScale: Float = 1f) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / widthDp, fontScale)
        CompositionLocalProvider(LocalDensity provides density) {
            MainContent(MainComponentPreview(MainComponent.Child.HomeTab(HomeTabComponentPreview(statuses))))
        }
    }
}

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

private fun publicPosts(remote: Boolean): List<Status> {
    val host = if (remote) "remote.example" else "local.example"
    val name = if (remote) "mira" else "jo"
    val profile = "https://$host/@$name"
    val author = statuses.first().account.copy(
        id = name,
        username = name,
        acct = if (remote) "$name@$host" else name,
        displayName = if (remote) "Mira" else "Jo",
        url = profile,
        uri = profile,
        header = "",
        headerStatic = "",
    )
    return statuses.map { post ->
        val link = "$profile/${post.id}"
        post.copy(id = "$name-${post.id}", account = author, url = link, uri = link)
    }
}

private val localPosts = publicPosts(remote = false)
private val remotePosts = publicPosts(remote = true)
private val allPosts = listOf(localPosts.first(), remotePosts.last())

@Preview
@Composable
private fun PreviewPublicationsLocal() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(localPosts, local = true))
)

@Preview
@Composable
private fun PreviewPublicationsFederated() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(allPosts))
)

@Preview
@Composable
private fun PreviewPublicationsRemote() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(remotePosts, local = false))
)

private const val NARROW_WIDTH = 320
private const val PUBLICATIONS_SCALE = 1.6f

@Composable
private fun NarrowPublicationsPreview(component: PublicationsTabComponentPreview) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, PUBLICATIONS_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            MainContent(MainComponentPreview(MainComponent.Child.PublicationsTab(component)))
        }
    }
}

@Preview
@Composable
private fun PreviewPublicationsLocal160() = NarrowPublicationsPreview(
    PublicationsTabComponentPreview(localPosts, local = true)
)

@Preview
@Composable
private fun PreviewPublicationsRemoteEmpty160() = NarrowPublicationsPreview(
    PublicationsTabComponentPreview(local = false, emptyPlaceholderVisible = true)
)

@Preview
@Composable
private fun PreviewPublicationsRemoteRetry() = MainTabPreview(
    MainComponent.Child.PublicationsTab(PublicationsTabComponentPreview(local = false, failed = true))
)

private fun restrictedPublications(remote: Boolean = false) = PublicationsTabComponentPreview(
    local = if (remote) false else null,
    emptyPlaceholderVisible = true,
    publicFeedRestriction = PublicFeedRestriction(
        server = "mastodon.social",
        scope = if (remote) PublicFeedRestriction.Scope.REMOTE else PublicFeedRestriction.Scope.ALL,
    ),
)

@Preview
@Composable
private fun PreviewPublicationsRestricted() = MainTabPreview(MainComponent.Child.PublicationsTab(restrictedPublications()))

@Preview
@Composable
private fun PreviewPublicationsRestrictedRu160() = NarrowPublicationsPreview(restrictedPublications())

@Preview
@Composable
private fun PreviewPublicationsRemoteRestricted() = MainTabPreview(
    MainComponent.Child.PublicationsTab(restrictedPublications(remote = true))
)

@Preview
@Composable
private fun PreviewPublicationsRemoteRestrictedRu160() = NarrowPublicationsPreview(restrictedPublications(remote = true))

private val searchQuery = SearchComponent.Model(query = "cycling", submitted = true)
private val cyclingPost = "Join our Saturday cycling tour along the river.".let { text ->
    statuses.first().copy(account = readers.first(), content = text, contentAsPlainText = text, text = text)
}

@Composable
private fun ExplorePreview(model: SearchComponent.Model) =
    MainTabPreview(MainComponent.Child.ExploreTab(ExploreTabComponentPreview(model)))

@Preview
@Composable
private fun PreviewExploreTab() = ExplorePreview(SearchComponent.Model())

@Preview
@Composable
private fun PreviewExploreResults() {
    val tag = HashTag(
        name = "Cycling",
        url = "https://cycling.social/tags/Cycling",
        history = emptyList(),
        following = false,
        trendable = true,
        usable = true,
        requiresReview = false,
    )
    val results = Search(accounts = readers.take(1), statuses = listOf(cyclingPost), hashtags = listOf(tag))
    ExplorePreview(searchQuery.copy(results = results, hasMore = setOf(SearchType.STATUSES)))
}

@Preview
@Composable
private fun PreviewCandidateSearchOverview() = ExplorePreview(overview())

@Preview
@Composable
private fun PreviewCandidateSearchEn160() = ResponsiveSearch(320, 1.6f)

@Preview
@Composable
private fun PreviewCandidateSearchRu160() = ResponsiveSearch(320, 1.6f)

@Preview
@Composable
private fun PreviewCandidateSearchRail() = ResponsiveSearch(960, 1f)

@Composable
private fun ResponsiveSearch(width: Int, scale: Float) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / width, scale)
        CompositionLocalProvider(LocalDensity provides density) {
            MainContent(MainComponentPreview(MainComponent.Child.ExploreTab(ExploreTabComponentPreview(overview()))))
        }
    }
}

private fun overview(): SearchComponent.Model {
    val tags = listOf("cycling", "cyclinglife", "cyclingclub").map {
        HashTag(it, "", emptyList(), false, true, true, false)
    }
    val posts = listOf(cyclingPost, cyclingPost.copy(id = "race", spoilerText = "Race results"), cyclingPost.copy(id = "trail"))
    val groups = listOf("River trails", "Cycling clubs", "Mountain routes").mapIndexed { i, name ->
        AccountCollection(i.toString(), "4", name)
    }
    return searchQuery.copy(results = Search(readers.reversed(), posts, tags, groups))
}

@Preview
@Composable
private fun PreviewExploreAccounts() = ExplorePreview(
    searchQuery.copy(type = SearchType.ACCOUNTS, results = searchQuery.results.copy(accounts = listOf(readers.first(), readers[2])))
)

@Preview
@Composable
private fun PreviewExploreLoading() = ExplorePreview(searchQuery.copy(query = "@alex@cycling.social", loading = true))

@Preview
@Composable
private fun PreviewExploreEmptyPosts() = ExplorePreview(searchQuery.copy(type = SearchType.STATUSES, showFullTextHint = true))

@Preview
@Composable
private fun PreviewExploreRetry() = ExplorePreview(searchQuery.copy(query = "https://cycling.social/@alex/123", failed = true))

@Preview
@Composable
private fun PreviewExplorePageRetry() {
    val text = "Alex won the first stage!"
    val spoiler = cyclingPost.copy(
        id = "race",
        account = readers[2],
        spoilerText = "Cycling race results",
        text = text,
        content = text,
        contentAsPlainText = text,
    )
    ExplorePreview(
        searchQuery.copy(
            type = SearchType.STATUSES,
            results = searchQuery.results.copy(statuses = listOf(cyclingPost, spoiler)),
            hasMore = setOf(SearchType.STATUSES),
            failed = true,
        )
    )
}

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
private fun PreviewProfileTab() = MainTabPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview()))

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
private fun ApprovalPreview(state: Approval) = ScreenPreview {
    Column {
        ProfileContent(ProfileTabComponentPreview(approvalState = state), Modifier.weight(1f), initialScroll = Int.MAX_VALUE)
        BottomNavigationBar(activeTab = MainScreenTab.PROFILE)
    }
}

@Preview
@Composable
private fun PreviewProfileLogout() = ScreenPreview {
    Column {
        ProfileContent(ProfileTabComponentPreview(), Modifier.weight(1f), initialPage = ProfilePage.Logout)
        BottomNavigationBar(activeTab = MainScreenTab.PROFILE)
    }
}

@Preview
@Composable
private fun PreviewFavourites() = ScreenPreview {
    val posts = allPosts.map { it.copy(favourited = true) }
    StatusWrappedListContent(StatusListComponentPreview(posts, timeline = Timeline.Favourites))
}

@Preview
@Composable
private fun PreviewBookmarks() = ScreenPreview {
    val posts = allPosts.map { it.copy(bookmarked = true) }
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
private fun PreviewFavouritesRetry() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.Favourites, failed = true))
}

@Preview
@Composable
private fun PreviewBookmarksEmpty() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.Bookmarks, emptyPlaceholderVisible = true))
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

private val taggedTimeline = Timeline.Account(localPosts.first().account.id, ProfileSection.POSTS, tagged = "Cycling")

@Preview
@Composable
private fun PreviewProfileTaggedPosts() = ScreenPreview {
    val text = "The riverside path is open again! #Cycling"
    val post = localPosts.first().copy(content = text, contentAsPlainText = text, text = text)
    StatusWrappedListContent(StatusListComponentPreview(listOf(post), timeline = taggedTimeline))
}

@Preview
@Composable
private fun PreviewProfileTaggedPostsEmpty() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = taggedTimeline, emptyPlaceholderVisible = true))
}

@Preview
@Composable
private fun PreviewProfileTaggedPostsRetry() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = taggedTimeline, failed = true))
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

@Preview
@Composable
private fun PreviewCandidateListTimelineRetry() = ScreenPreview {
    StatusWrappedListContent(StatusListComponentPreview(timeline = Timeline.List("7"), failed = true), title = "Photography")
}

@Preview
@Composable
private fun PreviewCandidateListTimelineRu160() = NarrowListTimeline("Велопрогулки выходного дня по городу и области")

@Preview
@Composable
private fun PreviewCandidateListTimelineEn160() = NarrowListTimeline("Weekend rides in and around the city")

@Preview
@Composable
private fun PreviewCandidateListTimelineShortEn160() = NarrowListTimeline("Art")

@Composable
private fun NarrowListTimeline(title: String) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            StatusWrappedListContent(StatusListComponentPreview(statuses, timeline = Timeline.List("7")), title = title)
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateProfileTabRu160() = NarrowProfile(ProfilePage.Home, collections = true)

@Preview
@Composable
private fun PreviewCandidateProfileTabEn160() = NarrowProfile(ProfilePage.Home)

@Preview
@Composable
private fun PreviewCandidateProfileLookupRu160() = NarrowProfile(ProfilePage.Lookup)

@Preview
@Composable
private fun PreviewCandidateProfileLookupEn160() = NarrowProfile(ProfilePage.Lookup)

@Preview
@Composable
private fun PreviewCandidateProfileLogoutRu160() = NarrowProfile(ProfilePage.Logout)

@Preview
@Composable
private fun PreviewCandidateProfileApprovalEn160() = NarrowProfile(ProfilePage.Home, failed = true)

@Composable
private fun NarrowProfile(page: ProfilePage, collections: Boolean = false, failed: Boolean = false) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            val profile = ProfileTabComponentPreview(
                accountLabel = "@alexander_with_a_long_username@community.mastodon.example.org",
                collectionsAvailable = collections,
                approvalState = Approval(locked = false, failed = failed),
            )
            Column {
                ProfileContent(profile, Modifier.weight(1f), page, if (failed) Int.MAX_VALUE else 0)
                BottomNavigationBar(activeTab = MainScreenTab.PROFILE)
            }
        }
    }
}

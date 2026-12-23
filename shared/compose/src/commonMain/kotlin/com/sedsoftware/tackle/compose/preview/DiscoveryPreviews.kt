package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.discover.DirectoryForm
import com.sedsoftware.tackle.compose.ui.discover.FollowedTagsContent
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.discover.discovery.integration.DiscoveryComponentPreview
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagHistory
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.type.PreviewCardType
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val discoveryTags = listOf("Cycling", "NaturePhotography", "UrbanDesign", "BikeToWork").mapIndexed { index, name ->
    HashTag(
        name = name,
        url = "https://cycling.social/tags/$name",
        history = List(7) { HashTagHistory(it.toString(), (182 - index * 31 - it).toString(), "23") },
        following = true,
        trendable = true,
        usable = true,
        requiresReview = false,
    )
}

private val article = PreviewCard(
    "https://example.org/riverside", "New cycle paths connect the two banks of the river", "", PreviewCardType.LINK,
    emptyList(), "", "", "", 0, 0, "", "", "",
)

private val discoveryPost = "Let’s explore the new cycle paths this Saturday! #Cycling".let { text ->
    StatusPreviewStubs.status.copy(account = readers.first(), content = text, contentAsPlainText = text, text = text)
}

@Composable
private fun DiscoveryPreview(model: Model) = ScreenPreview {
    val explore = ExploreTabComponentPreview(discovery = DiscoveryComponentPreview(model))
    MainContent(MainComponentPreview(MainComponent.Child.ExploreTab(explore)))
}

@Preview
@Composable
private fun PreviewDiscoveryTags() = DiscoveryPreview(Model(tags = discoveryTags, hasMore = true))

@Preview
@Composable
private fun PreviewDiscoveryPosts() = DiscoveryPreview(
    Model(Section.Posts, statuses = listOf(discoveryPost, discoveryPost.copy(id = "second", spoilerText = "Race results")))
)

@Preview
@Composable
private fun PreviewDiscoveryLinks() = DiscoveryPreview(Model(Section.Links, links = listOf(article), canOpenLink = true))

@Preview
@Composable
private fun PreviewDiscoveryLinkTimeline() = DiscoveryPreview(Model(Section.Link(article.url), statuses = listOf(discoveryPost)))

@Preview
@Composable
private fun PreviewDiscoveryDirectory() = DiscoveryPreview(Model(Section.Directory(), accounts = readers))

@Preview
@Composable
private fun PreviewDiscoverySuggestionsRetry() = DiscoveryPreview(
    Model(Section.Suggestions, accounts = readers, feedback = Feedback.SAVE_FAILED)
)

@Preview
@Composable
private fun PreviewDiscoveryFollowedTags() = ScreenPreview {
    FollowedTagsContent(DiscoveryComponentPreview(Model(Section.FollowedTags, tags = discoveryTags)), onBack = {})
}

@Preview
@Composable
private fun PreviewDiscoveryTagTimeline() = ScreenPreview {
    val tag = discoveryTags.first()
    StatusWrappedListContent(
        StatusListComponentPreview(listOf(discoveryPost), timeline = Timeline.HashTag(tag.name)),
        tag = DiscoveryComponentPreview(Model(Section.Tag(tag.name), tag = tag)),
    )
}

@Preview
@Composable
private fun PreviewDiscoveryTagRetry() = ScreenPreview {
    val tag = discoveryTags.first().copy(following = false)
    StatusWrappedListContent(
        StatusListComponentPreview(listOf(discoveryPost), timeline = Timeline.HashTag(tag.name)),
        tag = DiscoveryComponentPreview(Model(Section.Tag(tag.name), tag = tag, feedback = Feedback.SAVE_FAILED)),
    )
}

@Composable
private fun NarrowExplore(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_FONT)) {
            content()
        }
    }
}

@Composable
private fun NarrowDirectory() = NarrowExplore {
    DiscoveryPreview(Model(Section.Directory(local = true, active = false), accounts = readers, hasMore = true))
}

@Composable
private fun NarrowFilters() = NarrowExplore {
    SheetPreview {
        MulberryTheme {
            DirectoryForm(Section.Directory(local = true, active = false), {}, {}, {}, {}, {})
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateExploreEn160() = NarrowExplore { DiscoveryPreview(Model(tags = discoveryTags)) }

@Preview
@Composable
private fun PreviewCandidateExploreRu160() = NarrowExplore { DiscoveryPreview(Model(tags = discoveryTags)) }

@Preview
@Composable
private fun PreviewCandidateDirectoryEn160() = NarrowDirectory()

@Preview
@Composable
private fun PreviewCandidateDirectoryRu160() = NarrowDirectory()

@Preview
@Composable
private fun PreviewCandidateDirectoryFiltersEn160() = NarrowFilters()

@Preview
@Composable
private fun PreviewCandidateDirectoryFiltersRu160() = NarrowFilters()

@Preview
@Composable
private fun PreviewCandidateDirectoryLoading() = DiscoveryPreview(Model(Section.Directory(), busy = true))

@Preview
@Composable
private fun PreviewCandidateDirectoryUnavailable() = DiscoveryPreview(Model(Section.Directory(), feedback = Feedback.PEOPLE_UNAVAILABLE))

@Preview
@Composable
private fun PreviewCandidateDirectoryRetry() = DiscoveryPreview(Model(Section.Directory(), feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateDirectoryPageRetry() = DiscoveryPreview(
    Model(Section.Directory(local = true), accounts = readers.take(2), hasMore = true, feedback = Feedback.LOAD_FAILED)
)

@Preview
@Composable
private fun PreviewCandidateSuggestionsEmpty() = DiscoveryPreview(Model(Section.Suggestions))

@Preview
@Composable
private fun PreviewCandidateSuggestions() = DiscoveryPreview(Model(Section.Suggestions, accounts = readers))

private const val NARROW_WIDTH = 320
private const val LARGE_FONT = 1.6f

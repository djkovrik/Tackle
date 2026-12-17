package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.reactions.FeaturedTagsContent
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.integration.FeaturedTagsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val featured = FeaturedTagsComponent.Model(
    tags = listOf(FeaturedTag("1", "Cycling"), FeaturedTag("2", "StreetPhotography")),
    suggestions = listOf("BikeToWork", "UrbanPlanning", "Nature", "Photography", "WeekendRides"),
    loading = false,
)

@Preview
@Composable
private fun PreviewFeaturedTags() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured))
}

@Preview
@Composable
private fun PreviewFeaturedTagsEmpty() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured.copy(tags = emptyList())))
}

@Preview
@Composable
private fun PreviewFeaturedTagsError() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(FeaturedTagsComponent.Model(loading = false, failed = true)))
}

@Preview
@Composable
private fun PreviewFeaturedTagsSuggestionsError() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured.copy(suggestions = emptyList(), suggestionsFailed = true)))
}

@Preview
@Composable
private fun PreviewFeaturedTagsChangeError() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured.copy(changeFailed = true)))
}

@Preview
@Composable
private fun PreviewFeaturedTagsSaving() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured.copy(busy = true)))
}

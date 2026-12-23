package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.FeatureRemoval
import com.sedsoftware.tackle.compose.ui.reactions.FeatureRemovalCard
import com.sedsoftware.tackle.compose.ui.reactions.ReactionsContent
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.integration.ReactionsComponentPreview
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
    val failed = featured.copy(changeFailed = true, failedAddition = "Nature", fromSuggestion = true, checking = true)
    FeaturedTagsContent(FeaturedTagsComponentPreview(failed))
}

@Preview
@Composable
private fun PreviewFeaturedTagsSaving() = ScreenPreview {
    FeaturedTagsContent(FeaturedTagsComponentPreview(featured.copy(busy = true, adding = true)))
}

@Composable
private fun FeatureSample(content: @Composable () -> Unit) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow, content = content)
    }
}

@Composable
private fun TagsSample(longName: String, input: Boolean = false) = FeatureSample {
    val model = featured.copy(
        tags = listOf(FeaturedTag("87", longName), FeaturedTag("88", "Art")),
        adding = input, draft = if (input) "#Books" else "", failedAddition = if (input) "Books" else null,
        changeFailed = input, checking = input,
    )
    FeaturedTagsContent(FeaturedTagsComponentPreview(model))
}

@Composable
private fun EndorsementsSample(name: String, input: Boolean = false) = FeatureSample {
    val account = readers.first().copy(displayName = name, acct = "rider@long-community-domain.example.org")
    val model = ReactionsComponent.Model(
        section = ProfileSection.ENDORSEMENTS, accounts = listOf(account), loading = false,
        failed = !input, hasMore = true, adding = input, draft = if (input) "@sam@example.org" else "",
        failedAddition = if (input) "sam@example.org" else null,
        changeFailed = input, checking = input,
    )
    ReactionsContent(ReactionsComponentPreview(model))
}

@Composable
private fun RemovalSample(removal: FeatureRemoval) = FeatureSample {
    MulberryTheme {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)), contentAlignment = Alignment.Center) {
            FeatureRemovalCard(removal, {}, {}, interactive = false)
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateFeaturedTagsRu160() = TagsSample("ВелопутешествияПоМаленькимГородам")

@Preview
@Composable
private fun PreviewCandidateFeaturedTagsEn160() = TagsSample("CyclingThroughSmallTownsAtSunset")

@Preview
@Composable
private fun PreviewCandidateFeaturedInputRu160() = TagsSample("Вело", input = true)

@Preview
@Composable
private fun PreviewCandidateFeaturedInputEn160() = TagsSample("Cycling", input = true)

@Preview
@Composable
private fun PreviewCandidateFeaturedRemovalRu160() =
    RemovalSample(FeatureRemoval("ВелопутешествияПоМаленькимГородам", tag = true, failed = true))

@Preview
@Composable
private fun PreviewCandidateFeaturedRemovalEn160() =
    RemovalSample(FeatureRemoval("CyclingThroughSmallTownsAtSunset", tag = true))

@Preview
@Composable
private fun PreviewCandidateEndorsementsRu160() = EndorsementsSample("Велосипедное сообщество")

@Preview
@Composable
private fun PreviewCandidateEndorsementsEn160() = EndorsementsSample("Riverside community cycling collective")

@Preview
@Composable
private fun PreviewCandidateEndorsementInputRu160() = EndorsementsSample("Анна", input = true)

@Preview
@Composable
private fun PreviewCandidateEndorsementInputEn160() = EndorsementsSample("Alex", input = true)

@Preview
@Composable
private fun PreviewCandidateEndorsementRemovalRu160() =
    RemovalSample(FeatureRemoval("@alexandra@cycling.community.example", tag = false))

@Preview
@Composable
private fun PreviewCandidateEndorsementRemovalEn160() =
    RemovalSample(FeatureRemoval("@rider@cycling.community.example", tag = false, failed = true, checking = true))

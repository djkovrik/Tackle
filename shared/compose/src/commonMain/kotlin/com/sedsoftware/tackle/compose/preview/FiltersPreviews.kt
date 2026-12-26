package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.safety.EditorActions
import com.sedsoftware.tackle.compose.ui.safety.FilterBrowser
import com.sedsoftware.tackle.compose.ui.safety.FilterExpiryChoices
import com.sedsoftware.tackle.compose.ui.safety.FilterForm
import com.sedsoftware.tackle.compose.ui.safety.FiltersContent
import com.sedsoftware.tackle.compose.ui.safety.rememberFilterBrowser
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import com.sedsoftware.tackle.profile.safety.integration.FiltersComponentPreview
import kotlinx.datetime.Instant
import org.jetbrains.compose.ui.tooling.preview.Preview

private val spoilers = Filter(
    id = "1",
    title = "Season finale spoilers",
    context = listOf(FilterContext.HOME, FilterContext.PUBLIC),
    expiresAt = null,
    filterAction = FilterAction.WARN,
    keywords = listOf(FilterKeyword("2", "last episode", true)),
    statuses = listOf(FilterStatus("3", "114905718401624579")),
)
private val rulesModel = Model(filters = listOf(spoilers), selectedId = spoilers.id, supportsBlur = true)

@Composable
private fun FiltersPreview(model: Model) = ScreenPreview {
    FiltersContent(FiltersComponentPreview(model)) {}
}

@Preview
@Composable
private fun PreviewFilters() = FiltersPreview(rulesModel.copy(selectedId = null))

@Preview
@Composable
private fun PreviewFilterRules() = FiltersPreview(rulesModel)

@Preview
@Composable
private fun PreviewFilterEditor() = FiltersPreview(rulesModel.copy(draft = Draft.Group(spoilers).copy(action = FilterAction.BLUR)))

@Preview
@Composable
private fun PreviewFilterKeywordError() = RulePreview(rulesModel.copy(draft = Draft.Keyword(text = "recap"), failed = true))

@Preview
@Composable
private fun PreviewFilterPost() = RulePreview(postDraft("114905718401624580"))

@Composable
private fun NarrowFilters(model: Model) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            FiltersContent(FiltersComponentPreview(model)) {}
        }
    }
}

private fun catalog(title: String) = Model(
    filters = listOf(
        spoilers.copy(title = title, keywords = emptyList(), statuses = emptyList(), filterAction = FilterAction.BLUR),
        spoilers.copy(id = "2", title = "Sport", filterAction = FilterAction.HIDE),
    ),
)

private fun detail(filter: Filter) = Model(filters = listOf(filter), selectedId = filter.id)

@Preview
@Composable
private fun PreviewCandidateFilterCatalogRu160() =
    NarrowFilters(catalog("Финал нового сезона сериала"))

@Preview
@Composable
private fun PreviewCandidateFilterOpenRetryRu160() =
    NarrowFilters(catalog("Финал нового сезона сериала").copy(failed = true, failedOpenId = "1"))

@Preview
@Composable
private fun PreviewCandidateFilterPostsRu160() =
    NarrowFilters(detail(spoilers.copy(title = "Финал нового сезона сериала", keywords = emptyList())))

@Preview
@Composable
private fun PreviewCandidateFilterWordsRu160() =
    NarrowFilters(detail(spoilers.copy(title = "Финал нового сезона сериала", statuses = emptyList())))

@Preview
@Composable
private fun PreviewCandidateFilterNoRulesRu160() =
    NarrowFilters(detail(catalog("Финал нового сезона сериала").filters.first()))

@Preview
@Composable
private fun PreviewCandidateFilterListRetryRu160() =
    NarrowFilters(Model(failed = true))

@Preview
@Composable
private fun PreviewCandidateFilterCatalogEn160() =
    NarrowFilters(catalog("New season finale spoilers"))

@Preview
@Composable
private fun PreviewCandidateFilterOpenRetryEn160() =
    NarrowFilters(catalog("New season finale spoilers").copy(failed = true, failedOpenId = "1"))

@Preview
@Composable
private fun PreviewCandidateFilterPostsEn160() =
    NarrowFilters(detail(spoilers.copy(title = "New season finale spoilers", keywords = emptyList())))

@Preview
@Composable
private fun PreviewCandidateFilterWordsEn160() =
    NarrowFilters(detail(spoilers.copy(title = "New season finale spoilers", statuses = emptyList())))

@Preview
@Composable
private fun PreviewCandidateFilterNoRulesEn160() =
    NarrowFilters(detail(catalog("New season finale spoilers").filters.first()))

@Preview
@Composable
private fun PreviewCandidateFilterListRetryEn160() =
    NarrowFilters(Model(failed = true))

// Android modal windows are separate surfaces. Render their production bodies over the same rules.
@Composable
private fun RulePreview(model: Model, narrow: Boolean = false, desktop: Boolean = false) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            MulberryTheme {
                val component = FiltersComponentPreview(model)
                FilterBrowser(component, model, rememberFilterBrowser(component, model)) {}
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = if (desktop) Alignment.Center else Alignment.BottomCenter,
                ) {
                    Surface(
                        if (desktop) Modifier.padding(12.dp).widthIn(max = 420.dp) else Modifier,
                        shape = if (desktop) MaterialTheme.shapes.extraLarge else TackleShapes.sheet,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!desktop) BottomSheetDefaults.DragHandle()
                            FilterForm(model, EditorActions(component, model), interactive = false)
                        }
                    }
                }
            }
        }
    }
}

private fun postDraft(value: String) = detail(spoilers.copy(keywords = emptyList())).copy(draft = Draft.Post(value))

private fun timedDraft(title: String): Model {
    val timed = spoilers.copy(title = title, expiresAt = Instant.parse("2099-03-08T12:00:00Z"))
    return detail(timed).copy(draft = Draft.Group(timed).copy(action = FilterAction.HIDE))
}

@Composable
private fun DurationPreview() = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            MulberryTheme { FilterExpiryChoices(Expiry.KEEP, true) {} }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateFilterNewRu160() =
    NarrowFilters(Model(draft = Draft.Group(), supportsBlur = true))

@Preview
@Composable
private fun PreviewCandidateFilterTimedRu160() =
    NarrowFilters(timedDraft("Финал сезона"))

@Preview
@Composable
private fun PreviewCandidateFilterDurationRu160() =
    DurationPreview()

@Preview
@Composable
private fun PreviewCandidateFilterKeywordRu160() =
    RulePreview(rulesModel.copy(draft = Draft.Keyword(text = "  ")), narrow = true)

@Preview
@Composable
private fun PreviewCandidateFilterPostLinkRu160() =
    RulePreview(postDraft("https://example.org/@alex/42"), narrow = true)

@Preview
@Composable
private fun PreviewCandidateFilterDialogRu160() =
    RulePreview(rulesModel.copy(draft = Draft.Keyword("2", "recap", false)), narrow = true, desktop = true)

@Preview
@Composable
private fun PreviewCandidateFilterNewEn160() =
    NarrowFilters(Model(draft = Draft.Group(), supportsBlur = true))

@Preview
@Composable
private fun PreviewCandidateFilterTimedEn160() =
    NarrowFilters(timedDraft("Season finale"))

@Preview
@Composable
private fun PreviewCandidateFilterDurationEn160() =
    DurationPreview()

@Preview
@Composable
private fun PreviewCandidateFilterKeywordEn160() =
    RulePreview(rulesModel.copy(draft = Draft.Keyword(text = "  ")), narrow = true)

@Preview
@Composable
private fun PreviewCandidateFilterPostLinkEn160() =
    RulePreview(postDraft("https://example.org/@alex/42"), narrow = true)

@Preview
@Composable
private fun PreviewCandidateFilterDialogEn160() =
    RulePreview(rulesModel.copy(draft = Draft.Keyword("2", "recap", false)), narrow = true, desktop = true)

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.safety.FiltersContent
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import com.sedsoftware.tackle.profile.safety.integration.FiltersComponentPreview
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
private fun PreviewFilterKeywordError() = FiltersPreview(rulesModel.copy(draft = Draft.Keyword(text = "recap"), failed = true))

@Preview
@Composable
private fun PreviewFilterPost() = FiltersPreview(rulesModel.copy(draft = Draft.Post("114905718401624580")))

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

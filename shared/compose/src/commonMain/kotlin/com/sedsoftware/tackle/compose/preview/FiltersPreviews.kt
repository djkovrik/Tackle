package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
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

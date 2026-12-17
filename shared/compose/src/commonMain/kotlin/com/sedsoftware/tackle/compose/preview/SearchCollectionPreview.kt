package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.search.SearchComponent
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewExploreCollectionResult() = ScreenPreview {
    val collection = AccountCollection("23", "4", "Cycling clubs along the Rhine")
    val model = SearchComponent.Model(
        query = "https://cycling.social/collections/23",
        submitted = true,
        results = Search(emptyList(), emptyList(), emptyList(), listOf(collection)),
    )
    MainContent(MainComponentPreview(MainComponent.Child.ExploreTab(ExploreTabComponentPreview(model))))
}

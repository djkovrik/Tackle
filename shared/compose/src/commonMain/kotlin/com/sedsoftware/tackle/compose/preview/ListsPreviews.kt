package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.lists.ListEditor
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.integration.ListsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val cycling = MastodonList("1", "Weekend rides", ListRepliesPolicy.FOLLOWED, true)
private val catalog = Model(
    loading = false,
    capabilities = ListCapabilities.from(Instance(version = "4.2.0")),
    lists = listOf(
        cycling,
        MastodonList("2", "Photography", ListRepliesPolicy.LIST, false),
        MastodonList("3", "City planning and public transport around the world", ListRepliesPolicy.NONE, false),
    ),
)

@Composable
private fun ListsPreview(model: Model) = ScreenPreview {
    ListsContent(ListsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewLists() = ListsPreview(catalog)

@Preview
@Composable
private fun PreviewListsEmpty() = ListsPreview(catalog.copy(lists = emptyList()))

@Preview
@Composable
private fun PreviewListsError() = ListsPreview(Model(loading = false, failed = true))

@Preview
@Composable
private fun PreviewListsMembership() = ListsPreview(
    catalog.copy(accountHandle = readers.first().acct, following = true, memberships = setOf(cycling.id))
)

@Preview
@Composable
private fun PreviewListsMembers() = ListsPreview(catalog.copy(selected = cycling, members = readers, hasMore = true))

@Preview
@Composable
private fun PreviewListsEditor() = SheetPreview {
    ListEditor(ListsComponentPreview(catalog), catalog, cycling) {}
}

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.lists.ListEditor
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent.Editor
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
    val editor = Editor(cycling, ParamsList(cycling.title, cycling.repliesPolicy, cycling.exclusive))
    val model = catalog.copy(editor = editor)
    MulberryTheme { ListEditor(ListsComponentPreview(model), model, editor, interactive = false) }
}

@Preview
@Composable
private fun PreviewCandidateListsManage() = ListsPreview(catalog.copy(managing = true))

@Preview
@Composable
private fun PreviewCandidateListsUnsupported() = ListsPreview(Model(loading = false))

@Preview
@Composable
private fun PreviewCandidateListsLoading() = ListsPreview(Model())

private const val LIST_WIDTH = 320
private const val LIST_FONT_SCALE = 1.6f

@Composable
private fun NarrowLists(title: String, managing: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / LIST_WIDTH, LIST_FONT_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            ListsPreview(catalog.copy(managing = managing, lists = listOf(cycling.copy(title = title)) + catalog.lists.drop(1)))
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateListsEn160() = NarrowLists("City walks along canals and historical streets", false)

@Preview
@Composable
private fun PreviewCandidateListsRu160() = NarrowLists("Городские прогулки по набережным и переулкам Санкт-Петербурга", false)

@Preview
@Composable
private fun PreviewCandidateListsManageEn160() = NarrowLists("CommunityCyclingNorthWest", true)

@Preview
@Composable
private fun PreviewCandidateListsManageRu160() = NarrowLists("ОбщественныйТранспортСевероЗапада", true)

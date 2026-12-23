package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.sedsoftware.tackle.compose.ui.lists.ListEditor
import com.sedsoftware.tackle.compose.ui.lists.ListPicker
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent.Editor
import com.sedsoftware.tackle.root.ListsComponent.Membership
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

private val picker = catalog.copy(accountHandle = "alex@cycling.social", following = true, memberships = setOf(cycling.id))

@Composable
private fun ListPickerPreview(model: Model, narrow: Boolean = false) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / LIST_WIDTH, LIST_FONT_SCALE) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            SheetPreview { MulberryTheme { ListPicker(ListsComponentPreview(model), model) } }
        }
    }
}

@Preview
@Composable
private fun PreviewListsMembership() = ListPickerPreview(picker)

@Preview
@Composable
private fun PreviewCandidatePickerDialog() = ScreenPreview {
    MulberryTheme {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                ListPicker(ListsComponentPreview(picker), picker)
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidatePickerEmpty() = ListPickerPreview(picker.copy(lists = emptyList(), memberships = emptySet()))

@Preview
@Composable
private fun PreviewCandidatePickerLoading() = ListPickerPreview(Model(accountHandle = picker.accountHandle))

@Preview
@Composable
private fun PreviewCandidatePickerReadError() =
    ListPickerPreview(Model(loading = false, failed = true, accountHandle = picker.accountHandle))

@Preview
@Composable
private fun PreviewCandidatePickerEn160() = ListPickerPreview(picker.copy(following = false), narrow = true)

private val russianPicker = picker.copy(
    lists = listOf(
        cycling.copy(title = "Велопрогулки"),
        catalog.lists[1].copy(title = "Фотография"),
        catalog.lists[2].copy(title = "Общественный транспорт Санкт-Петербурга"),
    ),
)

@Preview
@Composable
private fun PreviewCandidatePickerRu160() = ListPickerPreview(russianPicker.copy(following = false), narrow = true)

@Preview
@Composable
private fun PreviewCandidatePickerPendingRu160() = ListPickerPreview(
    russianPicker.copy(busy = true, pendingMembership = Membership(russianPicker.lists[1], "009", true)), narrow = true,
)

@Preview
@Composable
private fun PreviewCandidatePickerFailureEn160() = ListPickerPreview(
    picker.copy(changeFailed = true, membershipFailures = mapOf("2" to Membership(picker.lists[1], "009", true))), narrow = true,
)

@Preview
@Composable
private fun PreviewCandidatePickerCheckRu160() = ListPickerPreview(
    russianPicker.copy(
        following = false, changeFailed = true,
        membershipFailures = mapOf("1" to Membership(russianPicker.lists.first(), "009", false, uncertain = true)),
    ),
    narrow = true,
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

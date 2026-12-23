package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.discover.CollectionPickerForm
import com.sedsoftware.tackle.compose.ui.discover.CollectionDiscard
import com.sedsoftware.tackle.compose.ui.discover.CollectionsContent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentPreview
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val COLLECTION_WIDTH = 320
private const val COLLECTION_FONT_SCALE = 1.6f

private val riders = AccountCollection(
    id = "rides",
    accountId = readers.first().id,
    name = "City cycling",
    description = "People sharing local routes and weekend rides.",
    discoverable = true,
    items = listOf(CollectionItem("1", readers[1].id, "accepted"), CollectionItem("2", readers[2].id, "accepted")),
    accounts = readers.take(3),
)
private val sensitive = riders.copy(
    id = "photo", name = "Photography", discoverable = false, sensitive = true,
    description = "Night photography and flash portraits.",
)
private val library = Model(
    available = true,
    viewerId = riders.accountId,
    ownProfile = true,
    collections = listOf(
        riders, sensitive,
        AccountCollection("books", riders.accountId, "Reading club", "Bookshops around the world.", discoverable = true),
        AccountCollection("maps", riders.accountId, "Maps", "Cartographers and illustrators."),
    ),
    nextOffset = 4,
)
private val collectionDetail = library.copy(detailId = riders.id, selected = riders)

@Composable
private fun CollectionPreview(model: Model) = ScreenPreview {
    CollectionsContent(CollectionsComponentPreview(model), onAccount = {})
}

@Preview
@Composable
private fun PreviewCollections() = CollectionPreview(library)

@Preview
@Composable
private fun PreviewCollectionsEditor() = CollectionPreview(
    collectionDetail.copy(draft = CollectionDraft(riders.name, riders.description, sensitive = true), feedback = Feedback.SAVE_FAILED)
)

@Preview
@Composable
private fun PreviewCollectionsRequest() = PickerPreview()

@Preview
@Composable
private fun PreviewCandidateCollectionAddDialog() = PickerPreview(FeatureApproval.AUTOMATIC, dialog = true)

@Preview
@Composable
private fun PreviewCandidateCollectionDenied() = PickerPreview(FeatureApproval.DENIED)

@Preview
@Composable
private fun PreviewCandidateCollectionLookupError() = PickerPreview(feedback = Feedback.LOOKUP_FAILED)

@Preview
@Composable
private fun PreviewCandidateCollectionSendError() = PickerPreview(feedback = Feedback.SAVE_FAILED)

@Preview
@Composable
private fun PreviewCandidateCollectionCheckMember() = PickerPreview(check = true)

@Preview
@Composable
private fun PreviewCandidateCollectionPickerPaused() = PickerPreview(paused = true)

@Preview
@Composable
private fun PreviewCandidateCollectionPickerEn160() = PickerPreview(narrow = true)

@Preview
@Composable
private fun PreviewCandidateCollectionPickerRu160() = PickerPreview(narrow = true)

@Composable
private fun PickerPreview(
    permission: FeatureApproval = FeatureApproval.MANUAL,
    dialog: Boolean = false,
    feedback: Feedback? = null,
    check: Boolean = false,
    paused: Boolean = false,
    narrow: Boolean = false,
) = ScreenPreview {
    val owner = collectionDetail.copy(managing = true)
    val person = readers.last().copy(
        featureApproval = permission,
        acct = if (narrow) "mira.sokolova@photographers.community.social" else readers.last().acct,
    )
    val form = owner.copy(
        available = !paused, pickerInstance = Unit, address = "@${person.acct}",
        candidate = person.takeUnless { paused || feedback == Feedback.LOOKUP_FAILED },
        feedback = feedback, checkingMembership = check,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) {
            Density(constraints.maxWidth.toFloat() / COLLECTION_WIDTH, COLLECTION_FONT_SCALE)
        } else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            CollectionsContent(CollectionsComponentPreview(owner), onAccount = {})
            MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = if (dialog) Alignment.Center else Alignment.BottomCenter,
                ) {
                    Surface(
                        if (dialog) Modifier.padding(16.dp) else Modifier,
                        shape = if (dialog) MaterialTheme.shapes.extraLarge else TackleShapes.sheet,
                    ) { CollectionPickerForm(CollectionsComponentPreview(form), form) }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCollectionsRevoke() = CollectionPreview(
    collectionDetail.copy(viewerId = readers[1].id, ownProfile = false)
)

@Preview
@Composable
private fun PreviewCollectionsUnsupported() = CollectionPreview(Model(false, "me", true))

@Preview
@Composable
private fun PreviewCandidateCollectionsEmpty() = CollectionPreview(library.copy(collections = emptyList(), nextOffset = null))

@Preview
@Composable
private fun PreviewCandidateCollectionsFeatured() = CollectionPreview(
    library.copy(viewerId = readers[1].id, section = Section.FEATURED, collections = listOf(riders, sensitive), nextOffset = null)
)

@Preview
@Composable
private fun PreviewCandidateCollectionsPageRetry() = CollectionPreview(library.copy(feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateCollectionsOwner() = CollectionPreview(collectionDetail)

@Preview
@Composable
private fun PreviewCandidateCollectionsHidden() = CollectionPreview(
    library.copy(detailId = sensitive.id, selected = sensitive, managing = true)
)

private val managed = library.copy(
    detailId = sensitive.id,
    selected = sensitive.copy(
        items = sensitive.items + listOf(
            CollectionItem("3", readers.last().id, "pending"),
            CollectionItem("4", null, "rejected"),
            CollectionItem("5", null, "revoked"),
        ),
        accounts = readers,
    ),
    managing = true,
    revealed = true,
)

@Preview
@Composable
private fun PreviewCandidateCollectionsManage() = CollectionPreview(managed)

@Preview
@Composable
private fun PreviewCandidateCollectionsGuest() = CollectionPreview(collectionDetail.copy(viewerId = "guest", ownProfile = false))

@Composable
private fun NarrowCollection(model: Model) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / COLLECTION_WIDTH, COLLECTION_FONT_SCALE)
        CompositionLocalProvider(LocalDensity provides density) { CollectionPreview(model) }
    }
}

@Preview
@Composable
private fun PreviewCandidateCollectionsEn160() = NarrowCollection(library)

@Preview
@Composable
private fun PreviewCandidateCollectionsRu160() = NarrowCollection(library)

@Preview
@Composable
private fun PreviewCandidateCollectionManageEn160() = NarrowCollection(managed)

@Preview
@Composable
private fun PreviewCandidateCollectionManageRu160() = NarrowCollection(managed)

private val newCollection = library.copy(draft = CollectionDraft(""))
private val filledCollection = collectionDetail.copy(draft = CollectionDraft(riders.name, riders.description, discoverable = true))
private val russianCollection = library.copy(draft = CollectionDraft("Велогород", "Маршруты для поездок на работу."))

@Preview
@Composable
private fun PreviewCandidateCollectionNew() = CollectionPreview(newCollection)

@Preview
@Composable
private fun PreviewCandidateCollectionEdit() = CollectionPreview(filledCollection)

@Preview
@Composable
private fun PreviewCandidateCollectionLimits() = CollectionPreview(
    library.copy(draft = CollectionDraft("City cycling 🚲 Routes for work and weekends", riders.description.repeat(3)))
)

@Preview
@Composable
private fun PreviewCandidateCollectionPaused() = CollectionPreview(filledCollection.copy(available = false))

@Preview
@Composable
private fun PreviewCandidateCollectionSaving() = CollectionPreview(filledCollection.copy(busy = true))

@Preview
@Composable
private fun PreviewCandidateCollectionEditorEn160() = NarrowCollection(filledCollection)

@Preview
@Composable
private fun PreviewCandidateCollectionEditorRu160() = NarrowCollection(russianCollection)

@Preview
@Composable
private fun PreviewCandidateCollectionKeyboardEn160() = CompactEditor(filledCollection)

@Preview
@Composable
private fun PreviewCandidateCollectionKeyboardRu160() = CompactEditor(russianCollection)

@Composable
private fun CompactEditor(model: Model) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / COLLECTION_WIDTH, COLLECTION_FONT_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            Box(Modifier.height(388.dp)) {
                CollectionsContent(CollectionsComponentPreview(model.copy(feedback = Feedback.RESUMED)), onAccount = {})
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateCollectionDiscardRu160() = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / COLLECTION_WIDTH, COLLECTION_FONT_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            CollectionsContent(CollectionsComponentPreview(russianCollection), onAccount = {})
            MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.BottomCenter,
                ) { CollectionDiscard({}, {}) }
            }
        }
    }
}

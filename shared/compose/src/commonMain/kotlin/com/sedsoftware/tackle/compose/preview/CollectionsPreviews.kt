package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
    collectionDetail.copy(draft = CollectionDraft(riders.name, riders.description), feedback = Feedback.SAVE_FAILED)
)

@Preview
@Composable
private fun PreviewCollectionsRequest() = CollectionPreview(
    collectionDetail.copy(
        managing = true, address = readers.last().acct, candidate = readers.last().copy(featureApproval = FeatureApproval.MANUAL),
    )
)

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

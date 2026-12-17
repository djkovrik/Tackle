package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.discover.CollectionsContent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentPreview
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import org.jetbrains.compose.ui.tooling.preview.Preview

private val riders = AccountCollection(
    id = "rides",
    accountId = readers.first().id,
    name = "City cycling",
    description = "People sharing local routes and weekend rides.",
    discoverable = true,
    items = listOf(CollectionItem("1", readers[1].id, "accepted"), CollectionItem("2", readers[2].id, "accepted")),
    accounts = readers.take(3),
)
private val library = Model(
    available = true,
    viewerId = riders.accountId,
    ownProfile = true,
    collections = listOf(riders, AccountCollection("photo", riders.accountId, "Photography")),
    nextOffset = 2,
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
    collectionDetail.copy(address = readers.last().acct, candidate = readers.last().copy(featureApproval = FeatureApproval.MANUAL))
)

@Preview
@Composable
private fun PreviewCollectionsRevoke() = CollectionPreview(
    collectionDetail.copy(viewerId = readers[1].id, ownProfile = false)
)

@Preview
@Composable
private fun PreviewCollectionsUnsupported() = CollectionPreview(Model(false, "me", true))

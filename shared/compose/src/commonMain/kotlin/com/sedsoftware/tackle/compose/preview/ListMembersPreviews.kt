package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.compose.ui.lists.MemberRemovalCard
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.integration.ListsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val rides = MastodonList("rides", "Weekend rides", ListRepliesPolicy.FOLLOWED, true)
private val participants = Model(loading = false, selected = rides, members = readers, localDomain = "social.example")

@Preview
@Composable
private fun PreviewCandidateMembersEmpty() = MemberPreview(participants.copy(members = emptyList()))

@Preview
@Composable
private fun PreviewCandidateMembersLoading() = MemberPreview(participants.copy(members = emptyList(), loading = true))

@Preview
@Composable
private fun PreviewCandidateMembersError() = MemberPreview(participants.copy(members = emptyList(), failed = true))

@Preview
@Composable
private fun PreviewCandidateMembersPageError() = MemberPreview(participants.copy(failed = true, hasMore = true))

@Preview
@Composable
private fun PreviewCandidateMembersEn160() = MemberPreview(participants, narrow = true)

@Preview
@Composable
private fun PreviewCandidateMembersRu160() = MemberPreview(participants, narrow = true, ru = true)

@Preview
@Composable
private fun PreviewCandidateMembersConfirm() = MemberPreview(participants, confirm = true)

@Preview
@Composable
private fun PreviewCandidateMembersFailureRu160() = MemberPreview(
    participants.copy(changeFailed = true), narrow = true, ru = true, confirm = true,
)

@Preview
@Composable
private fun PreviewCandidateMembersCheckEn160() = MemberPreview(
    participants.copy(changeFailed = true, uncertain = true), narrow = true, confirm = true,
)

private const val MEMBERS_WIDTH = 320f
private const val MEMBERS_SCALE = 1.6f
private const val MEMBERS_SCRIM = 0.4f

@Composable
private fun MemberPreview(model: Model, narrow: Boolean = false, ru: Boolean = false, confirm: Boolean = false) = ScreenPreview {
    val title = if (ru) "Велопрогулки по выходным" else rides.title
    val scene = model.copy(selected = rides.copy(title = title))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth / MEMBERS_WIDTH, MEMBERS_SCALE) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            ListsContent(ListsComponentPreview(scene))
            if (confirm) MulberryTheme {
                // Paparazzi captures only the host window. Render the production dialog body inline.
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = MEMBERS_SCRIM)),
                    contentAlignment = Alignment.Center,
                ) {
                    MemberRemovalCard(scene, title, "@${readers[2].acct}", {}, interactive = false) {}
                }
            }
        }
    }
}

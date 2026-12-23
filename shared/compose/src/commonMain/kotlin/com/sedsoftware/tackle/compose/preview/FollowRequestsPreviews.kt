package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.notifications.FollowRequestsContent
import com.sedsoftware.tackle.compose.ui.notifications.RejectPrompt
import com.sedsoftware.tackle.compose.ui.profile.ProfileContent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Confirmation
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val REQUEST_WIDTH = 320
private const val REQUEST_SCALE = 1.6f
private val requester = readers[2].copy(acct = "riverside@verylongcommunityname.example")
private val requesters = listOf(requester, readers.first())

@Composable
private fun FollowQueuePreview(model: Model) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / REQUEST_WIDTH, REQUEST_SCALE)) {
                if (model.confirmation == null) {
                    Surface(Modifier.fillMaxSize()) {
                        FollowRequestsContent(NotificationsTabComponentPreview(model))
                    }
                } else {
                    Surface(Modifier.padding(12.dp), shape = TackleShapes.media) {
                        RejectPrompt(requester, {}, {})
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateFollowQueueIncomingRu160() = FollowQueuePreview(
    Model(items = requesters, hasMore = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueIncomingEn160() = FollowQueuePreview(
    Model(items = requesters, hasMore = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueHistoryRu160() = FollowQueuePreview(
    Model(items = requesters, notifications = true, unverified = setOf(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueHistoryEn160() = FollowQueuePreview(
    Model(items = requesters, notifications = true, unverified = setOf(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueRejectRu160() = FollowQueuePreview(
    Model(confirmation = Confirmation(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueRejectEn160() = FollowQueuePreview(
    Model(confirmation = Confirmation(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueOutcomeRu160() = FollowQueuePreview(
    Model(items = readers, outcomes = mapOf(readers.first().id to true, readers[1].id to false)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueOutcomeEn160() = FollowQueuePreview(
    Model(items = readers, outcomes = mapOf(readers.first().id to true, readers[1].id to false)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueInactiveRu160() = FollowQueuePreview(
    Model(items = requesters, notifications = true, inactive = setOf(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueInactiveEn160() = FollowQueuePreview(
    Model(items = requesters, notifications = true, inactive = setOf(requester.id)),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueuePendingRu160() = FollowQueuePreview(
    Model(items = requesters, busyId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueuePendingEn160() = FollowQueuePreview(
    Model(items = requesters, busyId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueUncertainRu160() = FollowQueuePreview(
    Model(items = requesters, uncertainId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueUncertainEn160() = FollowQueuePreview(
    Model(items = requesters, uncertainId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueFailedRu160() = FollowQueuePreview(
    Model(items = requesters, failedId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueFailedEn160() = FollowQueuePreview(
    Model(items = requesters, failedId = requester.id),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueuePageRetryRu160() = FollowQueuePreview(
    Model(items = listOf(requester), failed = true, hasMore = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueuePageRetryEn160() = FollowQueuePreview(
    Model(items = listOf(requester), failed = true, hasMore = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueReadErrorRu160() = FollowQueuePreview(
    Model(failed = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueReadErrorEn160() = FollowQueuePreview(
    Model(failed = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueEmptyRu160() = FollowQueuePreview(
    Model(),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueEmptyEn160() = FollowQueuePreview(
    Model(),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueHistoryEmptyRu160() = FollowQueuePreview(
    Model(notifications = true),
)

@Preview
@Composable
private fun PreviewCandidateFollowQueueHistoryEmptyEn160() = FollowQueuePreview(
    Model(notifications = true),
)

@Composable
private fun ProfileQueueEntry() = ScreenPreview {
    BoxWithConstraints {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / REQUEST_WIDTH, REQUEST_SCALE)) {
            ProfileContent(ProfileTabComponentPreview(), initialScroll = Int.MAX_VALUE, openRequests = {})
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateFollowQueueProfileRu160() = ProfileQueueEntry()

@Preview
@Composable
private fun PreviewCandidateFollowQueueProfileEn160() = ProfileQueueEntry()

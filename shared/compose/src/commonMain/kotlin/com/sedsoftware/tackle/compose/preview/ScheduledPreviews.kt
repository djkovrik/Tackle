package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.scheduled.ScheduledContent
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.ScheduledStatusPoll
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.scheduled.ScheduledComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Draft
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Model as DetailsModel
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentPreview
import com.sedsoftware.tackle.scheduled.integration.ScheduledDetailsComponentPreview
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.ui.tooling.preview.Preview

private val posts = listOf(
    ScheduledStatus(
        id = "morning",
        scheduledAt = LocalDateTime.parse("2027-01-18T09:30"),
        params = ScheduledStatusParams("Join our winter photo walk this Saturday! We’ll meet at the station at 10 am. #photography"),
    ),
    ScheduledStatus(
        id = "evening",
        scheduledAt = LocalDateTime.parse("2027-01-18T18:00"),
        params = ScheduledStatusParams("What’s your favourite lens for street photography?"),
    ),
    ScheduledStatus(
        id = "photo",
        scheduledAt = LocalDateTime.parse("2027-01-19T12:15"),
        params = ScheduledStatusParams("", mediaIds = listOf("1")),
    ),
)

private val queuePosts = listOf(
    posts.last(),
    posts.first().copy(params = posts.first().params.copy(mediaIds = listOf("1", "2"))),
    posts[1].copy(params = posts[1].params.copy(poll = ScheduledStatusPoll(false, false, options = listOf("35mm", "50mm")))),
    posts.last().copy(
        id = "warning", scheduledAt = LocalDateTime.parse("2027-01-19T00:00"),
        params = ScheduledStatusParams("Hidden", mediaIds = listOf("3"), spoilerText = "Film spoilers"),
    ),
    posts.last().copy(
        id = "private", scheduledAt = LocalDateTime.parse("2027-01-19T13:15"),
        params = ScheduledStatusParams("Meet by the bridge.", visibility = StatusVisibility.PRIVATE),
    ),
    posts.last().copy(
        id = "hidden", scheduledAt = LocalDateTime.parse("2027-01-20T10:15"),
        params = ScheduledStatusParams("", mediaIds = listOf("4"), sensitive = true),
    ),
)

@Composable
private fun ScheduledPreview(model: Model, narrow: Boolean = false) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            ScheduledContent(
                ScheduledComponentPreview(model),
                fixedNow = Instant.parse("2027-01-18T05:00:00Z"),
                fixedZone = TimeZone.of("+03:00"),
            )
        }
    }
}

@Preview
@Composable
private fun PreviewScheduledPosts() = ScheduledPreview(Model(items = queuePosts))

@Preview
@Composable
private fun PreviewScheduledEmpty() = ScheduledPreview(Model())

@Preview
@Composable
private fun PreviewScheduledError() = ScheduledPreview(Model(failed = true))

@Preview
@Composable
private fun PreviewScheduledPageError() = ScheduledPreview(Model(items = posts.take(2), failed = true, hasMore = true))

@Preview
@Composable
private fun PreviewCandidateScheduledLoading() = ScheduledPreview(Model(loading = true))

@Preview
@Composable
private fun PreviewCandidateScheduledAppending() = ScheduledPreview(Model(items = posts.take(2), loading = true, hasMore = true))

@Preview
@Composable
private fun PreviewCandidateScheduledEn160() = ScheduledPreview(Model(items = queuePosts), narrow = true)

@Preview
@Composable
private fun PreviewCandidateScheduledRu160() {
    val warning = posts.first().copy(
        params = ScheduledStatusParams(
            "Скрытый текст", spoilerText = "Спойлеры к финалу сезона", mediaIds = listOf("5"),
            visibility = StatusVisibility.PRIVATE,
        ),
    )
    val text = posts[1].copy(
        params = ScheduledStatusParams("Встречаемся у старого моста. Я принесу чай и запасные варежки."),
    )
    ScheduledPreview(Model(items = listOf(warning, text)), narrow = true)
}

private val detailsZone = TimeZone.of("+03:00")
private val retryDraft = Draft(LocalDateTime.parse("2027-01-19T00:20"), detailsZone)
private val latePost = posts.first().copy(scheduledAt = LocalDateTime.parse("2027-01-18T23:40"))

@Composable
private fun DetailsPreview(model: DetailsModel, narrow: Boolean = false) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            ScheduledContent(
                ScheduledComponentPreview(Model(items = posts), ScheduledDetailsComponentPreview(model)),
                fixedNow = Instant.parse("2027-01-18T05:00:00Z"),
                fixedZone = detailsZone,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewScheduledDetails() = DetailsPreview(DetailsModel(status = queuePosts[2]))

@Preview
@Composable
private fun PreviewScheduledInvalidTime() = DetailsPreview(DetailsModel(status = posts.first(), invalidTime = true))

@Preview
@Composable
private fun PreviewScheduledGone() = DetailsPreview(DetailsModel(gone = true))

@Preview
@Composable
private fun PreviewScheduledLoadError() = DetailsPreview(DetailsModel(failed = true))

@Preview
@Composable
private fun PreviewScheduledSaveError() = DetailsPreview(DetailsModel(status = latePost, failed = true, draft = retryDraft))

@Preview
@Composable
private fun PreviewScheduledConfirmDelete() = DetailsPreview(DetailsModel(status = posts.first(), panel = Panel.Confirm()))

@Preview
@Composable
private fun PreviewScheduledConfirmAfterError() = DetailsPreview(
    DetailsModel(status = posts.first(), failed = true, deleting = true, panel = Panel.Confirm()),
)

@Preview
@Composable
private fun PreviewCandidateScheduledDetailsLoading() = DetailsPreview(DetailsModel(loading = true))

@Preview
@Composable
private fun PreviewCandidateScheduledDetailsSaving() = DetailsPreview(DetailsModel(status = latePost, draft = retryDraft, saving = true))

@Preview
@Composable
private fun PreviewCandidateScheduledDetailsRetry() = DetailsPreview(
    DetailsModel(status = latePost, failed = true, draft = retryDraft, panel = Panel.Picker(detailsZone)),
)

@Preview
@Composable
private fun PreviewCandidateScheduledDetailsRu160() = DetailsPreview(
    DetailsModel(
        status = latePost.copy(params = ScheduledStatusParams("Скрытый текст", spoilerText = "Спойлеры к финалу сезона")),
    ),
    narrow = true,
)

@Preview
@Composable
private fun PreviewCandidateScheduledDetailsEn160() = DetailsPreview(
    DetailsModel(status = latePost, panel = Panel.Confirm()), narrow = true,
)

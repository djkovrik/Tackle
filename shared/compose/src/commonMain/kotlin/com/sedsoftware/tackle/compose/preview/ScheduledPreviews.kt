package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.scheduled.ScheduledContent
import com.sedsoftware.tackle.compose.ui.scheduled.ScheduledDetailsContent
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.scheduled.ScheduledComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentPreview
import com.sedsoftware.tackle.scheduled.integration.ScheduledDetailsComponentPreview
import kotlinx.datetime.LocalDateTime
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

@Composable
private fun ScheduledPreview(model: Model) = ScreenPreview {
    ScheduledContent(ScheduledComponentPreview(model))
}

@Preview
@Composable
private fun PreviewScheduledPosts() = ScheduledPreview(Model(items = posts))

@Preview
@Composable
private fun PreviewScheduledEmpty() = ScheduledPreview(Model())

@Preview
@Composable
private fun PreviewScheduledError() = ScheduledPreview(Model(failed = true))

@Preview
@Composable
private fun PreviewScheduledPageError() = ScheduledPreview(Model(items = posts, failed = true))

@Composable
private fun DetailsPreview(model: ScheduledDetailsComponent.Model) = ScreenPreview {
    ScheduledContent(ScheduledComponentPreview(Model(items = posts), ScheduledDetailsComponentPreview(model)))
}

@Preview
@Composable
private fun PreviewScheduledDetails() = DetailsPreview(ScheduledDetailsComponent.Model(status = posts.first()))

@Preview
@Composable
private fun PreviewScheduledInvalidTime() = DetailsPreview(ScheduledDetailsComponent.Model(status = posts.first(), invalidTime = true))

@Preview
@Composable
private fun PreviewScheduledGone() = DetailsPreview(ScheduledDetailsComponent.Model(gone = true))

@Preview
@Composable
private fun PreviewScheduledLoadError() = DetailsPreview(ScheduledDetailsComponent.Model(failed = true))

@Preview
@Composable
private fun PreviewScheduledSaveError() = DetailsPreview(ScheduledDetailsComponent.Model(status = posts.first(), failed = true))

@Preview
@Composable
private fun PreviewScheduledConfirmDelete() = ScreenPreview {
    ScheduledDetailsContent(ScheduledDetailsComponentPreview(ScheduledDetailsComponent.Model(status = posts.first())), confirming = true)
}

@Preview
@Composable
private fun PreviewScheduledConfirmAfterError() = ScreenPreview {
    val model = ScheduledDetailsComponent.Model(status = posts.first(), failed = true)
    ScheduledDetailsContent(ScheduledDetailsComponentPreview(model), confirming = true)
}

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateTextContent
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val NARROW_WIDTH = 320
private const val LARGE_FONT = 1.6f
private const val FINISH_PHOTO = 5

private val raceDescriptions = mapOf(
    1 to "Mira leads the pack across the bridge.",
    3 to "Two riders sprint side by side on the last bend.",
    FINISH_PHOTO to "Mira crosses the finish line with both hands in the air.",
)

private fun racePost(
    warning: String = "Race results",
    body: String = "Mira won the final.",
    descriptions: Map<Int, String> = raceDescriptions,
) = StatusPreviewStubs.status.run {
    StatusComponentPreview(
        copy(
            url = "",
            uri = "",
            account = account.copy(
                username = "mira", displayName = "Mira", acct = "mira@city.example", url = "", uri = "",
                avatar = "", avatarStatic = "", header = "", headerStatic = "",
            ),
            editedAt = null,
            editedAtPretty = null,
            spoilerText = warning,
            sensitive = true,
            content = body,
            contentAsPlainText = body,
            text = body,
            mediaAttachments = (1..FINISH_PHOTO).map { number ->
                MediaAttachment(
                    id = "race-$number",
                    type = MediaAttachmentType.IMAGE,
                    url = "race-$number.webp",
                    previewUrl = "",
                    remoteUrl = "",
                    description = descriptions[number].orEmpty(),
                    blurhash = "",
                    meta = null,
                )
            },
        )
    )
}

@Preview
@Composable
private fun PreviewStatusWarnings() = ScreenPreview {
    Column {
        StatusContent(racePost())
        HorizontalDivider()
        CompositionLocalProvider(LocalReadingPreferences provides UserPreferences(expandSpoilers = true)) {
            StatusContent(racePost())
            HorizontalDivider()
            StatusContent(racePost(warning = "", body = "More photos from the race.", descriptions = emptyMap()))
        }
    }
}

@Preview
@Composable
private fun PreviewStatusWarningsRu160() = NarrowWarning(racePost("Итоги гонки", "Мира победила в финале."))

@Preview
@Composable
private fun PreviewStatusWarningsEn160() = NarrowWarning(racePost())

@Composable
private fun NarrowWarning(post: StatusComponentPreview) = ScreenPreview {
    BoxWithConstraints {
        CompositionLocalProvider(
            LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_FONT),
            LocalReadingPreferences provides UserPreferences(expandSpoilers = true),
        ) {
            StatusContent(post)
        }
    }
}

@Preview
@Composable
private fun PreviewAlternateTextSparse() = RaceDescriptions(raceDescriptions)

@Preview
@Composable
private fun PreviewAlternateTextFifth() = RaceDescriptions(raceDescriptions.filterKeys { it == FINISH_PHOTO })

@Composable
private fun RaceDescriptions(descriptions: Map<Int, String>) = SheetPreview {
    val model = racePost(descriptions = descriptions).model.value
    AlternateTextContent(alternateText = requireNotNull(model.resolveAlternateText(model.status.mediaAttachments, true)))
}

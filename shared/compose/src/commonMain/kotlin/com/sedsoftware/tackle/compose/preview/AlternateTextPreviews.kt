package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateScrim
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateSheetShape
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateTextContent
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent.Model
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
internal fun DescriptionPreview(payload: AlternateText, type: MediaAttachmentType, narrow: Boolean = false) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(AlternateScrim),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
            CompositionLocalProvider(LocalDensity provides density) {
                Surface(shape = AlternateSheetShape, color = MaterialTheme.colorScheme.surface) {
                    AlternateTextContent(Model(payload, type)) {}
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateAlternateTextVideo() = DescriptionPreview(
    AlternateText("A ferry crosses the lake at sunset. Its wake traces a silver line across the water."),
    MediaAttachmentType.VIDEO,
)

@Preview
@Composable
private fun PreviewCandidateAlternateTextLong() = DescriptionPreview(
    AlternateText("On the far shore, a row of red houses stands between the water and the mountains. ".repeat(32)),
    MediaAttachmentType.IMAGE,
)

@Preview
@Composable
private fun PreviewCandidateAlternateTextRu160() = NarrowDescriptions(
    "Велосипедисты пересекают мост.", "На повороте Мира обгоняет соперницу.", "Мира пересекает финишную черту.",
)

@Preview
@Composable
private fun PreviewCandidateAlternateTextEn160() = NarrowDescriptions(
    "The riders cross a bridge.", "Mira takes the lead on the bend.", "Mira crosses the finish line.",
)

@Composable
private fun NarrowDescriptions(first: String, third: String, fifth: String) {
    val entries = listOf(
        AlternateText.Description(1, first),
        AlternateText.Description(number = 3, text = third),
        AlternateText.Description(number = 5, text = fifth),
    )
    DescriptionPreview(AlternateText(AlternateText.Source.MOSAIC, entries), MediaAttachmentType.IMAGE, narrow = true)
}

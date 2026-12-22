package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.media.AudioPanel
import com.sedsoftware.tackle.compose.ui.media.AudioPhase
import com.sedsoftware.tackle.compose.ui.media.AudioReading
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachmentMeta
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val NARROW = 320
private const val SCALE = 1.6f

@Preview
@Composable
private fun PreviewStatusAudio() = ScreenPreview {
    MulberryTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SamplePanel(AudioReading())
            SamplePanel(AudioReading(AudioPhase.Preparing))
            SamplePanel(AudioReading(AudioPhase.Playing, 12_000, 84_000, true))
            SamplePanel(AudioReading(AudioPhase.Paused, 52_000, 84_000, true))
            SamplePanel(AudioReading(AudioPhase.Playing, 12_000))
            SamplePanel(AudioReading(AudioPhase.Failed))
        }
    }
}

@Composable
private fun SamplePanel(reading: AudioReading) {
    AudioPanel(reading, blocked = false, onPlay = {}, onPause = {}, onStop = {}, onSeek = {})
}

@Preview
@Composable
private fun PreviewStatusMediaRu160() = NarrowMedia("Запись выступления и материалы конференции", MediaAttachmentType.GIFV)

@Preview
@Composable
private fun PreviewStatusMediaEn160() = NarrowMedia("Conference recording and presentation notes", MediaAttachmentType.VIDEO)

@Composable
private fun NarrowMedia(title: String, kind: MediaAttachmentType) = ScreenPreview {
    BoxWithConstraints {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW, SCALE)) {
            MulberryTheme {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val meta = MediaAttachmentMeta("", 42f, 0, "", 0, 0, 0f, "", "", "", null, null, null)
                    val clip = MediaAttachment("clip", kind, "clip", "preview", "", title, "", meta)
                    val file = MediaAttachment("notes", MediaAttachmentType.UNKNOWN, "https://example.org/notes", "", "", title, "", null)
                    StatusAttachment(
                        attachments = listOf(clip, file, file.copy(id = "missing", url = "", description = "")),
                        hasSensitiveContent = false,
                        hideSensitiveContent = false,
                        onContentClick = {},
                        onContentAltClick = {},
                        onSensitiveClick = {},
                    )
                    SamplePanel(AudioReading(AudioPhase.Paused, SAMPLE_ELAPSED_MS, SAMPLE_DURATION_MS, true))
                    SamplePanel(AudioReading(AudioPhase.Failed))
                }
            }
        }
    }
}

private const val SAMPLE_ELAPSED_MS = 3_612_000L
private const val SAMPLE_DURATION_MS = 360_084_000L

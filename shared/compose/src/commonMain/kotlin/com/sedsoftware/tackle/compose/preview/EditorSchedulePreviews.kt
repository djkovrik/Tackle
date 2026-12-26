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
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleFields
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleSelector
import com.sedsoftware.tackle.editor.PostSchedule
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.schedule_apply

@Preview
@Composable
private fun PreviewCandidateEditorScheduleRu160() = SchedulePreview()

@Preview
@Composable
private fun PreviewCandidateEditorScheduleErrorEn160() = SchedulePreview(error = true)

@Preview
@Composable
private fun PreviewCandidateEditorScheduleCalendarEn160() = SchedulePreview(calendar = true)

@Preview
@Composable
private fun PreviewCandidateEditorScheduleAppliedRu160() = SchedulePreview(applied = true)

private const val WIDTH_DP = 320f
private const val FONT_SCALE = 1.6f
private const val SCRIM = 0.32f

@Composable
private fun SchedulePreview(error: Boolean = false, calendar: Boolean = false, applied: Boolean = false) = ScreenPreview {
    val zone = TimeZone.of("UTC+03:00")
    val now = Instant.parse("2026-12-19T20:55:00Z")
    val saved = PostSchedule(Instant.parse("2026-12-19T21:10:00Z"), zone)
    val initial = ScheduleFields.initial(now, zone, if (error) Instant.parse("2026-12-19T20:58:00Z") else null)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / WIDTH_DP, FONT_SCALE)) {
            EditorContent(
                EditorComponentPreview(
                    nickname = "mira", domain = "social.example", statusText = "Morning #walk", statusCharactersLeft = 487,
                    sendButtonAvailable = true, schedule = saved.takeIf { applied },
                )
            )
            if (!applied) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    ScheduleSelector(
                        initial, zone, stringResource(Res.string.schedule_apply), {}, {},
                        fixedNow = now, calendarInitiallyOpen = calendar,
                    )
                }
            }
        }
    }
}

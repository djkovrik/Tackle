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
import com.sedsoftware.tackle.compose.ui.editor.WarningDecision
import com.sedsoftware.tackle.compose.ui.editor.child.poll.PollSettings
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCandidateEditorWarningEmpty() = DraftPreview(warning = "")

@Preview
@Composable
private fun PreviewCandidateEditorWarningRu160() = DraftPreview(warning = "Спойлеры к финалу сезона и последней серии", ru = true)

@Preview
@Composable
private fun PreviewCandidateEditorWarningConfirmEn160() = DraftPreview(warning = "Season finale", sheet = true)

@Preview
@Composable
private fun PreviewCandidateEditorPollRu160() = DraftPreview(ru = true)

@Preview
@Composable
private fun PreviewCandidateEditorPollLimit() = DraftPreview(reduced = true)

@Preview
@Composable
private fun PreviewCandidateEditorPollNoDuration() = DraftPreview(unavailable = true)

@Preview
@Composable
private fun PreviewCandidateEditorPollSettingsRu160() = DraftPreview(sheet = true, ru = true)

@Preview
@Composable
private fun PreviewCandidateEditorPollSettingsEn160() = DraftPreview(sheet = true)

@Composable
private fun DraftPreview(
    warning: String? = null,
    ru: Boolean = false,
    sheet: Boolean = false,
    reduced: Boolean = false,
    unavailable: Boolean = false,
) = ScreenPreview {
    val poll = warning == null
    val body = when {
        !poll -> if (ru) "Теперь понятно, кто оставил письмо!" else "Now we know who left the letter!"
        ru -> "Когда встретимся в парке?"
        else -> "When should we meet?"
    }
    val choices = when {
        !poll -> emptyList()
        reduced -> listOf("Monday", "Tuesday", "Wednesday", "Thursday")
        ru -> listOf("В пятницу вечером", "В субботу утром")
        else -> listOf("Friday evening", "Saturday morning")
    }
    val component = EditorComponentPreview(
        nickname = "mira", domain = "social.example", statusText = body,
        selectedLocale = if (ru) AppLocale("Русский", "ru") else AppLocale("English", "en"),
        statusCharactersLeft = 500 - body.length - warning.orEmpty().length,
        warningContentVisible = !poll, warningText = warning.orEmpty(),
        pollContentVisible = poll, pollOptions = choices.mapIndexed { index, text -> PollChoiceOption(index.toString(), text) },
        maxPollOptions = if (reduced) 3 else 4,
        duration = if (unavailable) PollDuration.NOT_SELECTED else PollDuration.ONE_DAY,
        availableDurations = if (unavailable) emptyList() else listOf(PollDuration.ONE_HOUR, PollDuration.ONE_DAY),
        insertionAvailable = !reduced, deletionAvailable = reduced, multiselectEnabled = poll, hidePollTotals = poll,
        sendButtonAvailable = !reduced && !unavailable && !sheet,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (ru || sheet) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            EditorContent(component)
            if (sheet) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (poll) PollSettings(component.poll.model.value) else WarningDecision {}
                }
            }
        }
    }
}

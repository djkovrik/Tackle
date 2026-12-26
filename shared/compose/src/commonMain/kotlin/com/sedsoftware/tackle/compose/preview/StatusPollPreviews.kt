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
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.content.StatusPoll
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.PollOption
import com.sedsoftware.tackle.domain.model.TranslatedPoll
import com.sedsoftware.tackle.domain.model.TranslatedPollOption
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val NARROW_WIDTH = 320
private const val LARGE_FONT = 1.6f

private val singleRoute = requireNotNull(StatusPreviewStubs.statusWithPollNotVoted.poll).copy(
    expiresAtStr = "19.12.2026 12:30",
    emojis = emptyList(),
    multiple = false,
    votersCount = null,
    votesCount = 100,
    options = listOf(PollOption("River", 54), PollOption("Forest", 31), PollOption("Lake", 15)),
    ownVotes = listOf(1),
)

private val multipleRoutes = singleRoute.copy(multiple = true, votersCount = 80, ownVotes = listOf(1, 2))

@Preview
@Composable
private fun PreviewStatusPollChoices() = PollPreview {
    RoutePoll(singleRoute)
    RoutePoll(multipleRoutes)
}

@Preview
@Composable
private fun PreviewStatusPollSubmission() = PollPreview {
    RoutePoll(singleRoute, submitting = true)
    RoutePoll(multipleRoutes, failed = true)
}

@Preview
@Composable
private fun PreviewStatusPollOwn() = PollPreview {
    RoutePoll(singleRoute.copy(voted = true))
    RoutePoll(multipleRoutes.copy(voted = true))
}

@Preview
@Composable
private fun PreviewStatusPollClosed() = PollPreview {
    val tie = singleRoute.copy(
        expired = true,
        options = listOf(PollOption("River", 50), PollOption("Forest", 50), PollOption("Lake", 0)),
        ownVotes = emptyList(),
    )
    RoutePoll(tie)
    RoutePoll(tie.copy(votesCount = 0, options = tie.options.map { it.copy(votesCount = 0) }))
}

@Preview
@Composable
private fun PreviewStatusPollHidden() = PollPreview {
    val hidden = multipleRoutes.copy(voted = true, hideTotals = true, options = multipleRoutes.options.map { it.copy(votesCount = null) })
    RoutePoll(hidden)
    RoutePoll(multipleRoutes.copy(voted = true, votersCount = null), failed = true)
}

@Preview
@Composable
private fun PreviewStatusPollRu160() = NarrowPoll(
    poll = multipleRoutes,
    labels = listOf(
        "Вдоль реки",
        "В сосновый лес по тропе от старой мельницы до смотровой площадки",
        "К озеру",
    ),
    language = "ru",
)

@Preview
@Composable
private fun PreviewStatusPollEn160() = NarrowPoll(
    poll = singleRoute.copy(voted = true),
    labels = listOf("Along the river", "Through the pine forest from the old mill to the lookout point", "To the lake"),
    language = "en",
)

@Composable
private fun NarrowPoll(poll: Poll, labels: List<String>, language: String) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_FONT)
        CompositionLocalProvider(LocalDensity provides density) {
            MulberryTheme {
                val translation = Translation(
                    content = "",
                    sourceLanguage = "de",
                    language = language,
                    provider = "Preview",
                    poll = TranslatedPoll(poll.id, labels.map { TranslatedPollOption(it) }),
                )
                RoutePoll(poll, translation)
            }
        }
    }
}

@Composable
private fun PollPreview(content: @Composable () -> Unit) = ScreenPreview {
    MulberryTheme {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) { content() }
    }
}

@Composable
private fun RoutePoll(poll: Poll, translation: Translation? = null, submitting: Boolean = false, failed: Boolean = false) {
    val component = StatusComponentPreview(status = StatusPreviewStubs.status.copy(poll = poll))
    StatusPoll(
        poll = poll,
        translation = translation,
        onSelect = component::onPollSelect,
        onVote = component::onVoteClick,
        onRefresh = component::onRefreshPollClick,
        inProgress = submitting,
        submitting = submitting,
        failed = failed,
        modifier = Modifier.padding(TackleSpacing.screenEdge),
    )
}

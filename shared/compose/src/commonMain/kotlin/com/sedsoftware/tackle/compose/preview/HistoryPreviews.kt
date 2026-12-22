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
import com.sedsoftware.tackle.compose.ui.history.HistoryContent
import com.sedsoftware.tackle.compose.ui.history.HistorySheetShape
import com.sedsoftware.tackle.compose.ui.history.historySheetHeight
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.root.HistoryComponent.Model
import com.sedsoftware.tackle.root.integration.HistoryComponentPreview
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun revision(time: String, text: String) = StatusEdit(
    createdAt = LocalDateTime.parse("2025-10-26T$time"),
    createdAtPretty = "26.10.2025 $time",
    content = text,
    contentAsPlainText = text,
)

@Composable
private fun HistoryPreview(model: Model, narrow: Boolean = false) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
            CompositionLocalProvider(LocalDensity provides density) {
                Surface(
                    modifier = Modifier.historySheetHeight(),
                    shape = HistorySheetShape,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    HistoryContent(HistoryComponentPreview(model))
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewHistoryVersions() {
    val edits = listOf(
        revision("23:49", "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes."),
        revision("23:44", "Yes! The new bridge is open to pedestrians.").copy(spoilerText = "Route details"),
        revision("23:40", "Yes! I cycled there this morning."),
    )
    HistoryPreview(Model(edits = edits, loading = false))
}

@Preview
@Composable
private fun PreviewHistorySingle() {
    val only = revision("08:15", "Which path should we take?").copy(pollOptions = listOf("Riverside", "Footbridge"))
    HistoryPreview(Model(listOf(only), loading = false))
}

@Preview
@Composable
private fun PreviewHistoryWarnings() {
    val edits = listOf(
        revision("02:05", "The northern trail.").copy(spoilerText = "Route details"),
        revision("02:05", "The southern trail.").copy(sensitive = true),
        revision("02:55", "The route has changed."),
    )
    HistoryPreview(Model(edits = edits, loading = false))
}

@Preview
@Composable
private fun PreviewHistoryLong() {
    val edits = (59 downTo 10).map { minute ->
        revision("07:$minute", "The bridge opens at 08:$minute. Meet by the south entrance.")
    }
    HistoryPreview(Model(edits = edits, loading = false))
}

@Preview
@Composable
private fun PreviewHistoryRu160() = NarrowHistory(
    "От моста до парка теперь можно доехать по новой велосипедной дорожке. ",
    "Подробности маршрута по набережной",
)

@Preview
@Composable
private fun PreviewHistoryEn160() = NarrowHistory(
    "The new cycle path runs all the way from the bridge to the park. ",
    "Details of the route along the river",
)

@Composable
private fun NarrowHistory(body: String, warning: String) {
    val edits = listOf(
        revision("07:50", body),
        revision("07:45", body).copy(spoilerText = warning),
        revision("07:40", body.repeat(5)),
    )
    HistoryPreview(Model(edits = edits, loading = false), narrow = true)
}

@Preview
@Composable
private fun PreviewHistoryError() = HistoryPreview(Model(loading = false, failed = true))

@Preview
@Composable
private fun PreviewHistoryLoading() = HistoryPreview(Model())

@Preview
@Composable
private fun PreviewHistoryEmpty() = HistoryPreview(Model(loading = false))

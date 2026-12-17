package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.history.HistoryContent
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.integration.HistoryComponentPreview
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun revision(time: String, text: String) = StatusEdit(
    createdAt = LocalDateTime.parse("2023-01-02T$time"),
    createdAtPretty = "02.01.2023 $time",
    content = text,
    contentAsPlainText = text,
)

@Preview
@Composable
private fun PreviewHistoryVersions() = SheetPreview {
    val edits = listOf(
        revision("23:49", "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes."),
        revision("23:44", "Yes! The new bridge is open to pedestrians.").copy(spoilerText = "Route details"),
        revision("23:40", "Yes! I cycled there this morning."),
    )
    HistoryContent(HistoryComponentPreview(HistoryComponent.Model(edits = edits, loading = false)))
}

@Preview
@Composable
private fun PreviewHistoryError() = SheetPreview {
    HistoryContent(HistoryComponentPreview(HistoryComponent.Model(loading = false, failed = true)))
}

@Preview
@Composable
private fun PreviewHistoryLoading() = SheetPreview {
    HistoryContent(HistoryComponentPreview(HistoryComponent.Model()))
}

@Preview
@Composable
private fun PreviewHistoryEmpty() = SheetPreview {
    HistoryContent(HistoryComponentPreview(HistoryComponent.Model(loading = false)))
}

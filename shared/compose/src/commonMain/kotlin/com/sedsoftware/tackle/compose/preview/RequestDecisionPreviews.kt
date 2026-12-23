package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.notifications.AlertRequestsContent
import com.sedsoftware.tackle.compose.ui.notifications.RequestPrompt
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.integration.AlertRequestsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val queue = listOf(AlertRequest("007", readers[2], 37), AlertRequest("Z-8", readers.first(), 9))
private const val QUEUE_WIDTH = 320
private const val LARGE_TEXT = 1.6f

private val selection = Model(items = queue, selected = linkedSetOf("Z-8", "007"), hasMore = true)

@Composable
private fun QueuePreview(model: Model = selection, prompt: Confirmation? = null) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.BottomCenter,
        ) {
            CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / QUEUE_WIDTH, LARGE_TEXT)) {
                if (prompt == null) {
                    Surface(Modifier.fillMaxSize()) {
                        AlertRequestsContent(AlertRequestsComponentPreview(model)) {}
                    }
                } else {
                    Surface(Modifier.fillMaxWidth(), shape = TackleShapes.sheet) {
                        RequestPrompt(model, prompt, {}, {})
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateRequestQueueRu160() = QueuePreview(Model(items = queue))

@Preview
@Composable
private fun PreviewCandidateRequestQueueEn160() = QueuePreview(Model(items = queue))

@Preview
@Composable
private fun PreviewCandidateRequestSelectedRu160() = QueuePreview()

@Preview
@Composable
private fun PreviewCandidateRequestSelectedEn160() = QueuePreview()

@Preview
@Composable
private fun PreviewCandidateRequestRejectRu160() = QueuePreview(
    prompt = Confirmation(listOf("007"), accept = false, batch = false),
)

@Preview
@Composable
private fun PreviewCandidateRequestRejectEn160() = QueuePreview(
    prompt = Confirmation(listOf("007"), accept = false, batch = false),
)

@Preview
@Composable
private fun PreviewCandidateRequestBulkAcceptRu160() = QueuePreview(
    prompt = Confirmation(selection.selected.toList(), accept = true, batch = true),
)

@Preview
@Composable
private fun PreviewCandidateRequestBulkAcceptEn160() = QueuePreview(
    prompt = Confirmation(selection.selected.toList(), accept = true, batch = true),
)

@Preview
@Composable
private fun PreviewCandidateRequestBulkRejectRu160() = QueuePreview(
    prompt = Confirmation(selection.selected.toList(), accept = false, batch = true),
)

@Preview
@Composable
private fun PreviewCandidateRequestBulkRejectEn160() = QueuePreview(
    prompt = Confirmation(selection.selected.toList(), accept = false, batch = true),
)

@Preview
@Composable
private fun PreviewCandidateRequestReconcileRu160() = QueuePreview(selection.copy(reconcile = true, failed = true))

@Preview
@Composable
private fun PreviewCandidateRequestReconcileEn160() = QueuePreview(selection.copy(reconcile = true, failed = true))

@Preview
@Composable
private fun PreviewCandidateRequestPageRetryRu160() = QueuePreview(selection.copy(failed = true, pageFailed = true))

@Preview
@Composable
private fun PreviewCandidateRequestPageRetryEn160() = QueuePreview(selection.copy(failed = true, pageFailed = true))

@Preview
@Composable
private fun PreviewCandidateRequestPendingRu160() = QueuePreview(
    Model(accepted = true, mergePending = true, decisionCount = 2),
)

@Preview
@Composable
private fun PreviewCandidateRequestPendingEn160() = QueuePreview(
    Model(accepted = true, mergePending = true, decisionCount = 2),
)

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.notifications.AlertsContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.notifications.integration.AlertsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private enum class RowScene { Mixed, Participants, Missing, Legacy, Warning, Notices }

private fun alertRows(scene: RowScene, russian: Boolean): AlertsComponentPreview {
    val actor = readers[2].copy(
        displayName = if (russian) "Александра Северная · Путешествия по Балтике" else "Alexandra North · Travelling around the Baltic",
        acct = "alexandra@verylongcommunityname.example",
    )
    val text = if (russian) "Встретимся у маяка? Оттуда можно пройти по берегу до самой пристани."
    else "Shall we meet at the lighthouse? We could walk along the shore all the way to the pier."
    val post = StatusPreviewStubs.status.copy(account = actor, content = text, contentAsPlainText = text, text = text)
    val mention = Alert("39", "39", "mention", listOf(actor), post)
    val group = Alert("group-38", "38", "favourite", readers.take(1), post, count = 8, createdAt = "2026-12-10T10:15:22Z")
    val warning = if (russian) "Спойлеры к последней серии" else "Season finale spoilers"
    return when (scene) {
        RowScene.Mixed -> AlertsComponentPreview(
            alerts = listOf(mention, group, Alert("37", "37", "follow_request", listOf(actor))),
        )
        RowScene.Participants -> AlertsComponentPreview(
            Model(detailsKey = group.key, participants = listOf(readers.first(), actor), hasMoreAccounts = true),
            listOf(group),
        )
        RowScene.Missing -> AlertsComponentPreview(
            Model(detailsKey = group.key),
            listOf(
                group.copy(accounts = emptyList(), createdAt = null, status = null),
                mention.copy(status = null),
                Alert("37", "37", "follow", emptyList()),
            ),
        )
        RowScene.Legacy -> AlertsComponentPreview(
            alerts = listOf(
                Alert("36", "36", "reblog", listOf(readers.first()), post, grouped = false),
                Alert("35", "35", "reblog", listOf(readers.last()), post, grouped = false),
                Alert("34", "34", "follow", listOf(actor), grouped = false),
            ),
        )
        RowScene.Warning -> AlertsComponentPreview(
            Model(detailsKey = mention.key, participants = listOf(actor)),
            listOf(mention.copy(status = post.copy(spoilerText = warning))),
        )
        RowScene.Notices -> AlertsComponentPreview(
            alerts = listOf(
                Alert("33", "33", "moderation_warning", emptyList()),
                Alert("32", "32", "severed_relationships", emptyList()),
                Alert("31", "31", "added_to_collection", listOf(actor)),
                Alert("30", "30", "quoted_update", listOf(readers.first()), post),
            ),
        )
    }
}

@Composable
private fun AlertRowsPreview(scene: RowScene, russian: Boolean) = ScreenPreview {
    val component = remember(scene, russian) { alertRows(scene, russian) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            MulberryTheme {
                Surface(Modifier.fillMaxSize()) {
                    AlertsContent(component, rememberLazyListState())
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateAlertRowsMixedRu160() = AlertRowsPreview(RowScene.Mixed, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsMixedEn160() = AlertRowsPreview(RowScene.Mixed, russian = false)

@Preview
@Composable
private fun PreviewCandidateAlertRowsParticipantsRu160() = AlertRowsPreview(RowScene.Participants, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsParticipantsEn160() = AlertRowsPreview(RowScene.Participants, russian = false)

@Preview
@Composable
private fun PreviewCandidateAlertRowsMissingRu160() = AlertRowsPreview(RowScene.Missing, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsMissingEn160() = AlertRowsPreview(RowScene.Missing, russian = false)

@Preview
@Composable
private fun PreviewCandidateAlertRowsLegacyRu160() = AlertRowsPreview(RowScene.Legacy, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsLegacyEn160() = AlertRowsPreview(RowScene.Legacy, russian = false)

@Preview
@Composable
private fun PreviewCandidateAlertRowsWarningRu160() = AlertRowsPreview(RowScene.Warning, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsWarningEn160() = AlertRowsPreview(RowScene.Warning, russian = false)

@Preview
@Composable
private fun PreviewCandidateAlertRowsNoticesRu160() = AlertRowsPreview(RowScene.Notices, russian = true)

@Preview
@Composable
private fun PreviewCandidateAlertRowsNoticesEn160() = AlertRowsPreview(RowScene.Notices, russian = false)

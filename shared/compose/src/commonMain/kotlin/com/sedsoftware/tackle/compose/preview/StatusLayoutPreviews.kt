package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun layoutPost(body: String) = StatusPreviewStubs.status.run {
    copy(
        account = account.copy(displayName = "Mira", acct = "mira@city.example", avatar = "", avatarStatic = ""),
        editedAt = null,
        editedAtPretty = null,
        content = body,
        contentAsPlainText = body,
        text = body,
    )
}

@Preview
@Composable
private fun PreviewStatusContexts() = ScreenPreview {
    Column {
        StatusContent(StatusComponentPreview(layoutPost("The river path is open again. #cycling")))
        HorizontalDivider()
        val boosted = layoutPost("The new bridge is worth a detour.").copy(inReplyToId = "12")
        StatusContent(StatusComponentPreview(boosted, rebloggedBy = "Sam"))
        HorizontalDivider()
        val reply = layoutPost("Thanks @jo for the route!").copy(
            pinned = true,
            inReplyToId = "13",
            inReplyToAccountId = "8",
            mentions = listOf(StatusMention("8", "jo", "", "jo@cycling.example")),
        )
        StatusContent(StatusComponentPreview(reply))
    }
}

@Preview
@Composable
private fun PreviewStatusNarrow160() = ScreenPreview {
    val source = layoutPost("Дорога вдоль реки открыта. #велосипед")
    val address = "alexandra.vorontsova@urban-photography.social.example"
    val post = source.copy(
        account = source.account.copy(displayName = "Александра Воронцова", acct = address),
        inReplyToAccountId = "8",
        mentions = listOf(StatusMention("8", "club", "", "club@city-cycling.community.example")),
        repliesCount = 123456,
        reblogsCount = 12345678,
        favouritesCount = Int.MAX_VALUE,
        favourited = true,
    )
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            StatusContent(StatusComponentPreview(post, rebloggedBy = "Велоклуб на набережной"))
        }
    }
}

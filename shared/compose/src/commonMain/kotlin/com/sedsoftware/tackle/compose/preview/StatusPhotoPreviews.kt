@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPreviewLoadingUrls
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachmentFocus
import com.sedsoftware.tackle.domain.model.MediaAttachmentInfo
import com.sedsoftware.tackle.domain.model.MediaAttachmentMeta
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCandidateBlurHashPhoto() = PhotoPost(1, loading = true)

@Preview
@Composable
private fun PreviewCandidateBlurHashGallery() = PhotoPost(2, loading = true)

@Preview
@Composable
private fun PreviewStatusPhotosTwo() = PhotoPost(2)

@Preview
@Composable
private fun PreviewStatusPhotosThree() = PhotoPost(3)

@Preview
@Composable
private fun PreviewStatusPhotosFour() = PhotoPost(4)

@Preview
@Composable
private fun PreviewStatusPhotosFive() = PhotoPost(5)

@Preview
@Composable
private fun PreviewStatusPhotosSeven() = PhotoPost(7)

@Preview
@Composable
private fun PreviewStatusPortraitTop() = PhotoPost(1, 1f)

@Preview
@Composable
private fun PreviewStatusPortraitCenter() = PhotoPost(1)

@Preview
@Composable
private fun PreviewStatusPortraitBottom() = PhotoPost(1, -1f)

@Composable
private fun PhotoPost(count: Int, focus: Float? = null, loading: Boolean = false) = ScreenPreview {
    val original = StatusPreviewStubs.status
    val width = if (count == 1) 400 else 1200
    val post = original.copy(
        uri = "", url = "", editedAt = null, editedAtPretty = null,
        account = original.account.copy(
            displayName = "Lina", username = "lina", acct = "lina@coast.example",
            avatar = "", avatarStatic = "", header = "", headerStatic = "", uri = "", url = "",
        ),
        content = "Light on the water", contentAsPlainText = "Light on the water", text = "Light on the water",
        mediaAttachments = (1..count).map { number ->
            val info = MediaAttachmentInfo(width, 1000, "", width / 1000f, "", 0f, 0L)
            MediaAttachment(
                "coast-$number", MediaAttachmentType.IMAGE, "https://coast.example/$number", "", "",
                if (number in listOf(1, 3, 5)) "View $number from the pier" else "",
                if (loading) {
                    if (number == 1) "LEHV6nWB2yk8pyo0adR*.7kCMdnj" else "UnE{@jt6M_oIAhjYs+ayT2WBf9ayRkkDXAj["
                } else "",
                MediaAttachmentMeta("", 0f, 0, "", width, 1000, info.aspect, "", "", "", info, info, focus?.let {
                    MediaAttachmentFocus(0f, it)
                }),
            )
        },
    )
    val pending = if (loading) post.mediaAttachments.map { it.url }.toSet() else emptySet()
    CompositionLocalProvider(LocalPreviewLoadingUrls provides pending, LocalImagePainter provides { url ->
        url.substringAfterLast('/').toIntOrNull()?.let { Seascape(width, it) }
    }) {
        StatusContent(StatusComponentPreview(post))
    }
}

internal class Seascape(width: Int, private val number: Int) : Painter() {
    override val intrinsicSize = Size(width.toFloat(), 1000f)

    override fun DrawScope.onDraw() {
        val sky = listOf(Color(0xFF693E66), Color(0xFF97596D), Color(0xFF40718D), Color(0xFFCC714E))
        drawRect(sky[(number - 1) % sky.size])
        val x = size.width * (0.25f + 0.1f * number)
        val horizon = size.height * 0.52f
        drawCircle(Color(0xFFFFD69A), size.minDimension * 0.14f, Offset(x, size.height * (0.21f + number * 0.05f)))
        drawRect(Color(0xFF16415A), Offset(0f, horizon), Size(size.width, size.height - horizon))
        repeat(15) { wave ->
            val y = horizon + size.height * wave * 0.03f
            val span = size.minDimension * (0.11f + (wave % 3) * 0.04f)
            drawLine(Color(0xFFFABF91), Offset(x - span, y), Offset(x + span, y), size.height * 0.008f)
        }
    }
}

package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.custom.LoadingDotsText
import com.sedsoftware.tackle.compose.designsystem.readyFade
import com.sedsoftware.tackle.compose.ui.status.PostLinks
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.utils.TackleRegex
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_translated
import tackle.shared.compose.generated.resources.status_translating

@Composable
internal fun StatusText(
    model: StatusComponent.Model,
    links: PostLinks,
    modifier: Modifier = Modifier,
    onPlainTextClick: (() -> Unit)? = null,
    onHashTagClick: (String) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onUrlClick: (String) -> Unit = {},
    inlinedContent: @Composable (String) -> Unit = {},
) {
    val translation = model.translation.takeIf { model.translationDisplayed }
    val status = model.status
    val body = when {
        translation == null -> status.contentAsPlainText
        status.quote != null -> translation.contentWithoutInlineQuote
        else -> translation.content
    }
    val inline = remember(status.emojis, inlinedContent) {
        status.emojis.associate { emoji ->
            ":${emoji.shortcode}:" to InlineTextContent(
                Placeholder(1.em, 1.em, PlaceholderVerticalAlign.Center),
            ) { inlinedContent(emoji.staticUrl) }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val text = remember(body, inline, accent, onHashTagClick, onMentionClick, onUrlClick, links) {
        postText(body, inline.keys, accent) { link, index ->
            when {
                link.startsWith("#") -> onHashTagClick(link)
                link.startsWith("@") -> links.mention?.invoke(link, index) ?: onMentionClick(link)
                else -> onUrlClick(link)
            }
        }
    }
    val postStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    // The server replaces the original body. Keep its layout and show the translated
    // text and attribution together only after a visible request in this row.
    val reveal = if (model.translationInProgress || translation != null) {
        key(status.id, status.content) {
            Modifier.readyFade(waiting = model.translationInProgress, ready = translation != null)
        }
    } else Modifier
    Column(modifier.fillMaxWidth().then(reveal)) {
        // Native text links own focus and taps. The post handles taps outside their ranges.
        BasicText(
            text = text,
            modifier = links.text.fillMaxWidth().then(
                if (onPlainTextClick == null) Modifier else Modifier.pointerInput(onPlainTextClick) {
                    detectTapGestures { onPlainTextClick() }
                }
            ),
            style = if (model.extendedInfo) postStyle.copy(fontSize = 18.sp, lineHeight = 25.sp) else postStyle,
            inlineContent = inline,
        )
        if (translation != null) {
            Text(
                text = "${stringResource(Res.string.status_translated)} ${translation.provider}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else if (model.translationInProgress) {
            LoadingDotsText(
                text = stringResource(Res.string.status_translating),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun postText(body: String, emojis: Set<String>, accent: Color, onClick: (String, Int) -> Unit) = buildAnnotatedString {
    val styles = TextLinkStyles(
        style = SpanStyle(color = accent, fontWeight = FontWeight.SemiBold),
        focusedStyle = SpanStyle(textDecoration = TextDecoration.Underline),
    )
    val links = TackleRegex.url.findAll(body)
    val tags = TackleRegex.editorTags.findAll(body)
    val icons = TackleRegex.emoji.findAll(body).filter { it.value in emojis }
    var offset = 0
    var linkIndex = 0
    for (match in (links + tags + icons).sortedBy { it.range.first }) {
        // A remote mention can contain a host, and a URL can contain a tag.
        if (match.range.first < offset) continue
        append(body.substring(offset, match.range.first))
        val value = match.value
        if (value in emojis) {
            appendInlineContent(value, value)
        } else {
            val index = linkIndex++
            withLink(LinkAnnotation.Clickable(value, styles) { onClick(value, index) }) { append(value) }
        }
        offset = match.range.last + 1
    }
    append(body.substring(offset))
}

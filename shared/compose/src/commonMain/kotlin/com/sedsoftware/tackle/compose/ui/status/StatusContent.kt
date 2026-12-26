package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalAudioPermission
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.github.panpf.sketch.rememberAsyncImagePainter
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.compose.ui.status.content.StatusPoll
import com.sedsoftware.tackle.compose.ui.status.content.StatusPreviewCard
import com.sedsoftware.tackle.compose.ui.status.content.StatusQuoteCard
import com.sedsoftware.tackle.compose.ui.status.content.StatusText
import com.sedsoftware.tackle.compose.widget.TackleWarningContainer
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.compose.ui.status.content.media.LocalViewerRow
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.previewDestination
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.reading_hide_media
import tackle.shared.compose.generated.resources.reading_show_media
import tackle.shared.compose.generated.resources.status_filtered_media
import tackle.shared.compose.generated.resources.status_filtered_post
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun StatusContent(
    component: StatusComponent,
    modifier: Modifier = Modifier,
    links: PostLinks = DefaultPostLinks,
    inlinedContent: @Composable (String) -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Image(
                painter = rememberAsyncImagePainter(uri = it),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    },
) {
    val model: StatusComponent.Model by component.model.subscribeAsState()

    val preferences = LocalReadingPreferences.current
    androidx.compose.runtime.SideEffect { component.onReadingPreferencesChanged(preferences) }
    DisposableEffect(component) {
        onDispose { component.onReadingPreferencesChanged(null) }
    }
    if (model.hidden) return
    MulberryTheme {
        StatusPost(component, model, links, modifier, inlinedContent)
    }
}

@Composable
private fun StatusPost(
    component: StatusComponent,
    model: StatusComponent.Model,
    links: PostLinks,
    modifier: Modifier = Modifier,
    inlinedContent: @Composable (String) -> Unit,
) {
    if (model.postWarnings.isEmpty()) {
        StatusBody(component, model, links, modifier, inlinedContent)
    } else {
        Column(modifier) {
            FilterWarning(
                names = model.postWarnings,
                expanded = model.postVisible,
                media = false,
                onToggle = { component.onFilterToggle(FilterAction.WARN) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (model.postVisible) StatusBody(component, model, links, Modifier, inlinedContent)
        }
    }
}

@Composable
private fun FilterWarning(
    names: List<String>,
    expanded: Boolean,
    media: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TackleWarningContainer(modifier = modifier.padding(vertical = 8.dp)) {
        Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (media) Res.string.status_filtered_media else Res.string.status_filtered_post),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(names.joinToString(), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onToggle) {
                Text(stringResource(if (expanded) Res.string.status_sensitive_hide else Res.string.status_sensitive_show))
            }
        }
    }
}

@Composable
private fun StatusBody(
    component: StatusComponent,
    model: StatusComponent.Model,
    links: PostLinks,
    modifier: Modifier = Modifier,
    inlinedContent: @Composable (String) -> Unit,
) {
    val hasText = model.status.content.isNotEmpty() || !model.translation?.content.isNullOrEmpty()
    StatusContentWrapper(
        model = model,
        modifier = if (model.extendedInfo) modifier else modifier.then(links.body).clickable(
            onClickLabel = stringResource(Res.string.thread_open),
            onClick = { component.onStatusClick() },
        ),
        authorModifier = links.author,
        onAuthorClick = component::onAuthorClick,
        onSpoilerExpandedChange = component::onSpoilerExpandedChange,
        onHistoryClick = component::onHistoryClick,
        onFavouriteClick = { component.onStatusAction(StatusAction.FAVOURITE) },
        onReblogClick = { component.onStatusAction(StatusAction.REBLOG) },
        onDeleteDecision = component::onDeleteDecision,
        onMenuRequest = { component.onMenuRequest(it) },
        onMenuActionClick = { component.onMenuActionClick(it) },
        onReplyClick = { component.onStatusAction(StatusAction.REPLY) },
        onShareClick = { component.onStatusAction(StatusAction.SHARE) },
        text = {
            if (hasText) {
                StatusText(
                    links = links,
                    model = model,
                    onPlainTextClick = if (model.extendedInfo) null else ({ component.onStatusClick() }),
                    onHashTagClick = { component.onHashTagClick(it.removePrefix("#")) },
                    onMentionClick = component::onMentionClick,
                    onUrlClick = component::onUrlClick,
                    inlinedContent = inlinedContent,
                )
            }
        },
    ) {
        model.status.poll?.let { statusPoll: Poll ->
            StatusPoll(
                component = component,
                poll = statusPoll,
                translation = model.translation.takeIf { model.translationDisplayed },
                onSelect = component::onPollSelect,
                onVote = component::onVoteClick,
                onRefresh = component::onRefreshPollClick,
                inProgress = model.pollInProgress,
                submitting = model.pollSubmitting,
                failed = model.pollFailed,
                inlinedContent = inlinedContent,
            )
        }

        // A retained semantics action must never retarget a replacement attachment.
        key(component, model.status.mediaAttachments) {
            StatusMedia(component, model, hasText)
        }

        model.status.quote?.let { quote ->
            StatusQuoteCard(quote = quote, onOpen = { component.onStatusClick(quoted = true) }, modifier = links.quote)
        }

        model.status.card?.let { card ->
            StatusPreviewCard(
                card = card,
                showImage = model.mediaVisible && !model.hideMedia(LocalReadingPreferences.current),
                onUrlClick = component::onUrlClick,
            )
        }
    }
}

@Composable
private fun StatusMedia(component: StatusComponent, model: StatusComponent.Model, hasText: Boolean) {
    val attachments = model.status.mediaAttachments
    val card = model.status.card
    val hasPreview = card?.let { it.image.isNotBlank() && previewDestination(it.url) != null } == true
    if (attachments.isEmpty() && !hasPreview) return

    if (model.mediaWarnings.isNotEmpty()) {
        FilterWarning(
            names = model.mediaWarnings,
            expanded = model.mediaVisible,
            media = true,
            onToggle = { component.onFilterToggle(FilterAction.BLUR) },
        )
    }
    if (!model.mediaVisible) return

    val preferences = LocalReadingPreferences.current
    val hidden = model.hideMedia(preferences)
    val currentPreferences = rememberUpdatedState(preferences)
    val toggle = { component.onMediaHiddenChange(!hidden) }
    val source = remember(attachments) { attachments.toList() }
    val mounted = remember(component, source) { mutableStateOf(true) }
    DisposableEffect(mounted) { onDispose { mounted.value = false } }
    val read: () -> Unit = {
        if (mounted.value) component.onAlternateTextRequest(source)
    }
    val readDescriptions = read.takeIf { model.resolveAlternateText(source, preferences.expandSpoilers) != null }
    val inlineToggle = attachments.any { it.type !in nonVisualTypes }
    val canToggle = model.status.sensitive || preferences.expandMedia == "hide_all" || model.mediaHiddenOverride != null
    if (inlineToggle && hidden) {
        MediaWarning(
            sensitive = model.status.sensitive,
            photoCount = attachments.count { it.type == MediaAttachmentType.IMAGE },
            onShow = toggle,
            onRead = readDescriptions,
        )
    } else if (canToggle && !inlineToggle) {
        TextButton(onClick = toggle) {
            Text(stringResource(if (hidden) Res.string.reading_show_media else Res.string.reading_hide_media))
        }
    }
    if (attachments.isEmpty() || hidden) return
    val allowed: (MediaAttachment) -> Boolean = { item ->
        mounted.value && component.model.value.status.mediaAttachments == source &&
            !component.model.value.hideMedia(currentPreferences.value) && component.canAccessAttachment(item)
    }
    CompositionLocalProvider(LocalAudioPermission provides allowed, LocalViewerRow provides component.sourceRowId) {
        StatusAttachment(
            attachments = attachments,
            modifier = mediaSpacing(hasText, attachments),
            hasSensitiveContent = inlineToggle && canToggle,
            hideSensitiveContent = false,
            onContentClick = {
                if (allowed(it)) component.onAttachmentClick(it)
            },
            onContentAltClick = { index ->
                if (mounted.value && !component.model.value.hideMedia(currentPreferences.value)) {
                    component.onAlternateTextRequest(source, index)
                }
            },
            onGalleryAltClick = readDescriptions,
            onSensitiveClick = toggle,
        )
    }
}

private val nonVisualTypes = setOf(MediaAttachmentType.UNKNOWN, MediaAttachmentType.AUDIO)

private fun mediaSpacing(hasText: Boolean, attachments: List<MediaAttachment>): Modifier {
    if (!hasText) return Modifier
    // StatusAttachment renders unknown files last. Audio and file rows provide their own spacing.
    val firstInline = attachments.firstOrNull { it.type != MediaAttachmentType.UNKNOWN } ?: return Modifier
    return if (firstInline.type == MediaAttachmentType.AUDIO) Modifier else Modifier.padding(top = TackleSpacing.postBlock)
}

private const val TOGGLE_DARK_THEME = false

@Preview
@Composable
private fun PreviewStatusNormal() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.status,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusReblogged() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.status,
                rebloggedBy = "Someone else",
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusExtendedInfo() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.status,
                extendedInfo = true,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusTranslating() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithLongTexts,
                translationInProgress = true,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusTranslated() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithLongTexts,
                translationDisplayed = true,
                translation = Translation(
                    content = "Здесь какой-то переведенный текст.",
                    language = "ru",
                    sourceLanguage = "en",
                    provider = "DeepL",
                )
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusEmbeddedContent() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithEmbeddedContent,
            ),
            inlinedContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color = Color.Red)
                )
            }
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithPollNotVoted() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPollNotVoted,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithPollNotVotedSelected() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPollNotVotedSelected,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithPollNotVotedExpired() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPollNotVotedExpired,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithPolVoted() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPollVoted,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithPolVotedExpired() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPollVotedExpired,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusPreviewCardImage() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPreviewCardImage,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusPreviewCardLink() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPreviewCardLink
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusPreviewCardVideo() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithPreviewCardVideo
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithImageAttachments() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithImageAttachments
            )
        )
    }
}

@Preview
@Composable
private fun PreviewStatusWithFileAttachments() {
    TackleScreenPreview(darkTheme = TOGGLE_DARK_THEME) {
        StatusContent(
            component = StatusComponentPreview(
                status = StatusPreviewStubs.statusWithFileAttachments
            )
        )
    }
}

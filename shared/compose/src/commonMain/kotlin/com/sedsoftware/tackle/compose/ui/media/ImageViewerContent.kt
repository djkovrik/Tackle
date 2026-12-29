package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.widget.MediaPlaceholder
import com.github.panpf.sketch.rememberAsyncImageState
import com.github.panpf.sketch.request.LoadState
import com.github.panpf.zoomimage.SketchZoomAsyncImage
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryColorScheme
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.displayRatio
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.status.content.media.mediaTransition
import com.sedsoftware.tackle.compose.widget.TackleImageProgress
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.photo_alt
import tackle.shared.compose.generated.resources.photo_close
import tackle.shared.compose.generated.resources.photo_download
import tackle.shared.compose.generated.resources.photo_downloading
import tackle.shared.compose.generated.resources.photo_hide
import tackle.shared.compose.generated.resources.photo_name
import tackle.shared.compose.generated.resources.photo_number
import tackle.shared.compose.generated.resources.photo_saved
import tackle.shared.compose.generated.resources.photo_show
import tackle.shared.compose.generated.resources.preview_sample
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_photo_position

// D08.6 B uses a darker canvas than either application surface.
internal val viewerCanvas = Color(0xFF0C0B0E)
private const val BUSY_ALPHA = 0.5f

@Composable
internal fun ImageViewerContent(
    component: ViewMediaComponent,
    modifier: Modifier = Modifier,
    descriptionOpen: Boolean = false,
    initiallyVisible: Boolean = true,
    chooseFile: (suspend (String, String) -> PlatformFile?)? = null,
) = key(component) {
    val model by component.model.subscribeAsState()
    if (model.selectedIndex in model.attachments.indices) {
        MulberryTheme {
            CompositionLocalProvider(LocalContentColor provides mulberryColorScheme(false).background) {
                PhotoGallery(component, model, descriptionOpen, initiallyVisible, chooseFile, modifier)
            }
        }
    }
}

@Composable
private fun PhotoGallery(
    component: ViewMediaComponent,
    model: ViewMediaComponent.Model,
    descriptionOpen: Boolean,
    initiallyVisible: Boolean,
    chooseFile: (suspend (String, String) -> PlatformFile?)?,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState(initialPage = model.selectedIndex) { model.attachments.size }
    val page = pager.currentPage
    val photo = model.attachments[page]
    val ready = !pager.isScrollInProgress && page == model.selectedIndex && !descriptionOpen
    val scope = rememberCoroutineScope()
    val step = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    var visible by remember { mutableStateOf(initiallyVisible) }
    val focus = remember { FocusRequester() }
    val alt = remember { FocusRequester() }
    val hasAlt = visible && photo.description.isNotBlank()
    RestorePhotoFocus(descriptionOpen, page, visible, hasAlt, alt, focus)
    LaunchedEffect(page) {
        if (page != model.selectedIndex) component.onSelectNewItem(page)
    }
    Column(
        modifier.fillMaxSize().background(viewerCanvas).safeDrawingPadding()
            .onPreviewKeyEvent { event ->
                if (descriptionOpen) return@onPreviewKeyEvent false
                val direction = when (event.key) {
                    Key.DirectionLeft -> -step
                    Key.DirectionRight -> step
                    Key.Escape -> {
                        if (event.type == KeyEventType.KeyUp) component.onBack()
                        return@onPreviewKeyEvent true
                    }
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) scope.launch {
                    val target = pager.currentPage + direction
                    if (target in model.attachments.indices) pager.scrollToPage(target)
                }
                true
            },
    ) {
        if (visible) {
            val picker = chooseFile ?: platformPicker()
            PhotoHeader(component, model, page, ready && picker != null) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    component.savePhoto(photo, requireNotNull(picker))
                }
            }
        }
        val action = stringResource(if (visible) Res.string.photo_hide else Res.string.photo_show)
        val toggle = { visible = !visible }
        val transition = LocalNavAnimatedVisibilityScope.current?.transition
        HorizontalPager(
            state = pager,
            key = { model.attachments[it].id },
            modifier = Modifier.weight(1f).fillMaxWidth().mediaTransition(photo.id)
                .drawWithContent {
                    // Predictive back can keep the pager composed after the shared overlay is gone.
                    if (transition?.currentState != EnterExitState.PostExit) drawContent()
                }
                .focusRequester(focus).onPreviewKeyEvent {
                    if (it.key != Key.Enter && it.key != Key.Spacebar) return@onPreviewKeyEvent false
                    if (it.type == KeyEventType.KeyUp && !descriptionOpen) toggle()
                    true
                }.focusable(),
        ) { index ->
            PhotoPage(pager, model, index, action, descriptionOpen, toggle)
        }
        if (hasAlt) {
            val label = stringResource(Res.string.photo_alt)
            ViewerAlt(label, alt, ready) { component.onPhotoDescription(photo.id) }
        }
    }
}

@Composable
private fun RestorePhotoFocus(
    descriptionOpen: Boolean,
    page: Int,
    visible: Boolean,
    hasAlt: Boolean,
    alt: FocusRequester,
    focus: FocusRequester,
) {
    var restoring by remember { mutableStateOf(false) }
    LaunchedEffect(descriptionOpen, page, visible) {
        if (descriptionOpen) {
            restoring = true
        } else {
            withFrameNanos { }
            if (restoring && hasAlt) alt.requestFocus() else focus.requestFocus()
            restoring = false
        }
    }
}

@Composable
private fun PhotoPage(
    pager: PagerState,
    model: ViewMediaComponent.Model,
    index: Int,
    action: String,
    descriptionOpen: Boolean,
    toggle: () -> Unit,
) {
    val item = model.attachments[index]
    val current = index == pager.currentPage
    val name = if (model.attachments.size > 1) {
        val position = stringResource(Res.string.status_photo_position, index + 1, model.attachments.size)
        "$position ${item.description}".trimEnd()
    } else {
        item.description.ifBlank { stringResource(Res.string.photo_name) }
    }
    Box(
        Modifier.fillMaxSize().clearAndSetSemantics {
            if (current && !descriptionOpen) {
                contentDescription = name
                onClick(action) {
                    toggle()
                    true
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // Keep the page measurable during prefetch without loading an offscreen original.
        val inViewport by remember(pager, index) {
            derivedStateOf { pager.layoutInfo.visiblePagesInfo.any { it.index == index } }
        }
        if (current || inViewport) key(item.id, item.url, item.blurhash) { ViewerPhoto(item, toggle) }
    }
}

@Composable
private fun ViewerPhoto(item: MediaAttachment, toggle: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (LocalInspectionMode.current) {
            Image(
                LocalImagePainter.current?.invoke(item.url) ?: painterResource(Res.drawable.preview_sample), null,
                Modifier.fillMaxSize().clickable(onClick = toggle), contentScale = ContentScale.Fit,
            )
            return@Box
        }
        val image = rememberAsyncImageState()
        SketchZoomAsyncImage(
            uri = item.url,
            contentDescription = null,
            state = image,
            contentScale = ContentScale.Fit,
            onTap = { toggle() },
            modifier = Modifier.fillMaxSize(),
        )
        if (image.loadState is LoadState.Started) {
            MediaPlaceholder(item.blurhash, Modifier.aspectRatio(item.displayRatio).fillMaxWidth())
            val progress = image.progress?.decimalProgress ?: 0f
            if (progress > 0f) TackleImageProgress(
                progress = progress,
                progressSize = 32.dp,
                indicatorColor = LocalContentColor.current,
                containerColor = mulberryColorScheme(true).secondaryContainer,
            )
        }
    }
}

@Composable
private fun PhotoHeader(
    component: ViewMediaComponent,
    model: ViewMediaComponent.Model,
    page: Int,
    ready: Boolean,
    save: () -> Unit,
) {
    val photo = model.attachments[page]
    val busy = model.downloadInProgress[page]
    val done = model.downloadCompleted[page]

    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        ViewerButton(
            AtlasIcon.ATTACHMENT_CANCEL, stringResource(Res.string.photo_close),
            Modifier.align(Alignment.CenterStart), click = component::onBack,
        )
        if (model.attachments.size > 1) {
            Text(
                stringResource(Res.string.photo_number, page + 1, model.attachments.size),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 22.sp),
            )
        }
        val label = when {
            done -> Res.string.photo_saved
            busy -> Res.string.photo_downloading
            else -> Res.string.photo_download
        }
        ViewerButton(
            icon = if (done) AtlasIcon.ATTACHMENT_DONE else AtlasIcon.ATTACHMENT_DOWNLOAD_ALT,
            label = stringResource(label),
            modifier = Modifier.align(Alignment.CenterEnd),
            enabled = ready && !busy && !done && photo.url.isNotBlank(),
            dim = busy,
            click = save,
        )
    }
    if (busy || done) MediaDownloadProgress(model.downloadProgress[page], done, stringResource(Res.string.photo_saved))
}

@Composable
internal fun ViewerButton(
    icon: AtlasIcon,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dim: Boolean = false,
    click: () -> Unit,
) {
    Box(
        modifier.clip(TackleShapes.media).semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = click)
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        AtlasGlyph(icon, tint = LocalContentColor.current.copy(alpha = if (dim) BUSY_ALPHA else 1f))
    }
}

@Composable
internal fun ViewerAlt(label: String, alt: FocusRequester, ready: Boolean, click: () -> Unit) {
    val ripple = rememberActionRipple()
    Box(
        Modifier.padding(start = 8.dp, bottom = 8.dp).focusRequester(alt).focusProperties { canFocus = true }
            .clip(TackleShapes.media).semantics { contentDescription = label }
            .clickable(interactionSource = ripple.source, indication = null, enabled = ready, role = Role.Button, onClick = click)
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.status_image_alt),
            Modifier.background(mulberryColorScheme(true).secondaryContainer, TackleShapes.control)
                .then(ripple.indication(TackleShapes.control))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
        )
    }
}

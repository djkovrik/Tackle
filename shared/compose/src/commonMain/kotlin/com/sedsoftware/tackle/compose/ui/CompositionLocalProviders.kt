package com.sedsoftware.tackle.compose.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import com.sedsoftware.tackle.compose.designsystem.control.platformMenu
import com.sedsoftware.tackle.domain.model.UserPreferences
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings

@OptIn(ExperimentalSharedTransitionApi::class)
@Suppress("CompositionLocalAllowlist")
object CompositionLocalProviders {
    internal val LocalWindowClose = staticCompositionLocalOf<com.sedsoftware.tackle.root.WindowClose?> { null }
    internal val LocalPostMenuPresentation = staticCompositionLocalOf { platformMenu }
    // Inspection substitutes a drawable. Tests observe entry into image composition without starting network I/O.
    internal val LocalImageRequestObserver = compositionLocalOf<((String) -> Unit)?> { null }
    internal val LocalPreviewLoadingUrls = compositionLocalOf { emptySet<String>() }
    internal val LocalImagePainter = compositionLocalOf<((String) -> Painter?)?> { null }
    internal val LocalAudioPermission = compositionLocalOf<(com.sedsoftware.tackle.domain.model.MediaAttachment) -> Boolean> { { true } }
    internal val LocalVideoBack = compositionLocalOf<() -> Unit> { {} }
    internal val LocalReadingPreferences = compositionLocalOf { UserPreferences() }
    val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }
    val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
    val LocalFileKitDialogSettings = compositionLocalOf<FileKitDialogSettings?> { null }
}

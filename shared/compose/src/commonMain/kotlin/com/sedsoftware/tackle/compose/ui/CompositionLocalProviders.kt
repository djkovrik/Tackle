package com.sedsoftware.tackle.compose.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.compositionLocalOf
import com.sedsoftware.tackle.domain.model.UserPreferences
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings

@OptIn(ExperimentalSharedTransitionApi::class)
@Suppress("CompositionLocalAllowlist")
object CompositionLocalProviders {
    internal val LocalVideoBack = compositionLocalOf<() -> Unit> { {} }
    internal val LocalReadingPreferences = compositionLocalOf { UserPreferences() }
    val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }
    val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
    val LocalFileKitDialogSettings = compositionLocalOf<FileKitDialogSettings?> { null }
}

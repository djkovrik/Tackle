package com.sedsoftware.tackle.compose.ui

import com.sedsoftware.tackle.compose.ui.discover.CollectionsContent
import com.sedsoftware.tackle.compose.ui.discover.FollowedTagsContent
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.compose.ui.preferences.PreferencesContent
import com.sedsoftware.tackle.compose.ui.preferences.PrivacyContent
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.compose.ui.quotes.QuotesContent
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimator
import com.arkivanov.decompose.extensions.compose.stack.animation.Direction
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.designsystem.LocalSkeletonShimmer
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import com.sedsoftware.tackle.main.MainComponent
import kotlin.math.abs
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.ChildStack
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.materialPredictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.sedsoftware.tackle.compose.core.exceptionToString
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import com.sedsoftware.tackle.compose.ui.alternatetext.MediaViewport
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateTextFocus
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateTextSheet
import com.sedsoftware.tackle.compose.ui.alternatetext.LocalAlternateTextFocus
import com.sedsoftware.tackle.compose.ui.auth.AuthContent
import com.sedsoftware.tackle.compose.ui.editor.EditContent
import com.sedsoftware.tackle.compose.ui.reactions.AccountProfileContent
import com.sedsoftware.tackle.compose.ui.reactions.ReactionsContent
import com.sedsoftware.tackle.compose.ui.reactions.FeaturedTagsContent
import com.sedsoftware.tackle.compose.ui.safety.FiltersContent
import com.sedsoftware.tackle.compose.ui.safety.ModerationContent
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryColorScheme
import com.sedsoftware.tackle.compose.theme.SystemAppearance
import com.sedsoftware.tackle.compose.ui.status.content.media.ViewerFocus
import com.sedsoftware.tackle.compose.ui.status.content.media.LocalViewerFocus
import com.sedsoftware.tackle.compose.ui.media.ImageViewerContent
import com.sedsoftware.tackle.compose.ui.media.VideoViewerContent
import com.sedsoftware.tackle.compose.ui.scheduled.ScheduledContent
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent
import com.sedsoftware.tackle.compose.ui.inbox.InboxContent
import com.sedsoftware.tackle.compose.ui.instance.InstanceContent
import com.sedsoftware.tackle.compose.ui.thread.ThreadContent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.compose.ui.history.HistoryFocus
import com.sedsoftware.tackle.compose.ui.history.HistorySheet
import com.sedsoftware.tackle.compose.ui.history.LocalHistoryFocus
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import org.jetbrains.compose.resources.rememberResourceEnvironment

internal fun BoxScope.rootSnackbarModifier(paddingValues: PaddingValues): Modifier =
    Modifier.align(Alignment.BottomCenter)
        .padding(paddingValues)
        .imePadding()
        .navigationBarsPadding()
        .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
        .widthIn(max = 600.dp)

@Composable
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalDecomposeApi::class, ExperimentalFoundationApi::class)
fun RootContent(
    component: RootComponent,
    modifier: Modifier = Modifier,
    shimmerEnabled: Boolean = false,
) {
    val stack = component.childStack.subscribeAsState().value
    val active = stack.active.instance
    val closingSession = active is Child.Auth || (active is Child.Privacy && active.component.preferences == null)
    val reduced = reduceMotion()
    val viewer = active is Child.ViewImage || active is Child.ViewVideo
    SystemAppearance(darkIcons = !viewer && LocalMulberryScheme.current == mulberryColorScheme(false))
    val preferences = stack.items.firstNotNullOfOrNull { (it.instance as? Child.Main)?.preferences }
    val defaults = preferences?.model?.subscribeAsState()?.value
    val reading = defaults?.takeIf { it.useServerPreferences }?.preferences ?: UserPreferences()
    val snackbarHostState: SnackbarHostState = remember(closingSession) { SnackbarHostState() }
    val alternateTextDialog: ChildSlot<*, AlternateTextComponent> by component.alternateTextDialog.subscribeAsState()
    val standard = LocalBringIntoViewSpec.current
    val viewport = remember(standard) { MediaViewport(standard) }
    val alternateFocus = remember(component, active) { AlternateTextFocus(component.alternateTextDialog, viewport) }

    val source = stack.items.lastOrNull { it.instance !is Child.ViewImage && it.instance !is Child.ViewVideo }?.instance
    val viewerFocus = remember(component, source) { ViewerFocus(viewport) }
    val historyFocus = remember(component) { HistoryFocus() }

    Scaffold(modifier = modifier) { paddingValues: PaddingValues ->

        val environment = rememberResourceEnvironment()
        LaunchedEffect(component, environment, snackbarHostState) {
            component.errorMessages.collect { exception ->
                environment.exceptionToString(exception).takeIf { it.isNotEmpty() }?.let { message ->
                    snackbarHostState.showSnackbar(message)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            SharedTransitionLayout {
                CompositionLocalProvider(
                    CompositionLocalProviders.LocalWindowClose provides component.windowClose,
                    LocalReduceMotion provides reduced,
                    LocalSkeletonShimmer provides shimmerEnabled,
                    LocalSharedTransitionScope provides this,
                    LocalReadingPreferences provides reading,
                    LocalHistoryFocus provides historyFocus,
                    LocalAlternateTextFocus provides alternateFocus,
                    LocalViewerFocus provides viewerFocus,
                    LocalBringIntoViewSpec provides viewport,
                ) {
                    ChildStack(
                        stack = component.childStack,
                        animation = stackAnimation(
                            selector = { child, other, _, predictive ->
                                val from = child.instance
                                val to = other.instance
                                when {
                                    reduced -> null
                                    !predictive && isHomeThread(from, to) -> threadAnimator
                                    else -> fade() + scale()
                                }
                            },
                            predictiveBackParams = {
                                PredictiveBackParams(
                                    backHandler = component.backHandler,
                                    onBack = component::onBack,
                                    animatable = ::materialPredictiveBackAnimatable,
                                )
                            }
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                            // An outgoing child can remain composed through the exit animation.
                            val privateExit = closingSession && it.instance !== active
                            if (!privateExit && (it.instance !is Child.ViewVideo || it.instance === active)) {
                                if (active is Child.Lists && it.instance === active) {
                                    val profile = stack.backStack.lastOrNull()?.instance as? Child.AccountProfile
                                    if (profile != null && active.component.model.value.accountHandle != null) {
                                        Box(Modifier.clearAndSetSemantics { }) { AccountProfileContent(profile.component) }
                                    }
                                }
                                RootChild(
                                    it.instance, preferences, component::onBack, component::onPrivacy, alternateTextDialog.child != null,
                                ) {
                                    it.instance === active && component.childStack.value === stack
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = rootSnackbarModifier(paddingValues),
            ) { snackbarData: SnackbarData ->
                MulberryTheme {
                    MulberryMessage(snackbarData.visuals.message, MessageKind.Error)
                }
            }
        }
    }

    val historyDialog by component.historyDialog.subscribeAsState()
    HistorySheet(historyDialog.child?.instance, historyFocus)

    AlternateTextSheet(alternateTextDialog.child?.instance, alternateFocus)
    WindowCloseContent(component.windowClose)
}


@Composable
private fun RootChild(
    child: Child,
    preferences: PreferencesComponent?,
    onBack: () -> Unit,
    onPrivacy: () -> Unit,
    descriptionOpen: Boolean,
    isCurrent: () -> Boolean,
) {
    when (child) {
        is Child.Auth -> AuthContent(child.component)
        is Child.Main -> MainContent(child.component)
        is Child.Edit -> EditContent(child.component)
        is Child.Quotes -> QuotesContent(child.component)
        is Child.Reactions -> ReactionsContent(child.component)
        Child.Preferences -> preferences?.let { PreferencesContent(it, isCurrent, onPrivacy, onBack) }
        is Child.Privacy -> PrivacyContent(child.component, isCurrent, onBack)
        is Child.Filters -> FiltersContent(child.component, onBack)
        is Child.Moderation -> ModerationContent(child.component, onBack)
        is Child.FeaturedTags -> FeaturedTagsContent(child.component)
        is Child.AccountProfile -> AccountProfileContent(child.component)
        is Child.Editor -> EditorContent(child.component)
        is Child.Scheduled -> ScheduledContent(child.component)
        is Child.ViewImage -> ImageViewerContent(child.component, descriptionOpen = descriptionOpen)
        is Child.ViewVideo -> VideoViewerContent(child.component, descriptionOpen = descriptionOpen)
        is Child.Inbox -> InboxContent(child.component)
        is Child.Instance -> InstanceContent(child.component)
        is Child.Thread -> ThreadContent(child.component)
        is Child.Lists -> ListsContent(child.component)
        is Child.Collections -> CollectionsContent(child.component, child.onAccount)
        is Child.FollowedTags -> FollowedTagsContent(child.component, onBack)
        is Child.ViewTimeline -> StatusWrappedListContent(child.component, title = child.title, tag = child.tag)
    }
}

private fun isHomeThread(child: Child, other: Child): Boolean {
    val main = when {
        child is Child.Main && other is Child.Thread -> child
        other is Child.Main && child is Child.Thread -> other
        else -> return false
    }
    return main.component.childStack.value.active.instance is MainComponent.Child.HomeTab
}

@OptIn(ExperimentalDecomposeApi::class)
private val threadAnimator = stackAnimator(tween(190, easing = MotionEasing)) { factor, direction ->
    val layoutDirection = LocalLayoutDirection.current
    val entering = direction == Direction.ENTER_FRONT || direction == Direction.ENTER_BACK
    Modifier.graphicsLayer {
        alpha = 1f - abs(factor)
        if (entering) translationX = 8.dp.toPx() * factor * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
    }
}

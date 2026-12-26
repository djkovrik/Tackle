package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.follow_confirm_question
import tackle.shared.compose.generated.resources.follow_error
import tackle.shared.compose.generated.resources.follow_settings_menu
import tackle.shared.compose.generated.resources.social_cancel_request
import tackle.shared.compose.generated.resources.social_follow
import tackle.shared.compose.generated.resources.social_following
import tackle.shared.compose.generated.resources.social_pending
import tackle.shared.compose.generated.resources.social_request
import tackle.shared.compose.generated.resources.social_unfollow

@Composable
internal fun FollowControl(component: AccountProfileComponent, model: Model) {
    val account = model.account ?: return
    val relation = model.relationship ?: return
    val active = relation.following || relation.requested
    if (!active && (account.moved != null || account.suspended)) return
    val label = followLabel(relation.following, relation.requested, account.locked)
    val trigger = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    val menu = remember(model.visit, model.relationshipAttempt) { FollowMenu() }
    var confirmation by remember(model.visit, model.relationshipAttempt) { mutableStateOf<Any?>(null) }
    val enabled = model.relationshipAvailable && model.followSettings == null
    val failed = enabled && model.followFailed
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            MulberryButton(
                label, {
                    restore = true
                    if (active) menu.open() else component.onFollow(model)
                },
                Modifier.testTag("follow.status").focusRequester(trigger).semantics { liveRegion = LiveRegionMode.Polite },
                size = ButtonSize.Compact,
                priority = if (active) ButtonPriority.Secondary else ButtonPriority.Primary,
                enabled = enabled, loading = model.relationshipBusy,
                trailingIcon = if (active) AtlasIcon.MATERIAL_EXPAND_MORE else null,
            )
            menu.current?.let { opened ->
                val commands = followCommands(relation.following, { component.onOpenOptions(model) }, { confirmation = Any() })
                MenuPopup(label, listOf(commands), LocalPostMenuPresentation.current, {
                    menu.dismiss(opened)
                }, { command ->
                    if (menu.dismiss(opened)) {
                        command.onClick()
                    }
                })
            }
        }
        if (failed) key(model.relationshipAttempt) {
            Text(
                stringResource(Res.string.follow_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )
            MulberryButton(
                stringResource(Res.string.common_retry), {
                    restore = true
                    component.onRetryChange(model)
                },
                Modifier.testTag("follow.retry").focusRequester(retry), ButtonSize.Compact, ButtonPriority.Secondary,
            )
        }
    }
    confirmation?.let { opened ->
        val dismiss = { if (confirmation === opened) confirmation = null }
        ConfirmFollowing(account.handle(), relation.following, dismiss) {
            if (confirmation === opened) {
                confirmation = null
                component.onUnfollow(model)
            }
        }
    }
    val closed = menu.current == null && confirmation == null
    if (restore && enabled && closed) {
        LaunchedEffect(model.relationshipAttempt) {
            if (failed) retry.requestFocus() else trigger.requestFocus()
            restore = false
        }
    }
}

@Composable
internal fun followCommands(following: Boolean, settings: () -> Unit, remove: () -> Unit): List<MenuCommand> = buildList {
    if (following) add(MenuCommand(stringResource(Res.string.follow_settings_menu), AtlasIcon.EDITOR_EDIT, onClick = settings))
    val action = if (following) Res.string.social_unfollow else Res.string.social_cancel_request
    add(MenuCommand(stringResource(action), AtlasIcon.LIST_REMOVE, destructive = true, onClick = remove))
}

@Composable
internal fun FollowConfirmation(address: String, following: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    val cancel = remember { FocusRequester() }
    val action = stringResource(if (following) Res.string.social_unfollow else Res.string.social_cancel_request)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.follow_confirm_question, action),
            Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
        )
        Text(address, Modifier.testTag("follow.address"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        MulberryButton(
            stringResource(Res.string.common_cancel), dismiss,
            Modifier.fillMaxWidth().testTag("follow.cancel").focusRequester(cancel), priority = ButtonPriority.Secondary,
        )
        MulberryButton(
            action, confirm, Modifier.fillMaxWidth().testTag("follow.confirm"), priority = ButtonPriority.DestructiveText,
        )
    }
    LaunchedEffect(Unit) { cancel.requestFocus() }
}

@Composable
private fun ConfirmFollowing(address: String, following: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(horizontal = 12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
            FollowConfirmation(address, following, dismiss, confirm)
        }
    }
}

@Composable
private fun followLabel(following: Boolean, requested: Boolean, locked: Boolean): String = stringResource(
    when {
        following -> Res.string.social_following
        requested -> Res.string.social_pending
        locked -> Res.string.social_request
        else -> Res.string.social_follow
    },
)

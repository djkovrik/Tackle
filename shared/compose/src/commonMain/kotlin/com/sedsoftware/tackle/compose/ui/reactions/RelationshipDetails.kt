package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.DetailAction
import com.sedsoftware.tackle.root.DetailPage
import com.sedsoftware.tackle.root.ProfileDetail
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.follow_settings_check
import tackle.shared.compose.generated.resources.follow_settings_continue
import tackle.shared.compose.generated.resources.follow_settings_discard
import tackle.shared.compose.generated.resources.follow_settings_discard_title
import tackle.shared.compose.generated.resources.follow_settings_uncertain
import tackle.shared.compose.generated.resources.follower_confirm
import tackle.shared.compose.generated.resources.follower_error
import tackle.shared.compose.generated.resources.follower_explain
import tackle.shared.compose.generated.resources.follower_keep
import tackle.shared.compose.generated.resources.follower_title
import tackle.shared.compose.generated.resources.note_delete
import tackle.shared.compose.generated.resources.note_delete_error
import tackle.shared.compose.generated.resources.note_delete_title
import tackle.shared.compose.generated.resources.note_delete_warning
import tackle.shared.compose.generated.resources.note_discard_warning
import tackle.shared.compose.generated.resources.note_error
import tackle.shared.compose.generated.resources.note_refresh_error
import tackle.shared.compose.generated.resources.note_hint
import tackle.shared.compose.generated.resources.note_retry_delete
import tackle.shared.compose.generated.resources.note_text
import tackle.shared.compose.generated.resources.social_note

@Composable
internal fun RelationshipDetails(component: AccountProfileComponent, model: Model) {
    val back = { component.onDetail(DetailAction.BACK, model) }
    if (model.detail?.page == DetailPage.REMOVE) {
        Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                DetailBody(component, model)
            }
        }
    } else {
        ProfileFormWindow(back) { DetailBody(component, model) }
    }
}

@Composable
internal fun DetailBody(component: AccountProfileComponent, model: Model, interactive: Boolean = true) {
    val account = model.account ?: return
    val form = model.detail ?: return
    val editor = form.page == DetailPage.NOTE
    val removing = form.page == DetailPage.REMOVE
    val focus = remember { FocusRequester() }
    val back = { component.onDetail(DetailAction.BACK, model) }
    val title = when (form.page) {
        DetailPage.NOTE -> Res.string.social_note
        DetailPage.DELETE -> Res.string.note_delete_title
        DetailPage.DISCARD -> Res.string.follow_settings_discard_title
        DetailPage.REMOVE -> Res.string.follower_title
    }
    val scroll = key(form.page) { rememberScrollState() }
    Column(
        Modifier.fillMaxWidth().imePadding().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                back()
                true
            } else false
        }.verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        if (removing) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(account, Modifier.size(36.dp))
                Column(Modifier.weight(1f)) {
                    Text(account.displayName.ifBlank { account.username }, style = MaterialTheme.typography.titleSmall)
                    Text(account.handle(), Modifier.testTag("detail.address"), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(stringResource(Res.string.follower_explain))
            if (model.relationship?.following == true) Text(stringResource(Res.string.follower_keep))
        } else if (editor) {
            Text(account.handle(), Modifier.testTag("detail.address"), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(Res.string.note_hint), style = MaterialTheme.typography.bodyMedium)
            MulberryAboutField(
                form.draft, { component.onEditNote(it, model) }, stringResource(Res.string.note_text),
                Modifier.testTag("note.text").focusRequester(focus), counter = "${form.length} / ${ProfileDetail.LIMIT}",
                invalid = form.length > ProfileDetail.LIMIT,
                readOnly = model.relationshipBusy || form.checking || model.relationshipFailed, maxLines = 5,
            )
        } else {
            Text(
                if (form.page == DetailPage.DELETE) stringResource(Res.string.note_delete_warning, account.handle())
                else stringResource(Res.string.note_discard_warning),
            )
        }
        val showFailure = (form.failed || model.relationshipFailed) && !model.relationshipBusy
        if (showFailure && form.page != DetailPage.DISCARD) DetailError(form, model.relationshipFailed)
        key(form, model.relationshipAttempt) {
            DetailButtons(component, model, form, focus)
        }
    }
    if (interactive && !model.relationshipBusy) {
        LaunchedEffect(form.page, form.failed, form.checking) { focus.requestFocus() }
    }
}

@Composable
private fun DetailError(form: ProfileDetail, readFailed: Boolean) {
    val message = when {
        readFailed && !form.checking -> Res.string.note_refresh_error
        form.checking -> Res.string.follow_settings_uncertain
        form.page == DetailPage.REMOVE -> Res.string.follower_error
        form.deleting -> Res.string.note_delete_error
        else -> Res.string.note_error
    }
    Text(
        stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun DetailButtons(component: AccountProfileComponent, model: Model, form: ProfileDetail, focus: FocusRequester) {
    val editor = form.page == DetailPage.NOTE
    val discard = form.page == DetailPage.DISCARD
    val saved = model.relationship?.note.orEmpty()
    val delete = editor && form.draft.isBlank() && saved.isNotEmpty()
    val check = (form.checking || model.relationshipFailed) && !discard
    val retry = form.failed && !form.deleting && !discard && form.page != DetailPage.DELETE
    val label = form.actionLabel(check, retry, delete)
    val width = Modifier.fillMaxWidth()
    MulberryButton(
        stringResource(if (discard) Res.string.follow_settings_continue else Res.string.common_cancel),
        { component.onDetail(DetailAction.BACK, model) },
        width.testTag("detail.cancel").then(if (editor) Modifier else Modifier.focusRequester(focus)),
        priority = ButtonPriority.Secondary, enabled = !model.relationshipBusy,
    )
    MulberryButton(
        stringResource(label), { component.onDetail(DetailAction.CONFIRM, model) },
        width.testTag(if (check) "detail.check" else if (retry) "detail.retry" else "detail.confirm"),
        priority = if (check || (editor && !delete)) ButtonPriority.Primary else ButtonPriority.DestructiveText,
        loading = model.relationshipBusy, enabled = !model.relationshipBusy && (!editor || check || form.canSave(saved)),
    )
    val canDelete = saved.isNotEmpty() && !delete
    if (editor && !check && canDelete) {
        MulberryButton(
            stringResource(if (form.deleting && form.failed) Res.string.note_retry_delete else Res.string.note_delete),
            { component.onDetail(DetailAction.DELETE_NOTE, model) }, width.testTag("note.delete"),
            priority = ButtonPriority.DestructiveText, enabled = !model.relationshipBusy,
        )
    }
}

private fun ProfileDetail.actionLabel(check: Boolean, retry: Boolean, delete: Boolean) = when {
    check -> Res.string.follow_settings_check
    page == DetailPage.DISCARD -> Res.string.follow_settings_discard
    retry -> Res.string.common_retry
    page == DetailPage.NOTE && !delete -> Res.string.edit_save
    page == DetailPage.REMOVE -> Res.string.follower_confirm
    else -> Res.string.common_delete
}

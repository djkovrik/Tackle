package com.sedsoftware.tackle.profile.safety.integration

import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section

class ModerationComponentPreview(state: Model = Model()) : ModerationComponent {
    override val model = MutableValue(state)
    override fun onConfirm(confirmation: ModerationComponent.Confirmation) = Unit
    override fun onCancel(confirmation: ModerationComponent.Confirmation) = Unit
    override fun onSection(section: Section) = Unit
    override fun onLoadMore() = Unit
    override fun onRetry() = Unit
    override fun onUndo(entry: Entry) = Unit
    override fun onAction(action: Action) = Unit
    override fun onOpenReport() = Unit
    override fun onDiscardReport(source: ModerationComponent.Report) = Unit
    override fun onTogglePosts() = Unit
    override fun onExpandPost(id: String) = Unit
    override fun onCloseReport() = Unit
    override fun onReason(reason: Reason) = Unit
    override fun onComment(comment: String) = Unit
    override fun onRule(id: String) = Unit
    override fun onPost(id: String) = Unit
    override fun onConfirmReport(source: ModerationComponent.Report) = Unit
    override fun onSend() = Unit
}

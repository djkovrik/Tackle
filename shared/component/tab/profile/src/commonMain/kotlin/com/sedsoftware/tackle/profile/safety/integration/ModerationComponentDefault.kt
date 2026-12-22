package com.sedsoftware.tackle.profile.safety.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.SafetyModerationApi
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import com.sedsoftware.tackle.profile.safety.domain.ModerationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class ModerationComponentDefault(
    componentContext: ComponentContext,
    api: SafetyModerationApi,
    private val accountId: String?,
    handle: String?,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val onError: (Throwable) -> Unit = {},
    initialPostId: String? = null,
    private val onAccountUnblocked: (String) -> Unit = {},
    private val onAccountBlocked: (String) -> Unit = {},
    private val onChanged: () -> Unit,
) : ModerationComponent, ComponentContext by componentContext {
    private val manager = ModerationManager(api)
    private val scope = CoroutineScope(dispatcher)
    private val state = MutableValue(
        Model(
            handle = handle?.removePrefix("@"),
            report = initialPostId?.takeIf { accountId != null && it.isNotBlank() }?.let {
                Report(postIds = setOf(it), initialPostId = it)
            },
        )
    )
    private val seen = mutableSetOf<String>()
    private var next: String? = null
    override val model: Value<Model> = state

    init {
        val back = BackCallback { onCloseReport() }
        val subscription = model.subscribe { back.isEnabled = it.report != null || it.busy }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
        }
        load()
    }

    override fun onSection(section: Section) {
        if (accountId != null || state.value.busy || section == state.value.section) return
        state.value = Model(section = section)
        load()
    }

    override fun onLoadMore() {
        if (state.value.hasMore) load(next)
    }

    override fun onRetry() {
        if (state.value.feedback == Feedback.LOAD_FAILED) load(next)
        if (state.value.needsRelationship) refreshAfterReport()
    }

    private fun refreshAfterReport() {
        if (accountId == null || !state.value.needsRelationship) return
        // Sending succeeded. Only repeat the relationship read, preserving the confirmation.
        request(Feedback.SENT) { current ->
            current.copy(relationship = manager.relationship(accountId), feedback = Feedback.SENT)
        }
    }

    private fun load(cursor: String? = null) {
        request(Feedback.LOAD_FAILED) { current ->
            if (cursor == null) {
                seen.clear()
                next = null
            }
            val page = when {
                accountId == null -> manager.entries(current.section, cursor).let {
                    ModerationManager.Page(current.copy(entries = (current.entries + it.result).distinctBy { row -> row.id }), it.next)
                }
                current.report != null -> manager.evidence(accountId, current.report, cursor).let {
                    ModerationManager.Page(current.copy(report = it.result), it.next)
                }
                else -> ModerationManager.Page(current.copy(relationship = manager.relationship(accountId)), null)
            }
            next = page.next?.takeIf { it.isNotBlank() && seen.add(it) }
            page.result.copy(hasMore = next != null)
        }
    }

    override fun onUndo(entry: Entry) {
        if (entry !in state.value.entries) return
        val blocked = state.value.section == Section.BLOCKED
        request(Feedback.SAVE_FAILED, onSuccess = {
            if (blocked) onAccountUnblocked(entry.id)
        }) { current ->
            manager.undo(current.section, entry.id)
            current.copy(entries = current.entries - entry, feedback = Feedback.SAVED)
        }
    }

    override fun onAction(action: Action) {
        val relationship = state.value.relationship ?: return
        if (state.value.report != null) return
        request(Feedback.SAVE_FAILED, onSuccess = {
            if (action == Action.BLOCK) onAccountBlocked(relationship.id)
            if (action == Action.UNBLOCK) onAccountUnblocked(relationship.id)
        }) { current ->
            val updated = manager.change(relationship, current.domain, action)
            current.copy(relationship = updated, feedback = Feedback.SAVED)
        }
    }

    override fun onOpenReport() {
        if (accountId == null || state.value.busy || state.value.report != null) return
        state.value = state.value.copy(report = Report())
        load()
    }

    override fun onCloseReport() {
        val current = state.value
        if (current.busy || current.report == null) return
        state.value = current.copy(report = null, hasMore = false, feedback = null)
        if (current.relationship == null) load()
    }

    override fun onReason(reason: Reason) = edit { copy(reason = reason, ruleIds = emptySet()) }
    override fun onComment(comment: String) = edit { copy(comment = comment) }
    override fun onRule(id: String) = edit {
        if (reason == Reason.VIOLATION && rules.any { it.id == id }) copy(ruleIds = ruleIds.toggle(id)) else this
    }

    override fun onPost(id: String) = edit {
        if (id == initialPostId || posts.any { it.id == id }) copy(postIds = postIds.toggle(id)) else this
    }

    private fun edit(change: Report.() -> Report) {
        val current = state.value
        if (!current.busy) state.value = current.copy(report = current.report?.change())
    }

    override fun onSend() {
        val report = state.value.report ?: return
        if (!report.valid || accountId == null) return
        request(Feedback.SEND_FAILED, onSuccess = ::refreshAfterReport) { current ->
            manager.send(accountId, report)
            current.copy(report = null, hasMore = false, feedback = Feedback.SENT)
        }
    }

    private fun request(
        failure: Feedback,
        onSuccess: () -> Unit = {},
        operation: suspend (Model) -> Model,
    ) {
        val current = state.value
        if (current.busy) return
        state.value = current.copy(busy = true, feedback = current.feedback?.takeIf { current.needsRelationship })
        scope.launch {
            val result = runCatching { operation(current.copy(feedback = null)) }
            ensureActive()
            state.value = result.getOrElse {
                if (it is CancellationException) throw it
                if (it is TackleException && it.action == TackleException.Action.LOGOUT) onError(it)
                current.copy(feedback = failure)
            }
            if (result.isSuccess) onSuccess()
            if (result.getOrNull()?.feedback == Feedback.SAVED) onChanged()
        }
    }
}

private fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id

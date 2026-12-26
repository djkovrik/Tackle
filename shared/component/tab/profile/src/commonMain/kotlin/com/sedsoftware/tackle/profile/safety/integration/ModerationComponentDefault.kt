package com.sedsoftware.tackle.profile.safety.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SafetyModerationApi
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Confirmation
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import com.sedsoftware.tackle.profile.safety.domain.ModerationManager
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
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
    private val session: PostRequest? = null,
    revisions: StateFlow<Long>? = null,
    private val pendingModeration: MutableMap<String, Confirmation> = mutableMapOf(),
    private val onChanged: () -> Unit,
) : ModerationComponent, ComponentContext by componentContext {
    private val manager = ModerationManager(api)
    private val scope = CoroutineScope(dispatcher + (session ?: EmptyCoroutineContext))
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
        val back = BackCallback {
            state.value.confirmation?.let(::onCancel) ?: onCloseReport()
        }
        val subscription = model.subscribe { back.isEnabled = it.confirmation != null || it.report != null || it.busy }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            expire()
        }
        if (revisions != null) scope.launch {
            revisions.collect { if (!sessionActive()) expire() }
        }
        val pending = accountId?.let(pendingModeration::get)
        if (pending != null && state.value.report == null) reconcile(pending) else load()
    }

    // Even an identical retry failure must replace the previous Compose callbacks.
    private fun publish(model: Model) {
        state.value = model.copy(revision = state.value.revision + 1)
    }

    private fun expire() {
        scope.cancel()
        publish(Model(expiredSession = true))
    }

    private fun sessionActive() = scope.isActive && session?.current?.invoke() != false

    override val canNavigate: Boolean get() = lifecycle.state == Lifecycle.State.RESUMED

    override fun accepts(source: Model): Boolean =
        state.value === source && canNavigate && sessionActive()

    private fun ready(current: Model = state.value) =
        accepts(current) && !current.busy && current.confirmation == null &&
            current.uncertain == null && current.report?.modal != true

    override fun onSection(section: Section) {
        if (!ready() || accountId != null || section == state.value.section) return
        publish(Model(section = section))
        load()
    }

    override fun onLoadMore() {
        val current = state.value
        if (!ready(current) || !current.hasMore) return
        if (current.report == null || current.feedback != Feedback.LOAD_FAILED) load(next)
    }

    override fun onRetry() {
        val current = state.value
        if (!accepts(current) || current.busy) return
        if (current.confirmation != null || current.report?.modal == true) return
        val pending = current.uncertain
        when {
            pending != null -> reconcile(pending)
            current.needsRelationship -> refreshAfterReport()
            current.feedback == Feedback.LOAD_FAILED -> load(next)
        }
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
        val current = state.value
        if (!ready(current) || accountId != null || current.entries.none { it === entry }) return
        val action = when (current.section) {
            Section.MUTED -> Action.UNMUTE
            Section.BLOCKED -> Action.UNBLOCK
            Section.DOMAINS -> Action.UNBLOCK_DOMAIN
        }
        publish(current.copy(confirmation = Confirmation(action, entry.label, entry)))
    }

    override fun onAction(action: Action) {
        val current = state.value
        val relationship = current.relationship ?: return
        if (!ready(current) || current.report != null || manager.matches(relationship, action)) return
        val target = when (action) {
            Action.BLOCK_DOMAIN, Action.UNBLOCK_DOMAIN -> current.domain
            else -> current.handle?.let { "@$it" }
        } ?: return
        val change = Confirmation(action, target)
        when (action) {
            Action.MUTE, Action.MUTE_WITH_NOTIFICATIONS -> write(change)
            else -> publish(current.copy(confirmation = change))
        }
    }

    override fun onCancel(confirmation: Confirmation) {
        val current = state.value
        if (accepts(current) && current.confirmation === confirmation) publish(current.copy(confirmation = null))
    }

    override fun onConfirm(confirmation: Confirmation) {
        val current = state.value
        if (accepts(current) && current.confirmation === confirmation) write(confirmation)
    }

    private fun write(change: Confirmation) {
        if (accountId != null) pendingModeration[accountId] = change
        request(Feedback.SAVE_FAILED, change) { current ->
            val entry = change.entry
            if (entry != null) {
                manager.undo(current.section, entry.id)
                current.copy(entries = current.entries - entry, feedback = Feedback.SAVED)
            } else {
                val updated = manager.change(checkNotNull(current.relationship), current.domain, change.action)
                current.copy(relationship = updated, feedback = Feedback.SAVED)
            }
        }
    }

    private fun reconcile(change: Confirmation) {
        request(Feedback.SAVE_FAILED, change) { current ->
            val entry = change.entry
            val checked = current.copy(uncertain = null)
            if (entry != null) {
                if (manager.removed(current.section, entry.id)) {
                    checked.copy(entries = current.entries - entry, feedback = Feedback.SAVED)
                } else checked
            } else {
                val actual = manager.relationship(checkNotNull(accountId))
                val feedback = Feedback.SAVED.takeIf { manager.matches(actual, change.action) }
                checked.copy(relationship = actual, feedback = feedback)
            }
        }
    }

    private fun changed(change: Confirmation) {
        val id = change.entry?.id ?: checkNotNull(accountId)
        if (change.action == Action.BLOCK) onAccountBlocked(id)
        if (change.action == Action.UNBLOCK) onAccountUnblocked(id)
        onChanged()
    }

    override fun onOpenReport() {
        if (!ready() || accountId == null) return
        if (state.value.reportSent || state.value.report != null) return
        publish(state.value.copy(report = Report(), reportId = state.value.reportId + 1))
        load()
    }

    override fun onCloseReport() {
        val current = state.value
        val draft = current.report ?: return
        if (!accepts(current) || current.busy) return
        when {
            draft.confirming -> publish(current.copy(report = draft.copy(confirming = false)))
            draft.dirty -> publish(current.copy(report = draft.copy(discarding = !draft.discarding)))
            else -> closeReport(current)
        }
    }

    override fun onDiscardReport(source: Report) {
        val current = state.value
        if (!accepts(current) || current.busy) return
        if (current.report === source && source.discarding) closeReport(current)
    }

    private fun closeReport(current: Model) {
        publish(current.copy(report = null, hasMore = false, feedback = null))
        if (current.relationship == null) accountId?.let(pendingModeration::get)?.let(::reconcile) ?: load()
    }

    override fun onTogglePosts() = edit { copy(postsOpen = !postsOpen) }

    override fun onExpandPost(id: String) = edit {
        if (postsOpen && posts.any { it.id == id }) copy(expanded = expanded.toggle(id)) else this
    }

    override fun onReason(reason: Reason) = edit {
        if (this.reason == reason || (reason == Reason.VIOLATION && rules.isEmpty())) this
        else copy(reason = reason, ruleIds = emptySet())
    }

    override fun onComment(comment: String) = edit { copy(comment = comment) }
    override fun onRule(id: String) = edit {
        if (reason == Reason.VIOLATION && rules.any { it.id == id }) copy(ruleIds = ruleIds.toggle(id)) else this
    }

    override fun onPost(id: String) = edit {
        if (id == initialPostId || posts.any { it.id == id }) copy(postIds = postIds.toggle(id)) else this
    }

    private fun edit(change: Report.() -> Report) {
        val current = state.value
        val draft = current.report ?: return
        if (ready(current)) publish(current.copy(report = draft.change()))
    }

    override fun onSend() {
        val current = state.value
        val draft = current.report ?: return
        if (!ready(current) || !draft.valid) return
        if (accountId.isNullOrBlank() || current.handle.isNullOrBlank()) return
        publish(current.copy(report = draft.copy(confirming = true)))
    }

    override fun onConfirmReport(source: Report) {
        val current = state.value
        if (!accepts(current) || current.report !== source || !source.confirming) return
        if (!source.valid || accountId == null || current.busy) return
        // Consume this exact prompt before launching. A subsequent attempt needs a fresh review.
        val draft = source.copy(confirming = false)
        request(Feedback.SEND_FAILED, onSuccess = ::refreshAfterReport, initial = current.copy(report = draft)) { sending ->
            manager.send(accountId, draft)
            // Even a profile entry with cached flags needs a new relationship read.
            sending.copy(report = null, relationship = null, hasMore = false, feedback = Feedback.SENT, reportSent = true)
        }
    }

    private fun request(
        failure: Feedback,
        change: Confirmation? = null,
        onSuccess: () -> Unit = {},
        initial: Model = state.value,
        operation: suspend (Model) -> Model,
    ) {
        val current = initial.copy(confirmation = null)
        if (current.busy || !sessionActive()) return
        val feedback = current.feedback?.takeIf { current.needsRelationship }
        publish(
            current.copy(
                busy = true, writing = failure == Feedback.SAVE_FAILED || failure == Feedback.SEND_FAILED,
                sendingReport = failure == Feedback.SEND_FAILED, feedback = feedback,
            )
        )
        scope.launch {
            if (!sessionActive()) return@launch expire()
            val result = runCatching { operation(current.copy(feedback = null)) }
            // A cancelled child request may have reached the server. Only discard
            // the result silently when this component itself has been cancelled.
            ensureActive()
            if (!sessionActive()) return@launch expire()
            val outcome = result.getOrElse {
                if (it is TackleException && it.action == TackleException.Action.LOGOUT) onError(it)
                if (failure == Feedback.SEND_FAILED) {
                    val draft = checkNotNull(current.report).copy(unconfirmed = true)
                    // A failed evidence page still has its own read-only retry.
                    current.copy(
                        report = draft,
                        failedAttempts = current.failedAttempts + 1,
                        feedback = current.feedback?.takeIf { it == Feedback.LOAD_FAILED } ?: failure,
                    )
                } else current.copy(feedback = failure, uncertain = change)
            }
            if (!sessionActive()) return@launch
            if (result.isSuccess && change != null && pendingModeration[accountId] === change) {
                pendingModeration.remove(accountId)
            }
            publish(outcome)
            if (result.isSuccess && sessionActive()) {
                if (change != null && outcome.feedback == Feedback.SAVED) changed(change)
                onSuccess()
            }
        }
    }
}

private fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id

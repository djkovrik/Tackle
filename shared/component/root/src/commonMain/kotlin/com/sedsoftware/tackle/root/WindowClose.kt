package com.sedsoftware.tackle.root

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.editor.EditorComponent.Draft
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import kotlinx.datetime.toLocalDateTime

/** D08.72. Only the desktop host requests exit. All decisions run synchronously on the UI thread. */
class WindowClose internal constructor(
    lifecycle: Lifecycle,
    private val stack: Value<ChildStack<*, RootComponent.Child>>,
    private val sessionCheck: () -> (() -> Boolean) = { { true } },
    private val pendingDeletes: () -> Value<Int>? = { null },
) {
    enum class Form {
        Profile, Editor, EditorWithAttachments, Edit, Collection, ListChanges, FilterChanges, PrivateNote, Report, NotificationRules,
        Follow, Scheduled, Directory, Direct, DirectWithAttachments, Endorsement, FeaturedTag,
    }

    sealed interface Prompt {
        data object Idle : Prompt
        data object Saving : Prompt
        class Confirm internal constructor(val losses: List<Form>, val stay: () -> Unit, val discard: () -> Unit) : Prompt {
            val forms: Set<Form> = losses.toSet()
        }
    }

    private val current = MutableValue<Prompt>(Prompt.Idle)
    val prompt: Value<Prompt> = current
    private val subscriptions = mutableListOf<Cancellation>()
    private var finished = false
    private val dismissals = mutableSetOf<() -> Unit>()

    // Replace local confirmations before taking the snapshot, leaving the underlying draft intact.
    fun beforeRequest(dismiss: () -> Unit): () -> Unit {
        dismissals += dismiss
        return { dismissals -= dismiss }
    }

    init {
        lifecycle.doOnDestroy {
            finished = true
            clear()
        }
    }

    fun request(exit: () -> Unit) {
        if (finished || current.value != Prompt.Idle) return
        dismissals.toList().forEach { it() }
        val snapshot = Snapshot()
        snapshot.collect(stack)
        when {
            snapshot.saving -> current.value = Prompt.Saving
            snapshot.forms.isEmpty() -> finish(exit)
            else -> {
                // A stale click from a dismissed or replaced dialog must never approve another request.
                val sameSession = sessionCheck()
                lateinit var decision: Prompt.Confirm
                decision = Prompt.Confirm(
                    losses = snapshot.forms.toList(),
                    stay = { if (current.value === decision) clear() },
                    discard = {
                        if (current.value === decision) {
                            if (sameSession() && snapshot.currentEditors()) finish(exit) else clear()
                        }
                    },
                )
                current.value = decision
            }
        }
    }

    private fun finish(exit: () -> Unit) {
        finished = true
        clear()
        exit()
    }

    private fun clear() {
        subscriptions.forEach { it.cancel() }
        subscriptions.clear()
        current.value = Prompt.Idle
    }

    // Observe only while a decision is pending. Any route or draft change invalidates consent.
    // Retained tabs still own drafts, even when another tab or a root child covers them.
    private inner class Snapshot {
        val forms = mutableListOf<Form>()
        var saving = false

        // Directory presentation is a StateFlow. Its draft is observable as a Value,
        // but cancelling and reopening the same filters replaces the owner.
        private val editors = mutableListOf<() -> Boolean>()
        fun currentEditors(): Boolean = editors.all { it() }

        private fun collectManagement(busy: Boolean, draft: String, form: Form) {
            if (busy) saving = true
            if (draft.isNotEmpty()) forms += form
        }

        private fun collectCollection(route: RootComponent.Child.Collections) {
            val component = route.component
            if (component.model.value.discardRequest != null) component.onKeepEditing()
            val model = watch(component.model)
            val busyDraft = model.draft != null && model.busy
            if (model.writing || model.addingMember || busyDraft) saving = true
            val enteringAddress = model.pickerInstance != null && model.address.isNotEmpty()
            if (model.dirty || enteringAddress) forms += Form.Collection
        }

        private fun collectReport(route: RootComponent.Child.Moderation) {
            val moderation = route.component
            if (moderation.model.value.report?.modal == true) moderation.onCloseReport()
            val model = watch(moderation.model)
            if (model.sendingReport || model.writing) saving = true
            if (model.report?.dirty == true) forms += Form.Report
        }

        private fun collectFilter(route: RootComponent.Child.Filters) {
            val filters = route.component
            if (filters.model.value.confirmDiscard) filters.onDiscard(false)
            val model = watch(filters.model)
            if (model.writing || (model.busy && model.draft != null)) saving = true
            if (model.dirty) forms += Form.FilterChanges
        }

        fun collect(root: Value<ChildStack<*, RootComponent.Child>>) {
            val entries = watch(root).items
            pendingDeletes()?.let { if (watch(it) > 0) saving = true }
            for (entry in entries) {
                when (val route = entry.instance) {
                    is RootComponent.Child.Main -> collectTabs(route)
                    is RootComponent.Child.Privacy -> if (watch(route.component.model).stage == PrivacyComponent.Stage.DELETING) {
                        saving = true
                    }
                    is RootComponent.Child.Moderation -> collectReport(route)
                    is RootComponent.Child.Filters -> collectFilter(route)
                    is RootComponent.Child.AccountProfile -> collectDetail(route.component)
                    is RootComponent.Child.Lists -> collectLists(route.component)
                    is RootComponent.Child.FeaturedTags -> {
                        val model = watch(route.component.model)
                        collectManagement(model.busy, model.draft, Form.FeaturedTag)
                    }
                    is RootComponent.Child.Reactions -> {
                        val model = watch(route.component.model)
                        collectManagement(model.busy, model.draft, Form.Endorsement)
                    }
                    is RootComponent.Child.Collections -> collectCollection(route)
                    is RootComponent.Child.Edit -> collectEdit(route)
                    is RootComponent.Child.Scheduled -> collectScheduled(route)
                    is RootComponent.Child.Editor -> collectEditor(route)
                    else -> collectWrites(route)
                }
            }
        }

        private fun collectEdit(route: RootComponent.Child.Edit) {
            val edit = route.component
            if (edit.model.value.confirmingDiscard) edit.onKeepEditing()
            val model = watch(edit.model)
            if (model.saving) saving = true
            if (model.dirty) forms += Form.Edit
        }

        private fun collectWrites(route: RootComponent.Child) {
            when (route) {
                is RootComponent.Child.Quotes -> {
                    val model = watch(route.component.model)
                    if (model.saving || model.busyIds.isNotEmpty()) saving = true
                }
                is RootComponent.Child.Inbox -> if (watch(route.component.model).busyId != null) saving = true
                is RootComponent.Child.Instance -> if (watch(route.component.model).busyId != null) saving = true
                is RootComponent.Child.ViewTimeline -> route.tag?.let { if (watch(it.model).writing) saving = true }
                is RootComponent.Child.FollowedTags -> if (watch(route.component.model).writing) saving = true
                else -> Unit
            }
        }

        private fun collectScheduled(route: RootComponent.Child.Scheduled) {
            val details = watch(route.component.details).child?.instance ?: return
            details.model.value.panel?.let { if (it is ScheduledDetailsComponent.Panel.Confirm) details.onDismiss(it) }
            val model = watch(details.model)
            if (model.saving) saving = true
            val picker = model.panel as? ScheduledDetailsComponent.Panel.Picker
            if (picker != null) {
                watch(picker.input.revision).changed?.let { changed ->
                    if (changed) forms += Form.Scheduled
                    return
                }
            }
            collectScheduleDraft(model)
        }

        private fun collectScheduleDraft(model: ScheduledDetailsComponent.Model) {
            val draft = model.draft ?: return
            val post = model.status ?: return
            val original = post.scheduledInstant?.toLocalDateTime(draft.zone) ?: post.scheduledAt
            if (draft.local.date != original.date || draft.local.hour != original.hour || draft.local.minute != original.minute) {
                forms += Form.Scheduled
            }
        }

        private fun collectEditor(route: RootComponent.Child.Editor) {
            val editor = route.component
            editor.discardRequest.value.request?.let { editor.resolveDiscard(it, false) }
            when (editor.draftForClose { watch(it) }) {
                Draft.Clean -> Unit
                Draft.Sending -> saving = true
                Draft.Changed -> forms += if (route.direct) Form.Direct else Form.Editor
                Draft.WithAttachments -> forms += if (route.direct) Form.DirectWithAttachments else Form.EditorWithAttachments
            }
        }

        private fun collectDetail(component: AccountProfileComponent) {
            val current = component.model.value
            val form = current.detail
            if (form?.page == DetailPage.DISCARD || form?.page == DetailPage.DELETE) {
                component.onDetail(DetailAction.BACK, current)
            }
            val model = watch(component.model)
            if (model.relationshipWriting) saving = true
            model.followSettings?.let {
                if (watch(it.languageChanges.revision).changed == true || it.dirty) forms += Form.Follow
            }
            if (model.dirtyNote) forms += Form.PrivateNote
        }

        private fun collectLists(component: ListsComponent) {
            val current = component.model.value
            current.editor?.takeIf { it.discard || it.deleting }?.let(component::onEditorCancel)
            current.removal?.takeUnless { current.busy }?.let(component::onCancelRemoval)
            val model = watch(component.model)
            if (model.busy) saving = true
            if (model.editor?.dirty == true) forms += Form.ListChanges
        }

        private fun collectPolicy(requests: AlertRequestsComponent) {
            val before = requests.model.value
            if (before.policyPicker != null || before.policyDiscard != null) {
                requests.onPolicy(before.policyVersion, PolicyAction.Cancel)
            }
            val model = watch(requests.model)
            if (model.responding) saving = true
            if (model.policyDraft == null) return
            if (model.policyLoading) saving = true else forms += Form.NotificationRules
        }

        private fun collectDirectory(tab: MainComponent.Child.ExploreTab) {
            val discovery = tab.component.discovery
            val model = watch(discovery.model)
            if (model.writing) saving = true
            val directory = model.directory
            val owner = discovery.editor.value
            editors += { discovery.editor.value === owner }
            if (owner != null && watch(owner.draft) != directory) forms += Form.Directory
        }

        private fun collectTabs(route: RootComponent.Child.Main) {
            if (watch(route.preferences.model.map { it.clearing })) saving = true
            val main = route.component
            for (tab in watch(main.childStack).items) {
                (tab.instance as? MainComponent.Child.ExploreTab)?.let(::collectDirectory)
                (tab.instance as? MainComponent.Child.NotificationsTab)?.let {
                    if (watch(it.component.model).busyId != null) saving = true
                    collectPolicy(it.component.alertRequests)
                }
                val profile = tab.instance as? MainComponent.Child.ProfileTab ?: continue
                profile.followRequests?.let { if (watch(it.model).busyId != null) saving = true }
                val approval = watch(profile.component.approval)
                if (approval.locked != null && approval.busy) saving = true
                val editor = profile.component.editor
                // Replace the editor's discard prompt with the window decision, keeping its draft.
                if (editor.model.value.confirmDiscard) editor.onKeepEditing()
                // The write and its read-back are a single operation for the window.
                if (editor.model.value.saving) {
                    watch(editor.model.map { it.saving })
                    saving = true
                } else {
                    val model = watch(editor.model)
                    if (model.open && model.dirty) forms += Form.Profile
                }
            }
        }

        private fun <T : Any> watch(source: Value<T>): T {
            val initial = source.value
            subscriptions += source.subscribe { if (it != initial) clear() }
            return initial
        }
    }
}

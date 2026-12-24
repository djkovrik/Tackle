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

/** D08.72. Only the desktop host requests exit. All decisions run synchronously on the UI thread. */
class WindowClose internal constructor(
    lifecycle: Lifecycle,
    private val stack: Value<ChildStack<*, RootComponent.Child>>,
) {
    enum class Form {
        Profile, Editor, EditorWithAttachments, Edit, Collection, ListChanges, FilterChanges, PrivateNote, Report, NotificationRules,
    }

    sealed interface Prompt {
        data object Idle : Prompt
        data object Saving : Prompt
        class Confirm internal constructor(val forms: Set<Form>, val stay: () -> Unit, val discard: () -> Unit) : Prompt
    }

    private val current = MutableValue<Prompt>(Prompt.Idle)
    val prompt: Value<Prompt> = current
    private val subscriptions = mutableListOf<Cancellation>()
    private var finished = false

    init {
        lifecycle.doOnDestroy {
            finished = true
            clear()
        }
    }

    fun request(exit: () -> Unit) {
        if (finished || current.value != Prompt.Idle) return
        val snapshot = Snapshot()
        snapshot.collect(stack)
        when {
            snapshot.saving -> current.value = Prompt.Saving
            snapshot.forms.isEmpty() -> finish(exit)
            else -> {
                // A stale click from a dismissed or replaced dialog must never approve another request.
                lateinit var decision: Prompt.Confirm
                decision = Prompt.Confirm(
                    forms = snapshot.forms,
                    stay = { if (current.value === decision) clear() },
                    discard = { if (current.value === decision) finish(exit) },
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
        val forms = mutableSetOf<Form>()
        var saving = false

        private fun collectManagement(busy: Boolean, draft: String) {
            if (busy) saving = true
            if (draft.isNotEmpty()) forms += Form.Profile
        }

        private fun collectCollection(route: RootComponent.Child.Collections) {
            val component = route.component
            if (component.model.value.discardRequest != null) component.onKeepEditing()
            val model = watch(component.model)
            if (model.addingMember || (model.draft != null && model.busy)) saving = true
            if (model.dirty) forms += Form.Collection
        }

        private fun collectReport(route: RootComponent.Child.Moderation) {
            val moderation = route.component
            if (moderation.model.value.report?.modal == true) moderation.onCloseReport()
            val model = watch(moderation.model)
            if (model.sendingReport) saving = true
            if (model.report?.dirty == true) forms += Form.Report
        }

        private fun collectFilter(route: RootComponent.Child.Filters) {
            val filters = route.component
            if (filters.model.value.confirmDiscard) filters.onDiscard(false)
            val model = watch(filters.model)
            if (model.busy && model.draft != null) saving = true
            if (model.dirty) forms += Form.FilterChanges
        }

        fun collect(root: Value<ChildStack<*, RootComponent.Child>>) {
            for (entry in watch(root).items) {
                when (val route = entry.instance) {
                    is RootComponent.Child.Main -> collectTabs(route.component)
                    is RootComponent.Child.Moderation -> collectReport(route)
                    is RootComponent.Child.Filters -> collectFilter(route)
                    is RootComponent.Child.AccountProfile -> collectDetail(route.component)
                    is RootComponent.Child.Lists -> collectLists(route.component)
                    is RootComponent.Child.FeaturedTags -> {
                        val model = watch(route.component.model)
                        collectManagement(model.busy, model.draft)
                    }
                    is RootComponent.Child.Reactions -> {
                        val model = watch(route.component.model)
                        collectManagement(model.busy, model.draft)
                    }
                    is RootComponent.Child.Collections -> collectCollection(route)
                    is RootComponent.Child.Edit -> {
                        val edit = route.component
                        if (edit.model.value.confirmingDiscard) edit.onKeepEditing()
                        val model = watch(edit.model)
                        if (model.saving) saving = true
                        if (model.dirty) forms += Form.Edit
                    }
                    is RootComponent.Child.Editor -> collectEditor(route.component)
                    else -> Unit
                }
            }
        }

        private fun collectEditor(editor: com.sedsoftware.tackle.editor.EditorComponent) {
            editor.discardRequest.value.request?.let { editor.resolveDiscard(it, false) }
            when (editor.draftForClose { watch(it) }) {
                Draft.Clean -> Unit
                Draft.Sending -> saving = true
                Draft.Changed -> forms += Form.Editor
                Draft.WithAttachments -> forms += Form.EditorWithAttachments
            }
        }

        private fun collectDetail(component: AccountProfileComponent) {
            val current = component.model.value
            val form = current.detail ?: return
            if (form.page == DetailPage.DISCARD || form.page == DetailPage.DELETE) {
                component.onDetail(DetailAction.BACK, current)
            }
            val model = watch(component.model)
            if (model.relationshipBusy) saving = true
            if (model.dirtyNote) forms += Form.PrivateNote
        }

        private fun collectLists(component: ListsComponent) {
            val current = component.model.value
            if (current.editor == null && current.removal == null && current.pendingMembership == null) return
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
            if (model.policyDraft == null) return
            if (model.policyLoading) saving = true else forms += Form.NotificationRules
        }

        private fun collectTabs(main: MainComponent) {
            for (tab in watch(main.childStack).items) {
                (tab.instance as? MainComponent.Child.NotificationsTab)?.let { collectPolicy(it.component.alertRequests) }
                val profile = tab.instance as? MainComponent.Child.ProfileTab ?: continue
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

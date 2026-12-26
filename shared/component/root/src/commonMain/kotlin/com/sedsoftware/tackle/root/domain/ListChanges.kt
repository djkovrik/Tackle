package com.sedsoftware.tackle.root.domain

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.ListsApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.root.ListsComponent.Membership
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.ListsComponent.Removal
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A missing receipt is never permission to send the mutation again. */
internal class ListChanges(private val api: ListsApi, private val session: PostRequest) {
    sealed interface Outcome {
        class Applied(val model: Model, val id: String, val affectsHome: Boolean) : Outcome {
            constructor(model: Model, list: MastodonList) : this(model, list.id, list.exclusive == true)
        }

        class Failed(val model: Model, val uncertain: Boolean) : Outcome
    }

    suspend fun submit(model: Model, delete: Boolean): Outcome {
        if (!model.uncertain) {
            try {
                return write(model, delete)
            } catch (error: RemoteServerException) {
                if (error.action == com.sedsoftware.tackle.domain.TackleException.Action.LOGOUT) throw error
                if (error.code in rejected) return Outcome.Failed(model, false)
            } catch (_: Exception) {
                // Transport failure, malformed receipt or mismatched ID. Verify against the same session below.
            }
        }
        currentCoroutineContext().ensureActive()
        check(session.current())
        return reconcile(model, delete)
    }

    private suspend fun write(model: Model, delete: Boolean): Outcome.Applied {
        model.pendingMembership?.let {
            if (it.add) api.addListAccounts(it.list.id, listOf(it.accountId))
            else api.removeListAccounts(it.list.id, listOf(it.accountId))
            return model.confirmed(it)
        }
        model.removal?.let {
            api.removeListAccounts(it.listId, listOf(it.accountId))
            return model.removed(it)
        }
        return writeEditor(model, delete)
    }

    private suspend fun writeEditor(model: Model, delete: Boolean): Outcome.Applied {
        val editor = checkNotNull(model.editor)
        val original = editor.original
        if (delete) {
            api.deleteList(checkNotNull(original).id)
            return model.deleted(original)
        }
        val params = editor.draft.trimmed()
        val saved = if (original == null) {
            api.createList(params).also { result ->
                check(result.id.isNotBlank() && model.lists.none { it.id == result.id })
            }
        } else {
            api.updateList(original.id, params).also { check(it.id == original.id) }
        }
        return model.saved(original, saved)
    }

    private suspend fun reconcile(model: Model, delete: Boolean): Outcome {
        model.pendingMembership?.let {
            val present = api.getAccountLists(it.accountId).any { list -> list.id == it.list.id }
            return if (present == it.add) model.confirmed(it) else Outcome.Failed(model, false)
        }
        model.removal?.let { target ->
            val present = api.getAccountLists(target.accountId).any { it.id == target.listId }
            return if (present) Outcome.Failed(model, false) else model.removed(target)
        }
        val editor = checkNotNull(model.editor)
        val original = editor.original
        val sent = editor.draft.trimmed()
        return when {
            original == null -> {
                // Titles are not unique. Surface possible duplicates in the catalog without claiming ownership.
                val lists = api.getLists().distinctBy { it.id }
                // An earlier snapshot cannot rule out a delayed POST either. This draft stays read-only.
                Outcome.Failed(model.copy(lists = lists), uncertain = true)
            }
            delete -> if (api.getLists().none { it.id == original.id }) model.deleted(original) else Outcome.Failed(model, false)
            else -> {
                val actual = api.getList(original.id)
                check(actual.id == original.id)
                if (sent.matches(actual)) model.saved(original, actual) else Outcome.Failed(model, false)
            }
        }
    }

    private fun Model.confirmed(change: Membership): Outcome.Applied {
        val ids = if (change.add) memberships + change.list.id else memberships - change.list.id
        return Outcome.Applied(copy(memberships = ids), change.list)
    }

    private fun ParamsList.trimmed() = copy(title = title.trim())

    private fun ParamsList.matches(list: MastodonList): Boolean =
        title == list.title && (repliesPolicy == null || repliesPolicy == list.repliesPolicy) &&
            (exclusive == null || exclusive == list.exclusive)

    private fun Model.saved(previous: MastodonList?, saved: MastodonList): Outcome.Applied {
        val updated = if (previous == null) lists + saved else lists.map { if (it.id == saved.id) saved else it }
        return Outcome.Applied(copy(lists = updated), saved.id, previous != null && previous.exclusive != saved.exclusive)
    }

    private fun Model.deleted(list: MastodonList): Outcome.Applied =
        Outcome.Applied(copy(lists = lists.filterNot { it.id == list.id }, memberships = memberships - list.id), list)

    private fun Model.removed(target: Removal): Outcome.Applied =
        Outcome.Applied(copy(members = members.filterNot { it.id == target.accountId }), checkNotNull(selected))

    private companion object {
        val rejected = setOf(400, 401, 403, 404, 409, 422, 429)
    }
}

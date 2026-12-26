package com.sedsoftware.tackle.profile.safety.domain

import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SafetyModerationApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ModerationManager(private val api: SafetyModerationApi) {
    data class Page<T>(val result: T, val next: String?)

    suspend fun entries(section: Section, cursor: String?): Page<List<Entry>> = when (section) {
        Section.MUTED -> api.getMutes(cursor).entries()
        Section.BLOCKED -> api.getBlocks(cursor).entries()
        Section.DOMAINS -> api.getDomainBlocks(cursor).let { page ->
            Page(page.items.map { Entry(it, it) }, page.nextMaxId)
        }
    }

    private fun AccountPage.entries() = Page(items.map { Entry(it.id, "@${it.acct.removePrefix("@")}") }, nextMaxId)

    suspend fun undo(section: Section, id: String) {
        when (section) {
            Section.MUTED -> api.unmuteAccount(id).verify(id, Action.UNMUTE)
            Section.BLOCKED -> api.setAccountBlocked(id, false).verify(id, Action.UNBLOCK)
            Section.DOMAINS -> api.setDomainBlocked(id, false)
        }
    }

    suspend fun relationship(id: String): SafetyRelationship = api.getSafetyRelationship(id).also { check(it.id == id) }

    suspend fun change(current: SafetyRelationship, domain: String?, action: Action): SafetyRelationship {
        val id = current.id
        val updated = when (action) {
            Action.MUTE, Action.MUTE_WITH_NOTIFICATIONS -> api.muteAccount(id, action == Action.MUTE_WITH_NOTIFICATIONS)
            Action.UNMUTE -> api.unmuteAccount(id)
            Action.BLOCK, Action.UNBLOCK -> api.setAccountBlocked(id, action == Action.BLOCK)
            Action.BLOCK_DOMAIN, Action.UNBLOCK_DOMAIN -> {
                val blocked = action == Action.BLOCK_DOMAIN
                api.setDomainBlocked(checkNotNull(domain), blocked)
                current.copy(domainBlocking = blocked)
            }
        }
        updated.verify(id, action)
        return updated
    }

    private fun SafetyRelationship.verify(expectedId: String, action: Action) {
        check(id == expectedId)
        check(matches(this, action))
    }

    fun matches(flags: SafetyRelationship, action: Action): Boolean = with(flags) {
        when (action) {
            Action.MUTE -> muting && !mutingNotifications
            Action.MUTE_WITH_NOTIFICATIONS -> muting && mutingNotifications
            Action.UNMUTE -> !muting && !mutingNotifications
            Action.BLOCK, Action.UNBLOCK -> blocking == (action == Action.BLOCK)
            Action.BLOCK_DOMAIN, Action.UNBLOCK_DOMAIN -> domainBlocking == (action == Action.BLOCK_DOMAIN)
        }
    }

    // Absence on the first page is not proof of removal. A looping cursor is inconclusive.
    suspend fun removed(section: Section, id: String): Boolean {
        val cursors = mutableSetOf<String>()
        val entriesSeen = mutableSetOf<String>()
        var cursor: String? = null
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = entries(section, cursor)
            check(page.result.all { it.id.isNotBlank() && entriesSeen.add(it.id) })
            if (page.result.any { it.id == id }) return false
            cursor = page.next ?: return true
            check(cursor.isNotBlank() && cursor.none(Char::isWhitespace) && cursors.add(cursor))
        }
    }

    suspend fun evidence(id: String, draft: Report, cursor: String?): Page<Report> {
        val rules = if (cursor == null) api.getRules() else draft.rules
        currentCoroutineContext().ensureActive()
        check(currentCoroutineContext()[PostRequest]?.current?.invoke() != false)
        val page = api.reportStatuses(id, cursor)
        val posts = page.items.filter {
            it.id.isNotBlank() && it.account.id == id && it.reblog == null && it.activeFilters(FilterContext.ACCOUNT).isEmpty()
        }.map {
            val summary = it.spoilerText.ifBlank { it.contentAsPlainText }.ifBlank { "#${it.id}" }
            Entry(it.id, "${it.createdAtPretty}\n$summary")
        }
        // Keep the first position but replace stale descriptions, including newly added warnings.
        val latest = (draft.posts + posts).associateBy { it.id }.values.toList()
        return Page(draft.copy(rules = rules, posts = latest), page.nextMaxId)
    }

    suspend fun send(id: String, draft: Report) = api.reportAccount(
        AccountReport(id, draft.reason.name.lowercase(), draft.comment.trim(), draft.ruleIds.toList(), draft.postIds.toList())
    )
}

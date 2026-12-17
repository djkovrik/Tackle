package com.sedsoftware.tackle.profile.safety.domain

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

internal class ModerationManager(private val api: SafetyModerationApi) {
    data class Page<T>(val result: T, val next: String?)

    suspend fun entries(section: Section, cursor: String?): Page<List<Entry>> = when (section) {
        Section.MUTED -> api.getMutes(cursor).entries()
        Section.BLOCKED -> api.getBlocks(cursor).entries()
        Section.DOMAINS -> api.getDomainBlocks(cursor).let { page ->
            Page(page.items.map { Entry(it, it) }, page.nextMaxId)
        }
    }

    private fun AccountPage.entries() = Page(items.map { Entry(it.id, "@${it.acct}") }, nextMaxId)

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
        when (action) {
            Action.MUTE -> check(muting && !mutingNotifications)
            Action.MUTE_WITH_NOTIFICATIONS -> check(muting && mutingNotifications)
            Action.UNMUTE -> check(!muting && !mutingNotifications)
            Action.BLOCK, Action.UNBLOCK -> check(blocking == (action == Action.BLOCK))
            // The domain endpoint returns no relationship, only HTTP success.
            Action.BLOCK_DOMAIN, Action.UNBLOCK_DOMAIN -> Unit
        }
    }

    suspend fun evidence(id: String, draft: Report, cursor: String?): Page<Report> {
        val rules = if (cursor == null) api.getRules() else draft.rules
        val page = api.reportStatuses(id, cursor)
        val posts = page.items.filter {
            it.account.id == id && it.reblog == null && it.activeFilters(FilterContext.ACCOUNT).isEmpty()
        }.map {
            val summary = it.spoilerText.ifBlank { it.contentAsPlainText }.ifBlank { "#${it.id}" }
            Entry(it.id, "${it.createdAtPretty}\n$summary")
        }
        return Page(draft.copy(rules = rules, posts = (draft.posts + posts).distinctBy { it.id }), page.nextMaxId)
    }

    suspend fun send(id: String, draft: Report) = api.reportAccount(
        AccountReport(id, draft.reason.name.lowercase(), draft.comment.trim(), draft.ruleIds.toList(), draft.postIds.toList())
    )
}

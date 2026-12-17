package com.sedsoftware.tackle.profile.safety

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship

interface ModerationComponent {
    enum class Section { MUTED, BLOCKED, DOMAINS }
    enum class Action { MUTE, MUTE_WITH_NOTIFICATIONS, UNMUTE, BLOCK, UNBLOCK, BLOCK_DOMAIN, UNBLOCK_DOMAIN }
    enum class Reason { SPAM, VIOLATION, OTHER }
    enum class Feedback { LOAD_FAILED, SAVE_FAILED, SEND_FAILED, SAVED, SENT }

    data class Entry(val id: String, val label: String)

    data class Report(
        val reason: Reason = Reason.OTHER,
        val comment: String = "",
        val rules: List<Rule> = emptyList(),
        val posts: List<Entry> = emptyList(),
        val ruleIds: Set<String> = emptySet(),
        val postIds: Set<String> = emptySet(),
        val initialPostId: String? = null,
    ) {
        val valid: Boolean
            get() = when (reason) {
                Reason.SPAM -> true
                Reason.VIOLATION -> ruleIds.isNotEmpty()
                Reason.OTHER -> comment.isNotBlank()
            }
    }

    data class Model(
        val handle: String? = null,
        val relationship: SafetyRelationship? = null,
        val section: Section = Section.MUTED,
        val entries: List<Entry> = emptyList(),
        val report: Report? = null,
        val busy: Boolean = false,
        val hasMore: Boolean = false,
        val feedback: Feedback? = null,
    ) {
        val needsRelationship: Boolean
            get() = feedback == Feedback.SENT && relationship == null && !busy

        val domain: String?
            get() = handle?.substringAfter('@', "")?.takeIf { it.isNotBlank() }
    }

    val model: Value<Model>
    fun onSection(section: Section)
    fun onLoadMore()
    fun onRetry()
    fun onUndo(entry: Entry)
    fun onAction(action: Action)
    fun onOpenReport()
    fun onCloseReport()
    fun onReason(reason: Reason)
    fun onComment(comment: String)
    fun onRule(id: String)
    fun onPost(id: String)
    fun onSend()
}

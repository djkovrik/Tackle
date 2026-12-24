package com.sedsoftware.tackle.profile.safety

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship

interface ModerationComponent : ReportActions {
    enum class Section { MUTED, BLOCKED, DOMAINS }
    enum class Action { MUTE, MUTE_WITH_NOTIFICATIONS, UNMUTE, BLOCK, UNBLOCK, BLOCK_DOMAIN, UNBLOCK_DOMAIN }
    enum class Reason { SPAM, VIOLATION, OTHER }
    enum class Feedback { LOAD_FAILED, SAVE_FAILED, SEND_FAILED, SAVED, SENT }

    data class Entry(val id: String, val label: String)

    data class Confirmation(val action: Action, val target: String, val entry: Entry? = null)

    data class Report(
        val reason: Reason = Reason.OTHER,
        val comment: String = "",
        val rules: List<Rule> = emptyList(),
        val posts: List<Entry> = emptyList(),
        val ruleIds: Set<String> = emptySet(),
        val postIds: Set<String> = emptySet(),
        val initialPostId: String? = null,
        val postsOpen: Boolean = false,
        val expanded: Set<String> = emptySet(),
        val discarding: Boolean = false,
        val confirming: Boolean = false,
        val unconfirmed: Boolean = false,
    ) {
        val modal: Boolean get() = discarding || confirming

        val dirty: Boolean
            get() = unconfirmed || comment.isNotEmpty() || reason != Reason.OTHER || postIds != setOfNotNull(initialPostId)

        // A late description fills the pinned row without selecting it again.
        val evidence: List<Entry>
            get() {
                val id = initialPostId ?: return posts
                val original = posts.firstOrNull { it.id == id } ?: Entry(id, "")
                return listOf(original) + posts.filterNot { it.id == id }
            }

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
        val confirmation: Confirmation? = null,
        val uncertain: Confirmation? = null,
        val reportSent: Boolean = false,
        val failedAttempts: Long = 0,
        val sendingReport: Boolean = false,
        val reportId: Long = 0,
        val expiredSession: Boolean = false,
        val revision: Long = 0,
        val writing: Boolean = false,
    ) {
        val deferNavigation: Boolean
            get() = report != null || confirmation != null || busy || uncertain != null

        val needsRelationship: Boolean
            get() = feedback == Feedback.SENT && relationship == null && !busy

        val domain: String?
            get() = handle?.substringAfter('@', "")?.takeIf { host ->
                host.isNotBlank() && host.none { it.isWhitespace() || it in "@/\\?#" }
            }
    }

    val model: Value<Model>
    val canNavigate: Boolean get() = true
    fun accepts(source: Model): Boolean = model.value === source
    fun onConfirm(confirmation: Confirmation)
    fun onCancel(confirmation: Confirmation)
    fun onSection(section: Section)
    fun onLoadMore()
    fun onRetry()
    fun onUndo(entry: Entry)
    fun onAction(action: Action)
}

interface ReportActions {
    fun onOpenReport()
    fun onCloseReport()
    fun onDiscardReport(source: ModerationComponent.Report)
    fun onTogglePosts()
    fun onExpandPost(id: String)
    fun onReason(reason: ModerationComponent.Reason)
    fun onComment(comment: String)
    fun onRule(id: String)
    fun onPost(id: String)
    fun onSend()
    fun onConfirmReport(source: ModerationComponent.Report)
}

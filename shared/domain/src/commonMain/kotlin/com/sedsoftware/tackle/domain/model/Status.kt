package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime

data class Status(
    val id: String,
    val uri: String,
    val createdAt: LocalDateTime,
    val createdAtShort: ShortDateUnit,
    val createdAtPretty: String,
    val account: Account,
    val content: String,
    val contentAsPlainText: String,
    val visibility: StatusVisibility,
    val sensitive: Boolean,
    val spoilerText: String,
    val mediaAttachments: List<MediaAttachment>,
    val application: Application?,
    val mentions: List<StatusMention>,
    val tags: List<StatusTag>,
    val emojis: List<CustomEmoji>,
    val reblogsCount: Int,
    val favouritesCount: Int,
    val repliesCount: Int,
    val url: String,
    val inReplyToId: String,
    val inReplyToAccountId: String,
    val reblog: Status?,
    val poll: Poll?,
    val card: PreviewCard?,
    val language: String,
    val text: String,
    val editedAt: LocalDateTime?,
    val editedAtShort: ShortDateUnit?,
    val editedAtPretty: String?,
    val favourited: Boolean,
    val reblogged: Boolean,
    val muted: Boolean,
    val bookmarked: Boolean,
    val pinned: Boolean,
    val filtered: List<FilterResult>,
    val quote: StatusQuote? = null,
    val quoteApproval: QuoteApproval? = null,
    val quotesCount: Int = 0,
)

data class QuoteApproval(
    val automatic: List<String> = emptyList(),
    val manual: List<String> = emptyList(),
    val currentUser: String = "unknown",
)

data class StatusQuote(
    val state: QuoteState,
    val quotedStatus: Status? = null,
    val quotedStatusId: String? = null,
) {
    val openableId: String?
        get() = (quotedStatus?.id ?: quotedStatusId)?.takeIf {
            state == QuoteState.ACCEPTED && quotedStatus?.filtered.isNullOrEmpty() && it.isNotBlank()
        }

    fun forContext(context: FilterContext, now: Instant = Clock.System.now()): StatusQuote {
        val post = quotedStatus ?: return this
        val matches = post.filtered.filter { result ->
            val contexts = result.filter.context
            val applies = contexts.isEmpty() || FilterContext.UNKNOWN in contexts ||
                context == FilterContext.UNKNOWN || context in contexts
            applies && result.filter.expiresAt?.let { it > now } != false
        }
        return if (matches.size == post.filtered.size) this else copy(quotedStatus = post.copy(filtered = matches))
    }
}

enum class QuoteState {
    PENDING,
    ACCEPTED,
    REJECTED,
    REVOKED,
    DELETED,
    UNAUTHORIZED,
    BLOCKED_ACCOUNT,
    BLOCKED_DOMAIN,
    MUTED_ACCOUNT,
}

data class StatusMention(
    val id: String,
    val username: String,
    val url: String,
    val acct: String,
)

data class StatusTag(
    val name: String,
    val url: String,
)

data class ScheduledStatus(
    val id: String,
    val scheduledAt: LocalDateTime,
    val params: ScheduledStatusParams,
    val mediaAttachments: List<MediaAttachment> = emptyList(),
)

data class ScheduledStatusPoll(
    val multiple: Boolean,
    val hideTotals: Boolean,
    val expiresIn: Long = 0L,
    val options: List<String>,
)

data class ScheduledStatusParams(
    val text: String,
    val poll: ScheduledStatusPoll? = null,
    val mediaIds: List<String> = emptyList(),
    val sensitive: Boolean = false,
    val spoilerText: String = "",
    val visibility: StatusVisibility = StatusVisibility.UNKNOWN,
    val inReplyToId: String = "",
    val language: String = "",
    val idempotency: String = "",
    val quotedStatusId: String? = null,
    val quoteApprovalPolicy: String? = null,
)

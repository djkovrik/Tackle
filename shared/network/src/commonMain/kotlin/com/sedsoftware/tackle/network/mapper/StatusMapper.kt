package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.StatusTag
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.StatusMentionResponse
import com.sedsoftware.tackle.network.response.StatusQuoteResponse
import com.sedsoftware.tackle.network.response.StatusResponse
import com.sedsoftware.tackle.network.response.StatusTagResponse
import com.sedsoftware.tackle.utils.DateTimeUtils
import com.sedsoftware.tackle.utils.StringUtils
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal object StatusMapper {

    fun map(from: StatusResponse): Status = mapWithClock(from, Clock.System)

    fun mapWithClock(from: StatusResponse, clock: Clock): Status {
        val now = clock.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return mapStatus(from, now, includeQuotedStatus = true)
    }

    private fun mapStatus(from: StatusResponse, now: LocalDateTime, includeQuotedStatus: Boolean): Status {
        val statusEmojis: List<CustomEmoji> = CustomEmojiMapper.map(from.emojis)
        val content = if (from.quote == null) from.content else removeInlineQuote(from.content)
        val statusPlainText: String = StringUtils.decodeHtml(content, from.mentions.associate { it.url to it.acct })
        return Status(
            id = from.id,
            uri = from.uri,
            createdAt = from.createdAt.toLocalDateTimeCustom(),
            createdAtShort = DateTimeUtils.getDateShortLabel(from.createdAt.toLocalDateTimeCustom(), now),
            createdAtPretty = DateTimeUtils.prettify(from.createdAt.toLocalDateTimeCustom()),
            account = AccountMapper.map(from.account),
            content = content,
            contentAsPlainText = statusPlainText,
            visibility = StatusVisibility.entries.firstOrNull { it.name.lowercase() == from.visibility } ?: StatusVisibility.UNKNOWN,
            sensitive = from.sensitive,
            spoilerText = from.spoilerText,
            mediaAttachments = from.mediaAttachments.map(MediaAttachmentMapper::map),
            application = from.application?.let { ApplicationMapper.map(it) },
            mentions = from.mentions.map(::mapMention),
            tags = from.tags.map(::mapTag),
            emojis = statusEmojis,
            reblogsCount = from.reblogsCount,
            favouritesCount = from.favouritesCount,
            repliesCount = from.repliesCount,
            url = from.url,
            inReplyToId = from.inReplyToId,
            inReplyToAccountId = from.inReplyToAccountId,
            reblog = from.reblog?.let { mapStatus(it, now, includeQuotedStatus) },
            poll = from.poll?.let { PollMapper.map(it) },
            card = from.card?.let { PreviewCardMapper.map(it) },
            language = from.language,
            text = from.text,
            editedAt = from.editedAt?.toLocalDateTimeCustom(),
            editedAtShort = from.editedAt?.toLocalDateTimeCustom()?.let { DateTimeUtils.getDateShortLabel(it, now) },
            editedAtPretty = from.editedAt?.toLocalDateTimeCustom()?.let { DateTimeUtils.prettify(it) },
            favourited = from.favourited,
            reblogged = from.reblogged,
            muted = from.muted,
            bookmarked = from.bookmarked,
            pinned = from.pinned,
            filtered = from.filtered.map(FilterResultMapper::map),
            quote = from.quote?.let { mapQuote(it, now, includeQuotedStatus) },
            quoteApproval = from.quoteApproval?.let { QuoteApproval(it.automatic, it.manual, it.currentUser) },
            quotesCount = from.quotesCount,
        )
    }

    private fun mapQuote(from: StatusQuoteResponse, now: LocalDateTime, includeQuotedStatus: Boolean): StatusQuote {
        val state = QuoteState.entries.firstOrNull { it.name.lowercase() == from.state } ?: QuoteState.UNAUTHORIZED
        // Blocked and muted quotes can carry a full post even though it must stay hidden.
        if (state != QuoteState.ACCEPTED) return StatusQuote(state)

        val quoted = from.quotedStatus
        return StatusQuote(
            state = state,
            quotedStatus = quoted?.takeIf { includeQuotedStatus }?.let { mapStatus(it, now, includeQuotedStatus = false) },
            quotedStatusId = (quoted?.id ?: from.quotedStatusId)?.takeIf { it.isNotBlank() },
        )
    }

    // Mastodon prepends an HTML fallback link for clients without quote support.
    fun removeInlineQuote(content: String): String = content.replace(inlineQuote, "")

    private val inlineQuote = Regex(
        """<(\w+)[^<>]*?\sclass\s*=\s*["'](?:[^"'<>]*\s)?quote-inline(?:\s[^"'<>]*)?["'][^>]*>[\s\S]*?</\1>""",
        RegexOption.IGNORE_CASE,
    )

    private fun mapMention(from: StatusMentionResponse): StatusMention =
        StatusMention(
            id = from.id,
            username = from.username,
            url = from.url,
            acct = from.acct,
        )

    private fun mapTag(from: StatusTagResponse): StatusTag =
        StatusTag(
            name = from.name,
            url = from.url,
        )
}

package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.ScheduledStatusPoll
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.ScheduledStatusParamsResponse
import com.sedsoftware.tackle.network.response.ScheduledStatusResponse
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.contentOrNull

internal object ScheduledStatusMapper {

    fun map(from: ScheduledStatusResponse): ScheduledStatus {
        val instant = runCatching { Instant.parse(from.scheduledAt) }.getOrNull()
        return ScheduledStatus(
            id = from.id,
            scheduledAt = instant?.toLocalDateTime(TimeZone.currentSystemDefault()) ?: from.scheduledAt.toLocalDateTimeCustom(),
            scheduledInstant = instant,
            params = mapParams(from.params),
            mediaAttachments = from.mediaAttachments.map { MediaAttachmentMapper.map(it) },
        )
    }

    private fun mapParams(from: ScheduledStatusParamsResponse): ScheduledStatusParams =
        ScheduledStatusParams(
            text = from.text,
            poll = from.poll?.let { ScheduledStatusPoll(it.multiple, it.hideTotals, it.expiresIn, it.options) },
            mediaIds = from.mediaIds,
            sensitive = from.sensitive,
            spoilerText = from.spoilerText,
            visibility = StatusVisibility.entries.firstOrNull { it.name.lowercase() == from.visibility } ?: StatusVisibility.UNKNOWN,
            inReplyToId = from.inReplyToId?.contentOrNull.orEmpty(),
            language = from.language,
            idempotency = from.idempotency,
            quotedStatusId = from.quotedStatusId?.contentOrNull,
            quoteApprovalPolicy = from.quoteApprovalPolicy,
        )
}

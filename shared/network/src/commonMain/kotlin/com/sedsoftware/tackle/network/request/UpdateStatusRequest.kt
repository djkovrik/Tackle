package com.sedsoftware.tackle.network.request

import com.sedsoftware.tackle.domain.model.StatusUpdate
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class UpdateStatusRequest(
    @SerialName("status") val status: String,
    @SerialName("spoiler_text") val spoilerText: String,
    @SerialName("sensitive") val sensitive: Boolean,
    @SerialName("media_ids") val mediaIds: List<String>? = null,
    @SerialName("poll") val poll: CreateStatusRequestPoll? = null,
    @SerialName("language") val language: String? = null,
    @SerialName("quote_approval_policy") val quoteApprovalPolicy: String? = null,
)

@Serializable
internal class UpdateQuotePolicyRequest(
    @SerialName("quote_approval_policy") val quoteApprovalPolicy: String,
)

internal fun StatusUpdate.toRequest(now: Instant = Clock.System.now()): UpdateStatusRequest =
    UpdateStatusRequest(
        status = text,
        spoilerText = spoilerText,
        sensitive = sensitive,
        language = language.takeIf { it.isNotBlank() },
        quoteApprovalPolicy = quoteApprovalPolicy,
        mediaIds = mediaIds.takeIf { it.isNotEmpty() },
        // Mastodon removes an omitted poll and resets votes if options or multiple change.
        poll = poll?.let {
            val deadline = it.expiresAtEpochMillis?.let(Instant::fromEpochMilliseconds)
                ?: it.expiresAt.toInstant(TimeZone.currentSystemDefault())
            CreateStatusRequestPoll(
                options = it.options.map { option -> option.title },
                expiresIn = (deadline - now).inWholeSeconds.coerceAtLeast(0L),
                multiple = it.multiple,
                hideTotals = it.hideTotals,
            )
        },
    )

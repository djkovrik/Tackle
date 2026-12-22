package com.sedsoftware.tackle.network.request

import com.sedsoftware.tackle.domain.model.NewStatusBundle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class CreateStatusRequest(
    @SerialName("status") val status: String,
    @SerialName("media_ids") val mediaIds: List<String>?,
    @SerialName("poll") val poll: CreateStatusRequestPoll? = null,
    @SerialName("in_reply_to_id") val inReplyToId: String?,
    @SerialName("sensitive") val sensitive: Boolean?,
    @SerialName("spoiler_text") val spoilerText: String? = null,
    @SerialName("visibility") val visibility: String?,
    @SerialName("language") val language: String?,
    @SerialName("scheduled_at") val scheduledAt: String?,
    @SerialName("quoted_status_id") val quotedStatusId: String? = null,
    @SerialName("quote_approval_policy") val quoteApprovalPolicy: String? = null,
)

@Serializable
internal class CreateStatusRequestPoll(
    @SerialName("options") val options: List<String>,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("multiple") val multiple: Boolean,
    @SerialName("hide_totals") val hideTotals: Boolean,
)

internal fun NewStatusBundle.toRequest(scheduledAt: String? = null): CreateStatusRequest =
    CreateStatusRequest(
        status = status,
        mediaIds = mediaIds.takeIf { it.isNotEmpty() },
        poll = pollOptions.takeIf { it.isNotEmpty() }?.let { options ->
            CreateStatusRequestPoll(
                options = options,
                expiresIn = pollExpiresIn,
                multiple = pollAllowMultiple,
                hideTotals = pollHideTotals,
            )
        },
        inReplyToId = inReplyToId.takeIf { it.isNotBlank() },
        quotedStatusId = quotedStatusId,
        quoteApprovalPolicy = quoteApprovalPolicy,
        sensitive = sensitive,
        spoilerText = spoilerText.takeIf { it.isNotEmpty() },
        visibility = visibility.name.lowercase(),
        language = language,
        scheduledAt = scheduledAt,
    )

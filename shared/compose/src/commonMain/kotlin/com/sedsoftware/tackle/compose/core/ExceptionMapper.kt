package com.sedsoftware.tackle.compose.core

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.domain.TackleException
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_error_attachment_type
import tackle.shared.compose.generated.resources.common_error_attachments_limit
import tackle.shared.compose.generated.resources.common_error_file_not_available
import tackle.shared.compose.generated.resources.common_error_file_size_limit
import tackle.shared.compose.generated.resources.common_error_file_type_unknown
import tackle.shared.compose.generated.resources.common_error_no_internet
import tackle.shared.compose.generated.resources.common_error_post_unconfirmed
import tackle.shared.compose.generated.resources.common_error_rate_limit
import tackle.shared.compose.generated.resources.common_error_rate_limit_seconds
import tackle.shared.compose.generated.resources.common_error_schedule_date
import tackle.shared.compose.generated.resources.common_error_serialization
import tackle.shared.compose.generated.resources.common_error_server
import tackle.shared.compose.generated.resources.common_error_server_unavailable
import tackle.shared.compose.generated.resources.common_error_unknown
import tackle.shared.compose.generated.resources.profile_revocation_failed

internal suspend fun ResourceEnvironment.exceptionToString(e: TackleException): String = when (e) {
    is TackleException.NetworkException -> getString(this, Res.string.common_error_no_internet)
    is TackleException.PostSubmissionUnconfirmed -> getString(this, Res.string.common_error_post_unconfirmed)
    is TackleException.RemoteServerException -> e.serverNotice()?.let { notice ->
        if (notice.value == null) getString(this, notice.resource) else getString(this, notice.resource, notice.value)
    } ?: "${getString(this, Res.string.common_error_server)}: ${e.code}"
    is TackleException.SerializationException -> getString(this, Res.string.common_error_serialization)
    is TackleException.FileSizeExceeded -> getString(this, Res.string.common_error_file_size_limit)
    is TackleException.FileTypeNotSupported -> getString(this, Res.string.common_error_file_type_unknown)
    is TackleException.FileNotAvailable -> getString(this, Res.string.common_error_file_not_available)
    is TackleException.AttachmentsLimitExceeded -> "${getString(this, Res.string.common_error_attachments_limit)}: ${e.limit}"
    is TackleException.ScheduleDateTooShort -> getString(this, Res.string.common_error_schedule_date)
    is TackleException.AttachmentDifferentType -> getString(this, Res.string.common_error_attachment_type)
    is TackleException.DownloadableFileEmpty -> getString(this, Res.string.common_error_attachment_type)
    is TackleException.Unknown -> getString(this, Res.string.common_error_unknown)
    is TackleException.MissedRegistrationData -> ""
    is TackleException.TokenRevocationFailed -> getString(this, Res.string.profile_revocation_failed)
}

@Composable
internal fun feedErrorMessage(error: TackleException.RemoteServerException?, fallback: StringResource): String {
    val notice = error?.serverNotice() ?: return stringResource(fallback)
    return if (notice.value == null) stringResource(notice.resource) else stringResource(notice.resource, notice.value)
}

private data class ServerNotice(val resource: StringResource, val value: Int? = null)

private fun TackleException.RemoteServerException.serverNotice(): ServerNotice? = when (val status = code) {
    TOO_MANY_REQUESTS -> {
        val seconds = retryAfter?.trim()?.takeIf { it.all { digit -> digit in '0'..'9' } }?.toIntOrNull()
        if (seconds != null && seconds > 0) ServerNotice(Res.string.common_error_rate_limit_seconds, seconds)
        else ServerNotice(Res.string.common_error_rate_limit)
    }
    in SERVER_ERRORS -> ServerNotice(Res.string.common_error_server_unavailable, status)
    else -> null
}

private const val TOO_MANY_REQUESTS = 429
private val SERVER_ERRORS = 500..599

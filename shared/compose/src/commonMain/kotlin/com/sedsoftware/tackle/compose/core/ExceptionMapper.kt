package com.sedsoftware.tackle.compose.core

import com.sedsoftware.tackle.domain.TackleException
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_error_attachment_type
import tackle.shared.compose.generated.resources.common_error_attachments_limit
import tackle.shared.compose.generated.resources.common_error_file_not_available
import tackle.shared.compose.generated.resources.common_error_file_size_limit
import tackle.shared.compose.generated.resources.common_error_file_type_unknown
import tackle.shared.compose.generated.resources.common_error_no_internet
import tackle.shared.compose.generated.resources.common_error_schedule_date
import tackle.shared.compose.generated.resources.common_error_serialization
import tackle.shared.compose.generated.resources.common_error_server
import tackle.shared.compose.generated.resources.common_error_unknown
import tackle.shared.compose.generated.resources.profile_revocation_failed

internal suspend fun ResourceEnvironment.exceptionToString(e: TackleException): String = when (e) {
    is TackleException.NetworkException -> getString(this, Res.string.common_error_no_internet)
    is TackleException.RemoteServerException -> "${getString(this, Res.string.common_error_server)}: ${e.code}"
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

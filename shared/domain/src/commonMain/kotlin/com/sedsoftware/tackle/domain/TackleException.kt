package com.sedsoftware.tackle.domain

sealed class TackleException(
    override val message: String? = null,
    override val cause: Throwable? = null,
    val action: Action = Action.NONE,
) : Exception(message, cause) {

    data object MissedRegistrationData : TackleException()

    class NetworkException(
        cause: Throwable,
    ) : TackleException(
        cause = cause,
        action = Action.SHOW_MESSAGE,
    )

    /** The server may have saved the post before the connection failed. */
    class PostSubmissionUnconfirmed(cause: Throwable) : TackleException(
        cause = cause,
        action = Action.SHOW_MESSAGE,
    )

    class RemoteServerException(
        val description: String?,
        val code: Int?,
        message: String?,
        /** Retry-After on HTTP 429, in seconds or as an HTTP date. */
        val retryAfter: String? = null,
        /** X-RateLimit-Reset on HTTP 429, as supplied by the instance. */
        val rateLimitReset: String? = null,
    ) : TackleException(
        message = message,
        action = if (code == HTTP_CODE_UNAUTHORIZED) {
            Action.LOGOUT
        } else {
            Action.SHOW_MESSAGE
        },
    )

    class SerializationException(
        cause: Throwable,
    ) : TackleException(
        cause = cause,
        action = Action.SHOW_MESSAGE,
    )

    data object TokenRevocationFailed : TackleException(action = Action.SHOW_MESSAGE)

    data object FileSizeExceeded : TackleException(action = Action.SHOW_MESSAGE)

    data object FileTypeNotSupported : TackleException(action = Action.SHOW_MESSAGE)

    data object FileNotAvailable : TackleException(action = Action.SHOW_MESSAGE)

    class AttachmentsLimitExceeded(val limit: Int) : TackleException(action = Action.SHOW_MESSAGE)

    data object ScheduleDateTooShort : TackleException(action = Action.SHOW_MESSAGE)

    data object AttachmentDifferentType : TackleException(action = Action.SHOW_MESSAGE)

    data object DownloadableFileEmpty : TackleException(action = Action.SHOW_MESSAGE)

    class Unknown(
        cause: Throwable,
    ) : TackleException(
        cause = cause,
        action = Action.SHOW_MESSAGE,
    )

    enum class Action {
        SHOW_MESSAGE,
        LOGOUT,
        NONE;
    }

    private companion object {
        const val HTTP_CODE_UNAUTHORIZED = 401
    }
}

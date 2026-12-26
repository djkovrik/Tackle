package com.sedsoftware.tackle.root.gateway.editor

import kotlinx.coroutines.withContext
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.editor.EditorComponentGateways

internal class EditorTabComponentApi(
    private val unauthorizedApi: UnauthorizedApi,
    private val authorizedApi: AuthorizedApi,
    private val session: EditorTabComponentSettings,
) : EditorComponentGateways.Api {

    override suspend fun getServerEmojis(): List<CustomEmoji> = suggestionRequest { unauthorizedApi.getServerEmojis() }

    override suspend fun sendFile(
        file: PlatformFileWrapper,
        onUpload: (Float) -> Unit,
        thumbnail: PlatformFileWrapper?,
        description: String?,
        focus: String?,
        onAccepted: (String) -> Unit,
    ): MediaAttachment = mediaRequest {
        authorizedApi.sendFile(file, onUpload, thumbnail, description, focus, onAccepted)
    }

    override suspend fun deleteFile(id: String) = mediaRequest { authorizedApi.deleteFile(id) }

    override suspend fun search(bundle: SearchRequestBundle): Search = suggestionRequest { authorizedApi.search(bundle) }

    private suspend fun <T> suggestionRequest(block: suspend () -> T): T =
        withContext(session.request("suggestions")) {
            check(session.isCurrentSession())
            val result = block()
            check(session.isCurrentSession())
            result
        }

    override suspend fun sendStatus(bundle: NewStatusBundle): Status =
        withContext(session.request(bundle.idempotencyKey)) {
            check(session.isCurrentSession())
            authorizedApi.sendStatus(bundle)
        }

    override suspend fun sendStatusScheduled(bundle: NewStatusBundle): ScheduledStatus =
        withContext(session.request(bundle.idempotencyKey)) {
            check(session.isCurrentSession())
            authorizedApi.sendStatusScheduled(bundle)
        }

    override suspend fun updateFile(id: String, description: String?, focus: String?): MediaAttachment =
        mediaRequest { authorizedApi.updateFile(id, null, description, focus) }

    override suspend fun getFile(id: String): MediaAttachment = mediaRequest { authorizedApi.getFile(id) }

    private suspend fun <T> mediaRequest(block: suspend () -> T): T =
        withContext(session.request("media")) {
            check(session.isCurrentSession())
            block()
        }
}

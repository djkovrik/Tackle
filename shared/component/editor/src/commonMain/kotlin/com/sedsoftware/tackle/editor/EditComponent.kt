package com.sedsoftware.tackle.editor

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate

interface EditComponent {
    val model: Value<Model>
    fun onTextChanged(text: String)
    fun onSpoilerChanged(text: String)
    fun onSensitiveChanged(sensitive: Boolean)
    fun onSave()
    fun onRetry()
    fun onBack()

    data class Model(
        val text: String = "",
        val spoilerText: String = "",
        val sensitive: Boolean = false,
        val media: List<MediaAttachment> = emptyList(),
        val pollOptions: List<String> = emptyList(),
        val loading: Boolean = true,
        val loadFailed: Boolean = false,
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
        val canSave: Boolean = false,
        val pollLocked: Boolean = false,
    )
}

interface EditGateway {
    val ownId: String
    suspend fun minPollSeconds(): Long
    suspend fun getStatus(id: String): Status
    suspend fun getStatusSource(id: String): StatusSource
    suspend fun updateStatus(id: String, edit: StatusUpdate): Status
}

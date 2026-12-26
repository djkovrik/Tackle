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
    fun onDiscard()
    fun onKeepEditing()
    fun onSourceChanged(status: Status?) = Unit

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
        val unavailable: Boolean = false,
        val dirty: Boolean = false,
        val discardRequest: Any? = null,
        val remaining: Int? = null,
        val limit: Int = -1,
    ) {
        val confirmingDiscard: Boolean get() = discardRequest != null
    }
}

interface EditGateway {
    val ownId: String
    val sessionValid: Boolean get() = ownId.isNotBlank()
    fun invalidateSource() = Unit
    data class Limits(val maxCharacters: Int, val reservedPerUrl: Int = 0, val minPollSeconds: Long = 0L)
    suspend fun limits(): Limits
    suspend fun getStatus(id: String): Status
    suspend fun getStatusSource(id: String): StatusSource
    suspend fun updateStatus(id: String, edit: StatusUpdate): Status
}

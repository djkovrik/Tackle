package com.sedsoftware.tackle.thread

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.main.StatusComponent

interface ThreadGateway {
    suspend fun getStatus(id: String): Status
    suspend fun getStatusContext(id: String): StatusContext
}

@OptIn(ExperimentalDecomposeApi::class)
interface ThreadComponent {
    val model: Value<Model>
    val items: LazyChildItems<Status, StatusComponent>
    fun showReply(reply: Status): Boolean
    fun refreshAfterSafetyChange()
    fun removeStatus(statusId: String)
    fun updateStatus(status: Status)
    fun onBack()
    fun onRetry()

    data class Model(
        val statusId: String,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val unavailable: Boolean = false,
        val focusIndex: Int = 0,
        val lastDeletedId: String? = null,
    )
}

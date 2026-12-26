package com.sedsoftware.tackle.instance

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument

interface InstanceComponent {
    val model: Value<Model>

    fun ifCurrent(snapshot: Model, action: () -> Unit) {
        if (model.value === snapshot) action()
    }

    fun onBackClick()
    fun refresh()
    fun onRetryClick(section: Section)
    fun onReadClick(id: String)
    fun onReactionClick(id: String, name: String)
    fun onRetryWriteClick()

    enum class Section(val document: InstanceDocument? = null) {
        INFO,
        EXTENDED_DESCRIPTION(InstanceDocument.EXTENDED_DESCRIPTION),
        PRIVACY_POLICY(InstanceDocument.PRIVACY_POLICY),
        TERMS_OF_SERVICE(InstanceDocument.TERMS_OF_SERVICE),
        ANNOUNCEMENTS,
    }

    enum class Failure { UNAUTHORIZED, RATE_LIMITED, TEMPORARY }

    data class Model(
        val info: Instance = Instance(),
        val documents: Map<InstanceDocument, String> = emptyMap(),
        val announcements: List<Announcement> = emptyList(),
        val loading: Set<Section> = emptySet(),
        val errors: Map<Section, Failure> = emptyMap(),
        val busyId: String? = null,
        val failedId: String? = null,
        // Distinguish equal snapshots after a fast reload so captured controls expire.
        val revision: Long = 0L,
    )
}

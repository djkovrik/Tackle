package com.sedsoftware.tackle.profile.safety

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext

interface FiltersComponent {
    val model: Value<Model>

    fun canNavigate(): Boolean
    fun onReload()
    fun onOpen(id: String)
    fun onEdit(draft: Draft)
    fun onSave()
    fun onDelete()
    fun onRemoveKeyword(id: String)
    fun onRemovePost(id: String)
    fun onBack()
    fun onDiscard(discard: Boolean)

    data class Model(
        val filters: List<Filter> = emptyList(),
        val selectedId: String? = null,
        val draft: Draft? = null,
        val supportsBlur: Boolean = false,
        val busy: Boolean = false,
        val failed: Boolean = false,
        val confirmDiscard: Boolean = false,
        val failedOpenId: String? = null,
        val expiredSession: Boolean = false,
        // Identical consecutive failures still need distinct retry callbacks and focus.
        val requestNumber: Long = 0,
    ) {
        val selected: Filter? get() = filters.firstOrNull { it.id == selectedId }
        val atRoot: Boolean get() = selectedId == null && draft == null

        val canSave: Boolean
            get() = !busy && when (val input = draft) {
                is Draft.Group -> input.valid(supportsBlur) && input != selected?.let { Draft.Group(it) }
                is Draft.Keyword -> input.text.isNotBlank() && selected?.keywords?.none {
                    it.keyword.equals(input.text.trim(), ignoreCase = true) && it.id != input.id
                } == true
                is Draft.Post -> input.valid && selected?.statuses?.none { it.statusId == input.statusId.trim() } == true
                null -> false
            }
    }

    sealed interface Draft {
        data class Group(
            val title: String = "",
            val contexts: List<FilterContext> = listOf(FilterContext.HOME),
            val action: FilterAction = FilterAction.WARN,
            val expiry: Expiry = Expiry.NEVER,
        ) : Draft {
            constructor(filter: Filter) : this(
                filter.title, filter.context, filter.filterAction,
                if (filter.expiresAt == null) Expiry.NEVER else Expiry.KEEP,
            )

            fun valid(supportsBlur: Boolean): Boolean {
                val supported = action != FilterAction.UNKNOWN && (action != FilterAction.BLUR || supportsBlur)
                return title.isNotBlank() && contexts.isNotEmpty() && FilterContext.UNKNOWN !in contexts && supported
            }

            fun update() = FilterUpdate(title.trim(), contexts, action, expiry.seconds)
        }

        data class Keyword(val id: String? = null, val text: String = "", val wholeWord: Boolean = true) : Draft {
            constructor(keyword: FilterKeyword) : this(keyword.id, keyword.keyword, keyword.wholeWord)
        }

        data class Post(val statusId: String = "") : Draft {
            val valid: Boolean
                get() {
                    val id = statusId.trim()
                    return id.isNotEmpty() && id.first() in '1'..'9' && id.all { it in '0'..'9' } && id.toLongOrNull() != null
                }
        }
    }

    enum class Expiry(val seconds: Int?) {
        KEEP(null), NEVER(0), HOUR(3600), DAY(86400), WEEK(604800)
    }
}

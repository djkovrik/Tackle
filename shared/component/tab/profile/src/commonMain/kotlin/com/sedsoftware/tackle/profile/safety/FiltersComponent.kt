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

    enum class RuleError { EMPTY_KEYWORD, EMPTY_POST, URL, FORMAT, OVERFLOW, DUPLICATE }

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
        val editorId: Long = 0,
        val needsCheck: Boolean = false,
        val savedRuleId: String? = null,
        val writing: Boolean = false,
    ) {
        val selected: Filter? get() = filters.firstOrNull { it.id == selectedId }
        val atRoot: Boolean get() = selectedId == null && draft == null

        private val original: Draft?
            get() = when (val input = draft) {
                is Draft.Group -> selected?.let { Draft.Group(it) } ?: Draft.Group()
                is Draft.Keyword -> if (input.id == null) Draft.Keyword() else {
                    selected?.keywords?.singleOrNull { it.id == input.id }?.let { Draft.Keyword(it) }
                }
                is Draft.Post -> Draft.Post()
                null -> null
            }

        val dirty: Boolean get() = draft != original

        val ruleError: RuleError?
            get() = when (val input = draft) {
                is Draft.Keyword -> when {
                    input.text.isBlank() -> RuleError.EMPTY_KEYWORD
                    selected?.keywords?.any {
                        it.keyword.trim().equals(input.text.trim(), ignoreCase = true) && it.id != input.id
                    } == true -> RuleError.DUPLICATE
                    else -> null
                }
                is Draft.Post -> input.error ?: RuleError.DUPLICATE.takeIf {
                    selected?.statuses?.any { it.statusId == input.statusId.trim() } == true
                }
                else -> null
            }

        val canSave: Boolean
            get() = !busy && !confirmDiscard && !expiredSession && (needsCheck || validChange())

        private fun validChange(): Boolean = when (val input = draft) {
            is Draft.Group -> {
                val source = selected?.let { Draft.Group(it) } ?: Draft.Group()
                val changed = input.title.trim() != source.title.trim() || input.action != source.action ||
                    input.expiry != source.expiry || input.contexts.toSet() != source.contexts.toSet()
                changed && input.valid(supportsBlur) && (input.expiry != Expiry.KEEP || selected?.expiresAt != null)
            }
            is Draft.Keyword -> {
                val source = original as? Draft.Keyword
                selected != null && ruleError == null && source != null &&
                    input.copy(text = input.text.trim()) != source.copy(text = source.text.trim())
            }
            is Draft.Post -> selected != null && ruleError == null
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
            val valid: Boolean get() = error == null

            val error: RuleError?
                get() {
                    val id = statusId.trim()
                    return when {
                        id.isEmpty() -> RuleError.EMPTY_POST
                        '/' in id -> RuleError.URL
                        id.first() == '0' || id.any { it !in '0'..'9' } -> RuleError.FORMAT
                        id.toLongOrNull() == null -> RuleError.OVERFLOW
                        else -> null
                    }
                }
        }
    }

    enum class Expiry(val seconds: Int?) {
        KEEP(null), NEVER(0), HOUR(3600), DAY(86400), WEEK(604800)
    }
}

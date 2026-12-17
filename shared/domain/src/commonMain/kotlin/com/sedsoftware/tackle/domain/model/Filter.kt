package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.Timeline
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

data class FilterResult(
    val filter: Filter,
    val keywordMatches: List<String>,
    val statusMatches: List<String>,
)

data class Filter(
    val id: String,
    val title: String,
    val context: List<FilterContext>,
    val expiresAt: Instant?,
    val filterAction: FilterAction,
    val keywords: List<FilterKeyword>,
    val statuses: List<FilterStatus>,
)

data class FilterKeyword(
    val id: String,
    val keyword: String,
    val wholeWord: Boolean,
)

data class FilterStatus(
    val id: String,
    val statusId: String,
)

val Timeline.filterContext: FilterContext
    get() = when (this) {
        is Timeline.Account -> FilterContext.ACCOUNT
        is Timeline.Home, is Timeline.List, Timeline.Favourites, Timeline.Bookmarks -> FilterContext.HOME
        is Timeline.Public, is Timeline.HashTag -> FilterContext.PUBLIC
    }

// Servers can put the match on either the boost or the original. Evaluate both before unwrapping.
fun Status.activeFilters(context: FilterContext, now: Instant = Clock.System.now()): List<FilterResult> {
    val matches = filtered.filter { result ->
        val contexts = result.filter.context
        val applies = contexts.isEmpty() || FilterContext.UNKNOWN in contexts ||
            context == FilterContext.UNKNOWN || context in contexts
        applies && result.filter.expiresAt?.let { it > now } != false
    }
    return if (reblog == null) matches else matches + reblog.activeFilters(context, now)
}

fun Status.isHiddenIn(context: FilterContext): Boolean =
    activeFilters(context).any { it.filter.filterAction == FilterAction.HIDE }

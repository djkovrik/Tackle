package com.sedsoftware.tackle.search

import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle

fun interface SearchApi {
    suspend fun search(bundle: SearchRequestBundle): Search
}

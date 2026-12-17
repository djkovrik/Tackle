package com.sedsoftware.tackle.search

enum class SearchType(val parameter: String?) {
    ALL(null),
    ACCOUNTS("accounts"),
    STATUSES("statuses"),
    HASHTAGS("hashtags"),
}

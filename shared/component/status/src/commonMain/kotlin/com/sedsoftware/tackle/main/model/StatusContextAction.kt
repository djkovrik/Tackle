package com.sedsoftware.tackle.main.model

enum class StatusContextAction {
    QUOTE,
    REQUEST_QUOTE,
    QUOTES,
    FAVOURITED_BY,
    REBLOGGED_BY,
    TRANSLATE,
    SHOW_ORIGINAL,
    EDIT,
    DELETE,
    PIN,
    UNPIN,
    BOOKMARK,
    UNBOOKMARK,
    MUTE,
    UNMUTE,
    REPORT,
}

private val authorActions = listOf(StatusContextAction.EDIT, StatusContextAction.PIN, StatusContextAction.UNPIN)
private val translations = listOf(StatusContextAction.TRANSLATE, StatusContextAction.SHOW_ORIGINAL)
private val quotes = listOf(StatusContextAction.QUOTE, StatusContextAction.REQUEST_QUOTE)
private val savedActions = listOf(StatusContextAction.BOOKMARK, StatusContextAction.UNBOOKMARK)
private val lists = listOf(StatusContextAction.QUOTES, StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY)
private val controls = listOf(StatusContextAction.MUTE, StatusContextAction.UNMUTE, StatusContextAction.DELETE, StatusContextAction.REPORT)

fun List<StatusContextAction>.menuGroups(isOwn: Boolean): List<List<StatusContextAction>> {
    val first = if (isOwn) authorActions + savedActions + translations else translations + quotes + savedActions
    val middle = if (isOwn) quotes + lists else lists
    return listOf(first, middle, controls).map { group -> group.filter { it in this } }.filter { it.isNotEmpty() }
}

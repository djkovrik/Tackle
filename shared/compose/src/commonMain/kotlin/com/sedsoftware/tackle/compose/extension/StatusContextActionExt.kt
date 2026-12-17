package com.sedsoftware.tackle.compose.extension

import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.StringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.quote_create
import tackle.shared.compose.generated.resources.quote_request
import tackle.shared.compose.generated.resources.quotes_title
import tackle.shared.compose.generated.resources.reactions_favourites
import tackle.shared.compose.generated.resources.reactions_boosts
import tackle.shared.compose.generated.resources.status_menu_bookmark
import tackle.shared.compose.generated.resources.status_menu_delete
import tackle.shared.compose.generated.resources.status_menu_edit
import tackle.shared.compose.generated.resources.status_menu_mute
import tackle.shared.compose.generated.resources.status_menu_pin
import tackle.shared.compose.generated.resources.status_menu_report
import tackle.shared.compose.generated.resources.status_menu_show_original
import tackle.shared.compose.generated.resources.status_menu_translate
import tackle.shared.compose.generated.resources.status_menu_unbookmark
import tackle.shared.compose.generated.resources.status_menu_unmute
import tackle.shared.compose.generated.resources.status_menu_unpin

internal fun StatusContextAction.getTitle(): StringResource = when (this) {
    StatusContextAction.QUOTE -> Res.string.quote_create
    StatusContextAction.REQUEST_QUOTE -> Res.string.quote_request
    StatusContextAction.QUOTES -> Res.string.quotes_title
    StatusContextAction.TRANSLATE -> Res.string.status_menu_translate
    StatusContextAction.SHOW_ORIGINAL -> Res.string.status_menu_show_original
    StatusContextAction.EDIT -> Res.string.status_menu_edit
    StatusContextAction.FAVOURITED_BY -> Res.string.reactions_favourites
    StatusContextAction.REBLOGGED_BY -> Res.string.reactions_boosts
    StatusContextAction.DELETE -> Res.string.status_menu_delete
    StatusContextAction.PIN -> Res.string.status_menu_pin
    StatusContextAction.UNPIN -> Res.string.status_menu_unpin
    StatusContextAction.BOOKMARK -> Res.string.status_menu_bookmark
    StatusContextAction.UNBOOKMARK -> Res.string.status_menu_unbookmark
    StatusContextAction.MUTE -> Res.string.status_menu_mute
    StatusContextAction.UNMUTE -> Res.string.status_menu_unmute
    StatusContextAction.REPORT -> Res.string.status_menu_report
}

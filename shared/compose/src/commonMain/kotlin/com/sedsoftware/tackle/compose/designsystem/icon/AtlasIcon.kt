package com.sedsoftware.tackle.compose.designsystem.icon

import org.jetbrains.compose.resources.DrawableResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.a2_attachment_cancel
import tackle.shared.compose.generated.resources.a2_attachment_done
import tackle.shared.compose.generated.resources.a2_attachment_download
import tackle.shared.compose.generated.resources.a2_attachment_download_alt
import tackle.shared.compose.generated.resources.a2_auth_retry
import tackle.shared.compose.generated.resources.a2_editor_add
import tackle.shared.compose.generated.resources.a2_editor_alert
import tackle.shared.compose.generated.resources.a2_editor_attachment
import tackle.shared.compose.generated.resources.a2_editor_attachment_broken
import tackle.shared.compose.generated.resources.a2_editor_back
import tackle.shared.compose.generated.resources.a2_editor_chart
import tackle.shared.compose.generated.resources.a2_editor_delete
import tackle.shared.compose.generated.resources.a2_editor_edit
import tackle.shared.compose.generated.resources.a2_editor_emoji
import tackle.shared.compose.generated.resources.a2_editor_file_audio
import tackle.shared.compose.generated.resources.a2_editor_file_image
import tackle.shared.compose.generated.resources.a2_editor_file_unknown
import tackle.shared.compose.generated.resources.a2_editor_file_video
import tackle.shared.compose.generated.resources.a2_editor_language
import tackle.shared.compose.generated.resources.a2_editor_scheduled
import tackle.shared.compose.generated.resources.a2_editor_send
import tackle.shared.compose.generated.resources.a2_home_inbox
import tackle.shared.compose.generated.resources.a2_home_lists
import tackle.shared.compose.generated.resources.a2_list_remove
import tackle.shared.compose.generated.resources.a2_material_expand_less
import tackle.shared.compose.generated.resources.a2_material_expand_more
import tackle.shared.compose.generated.resources.a2_material_keyboard_arrow_right
import tackle.shared.compose.generated.resources.a2_material_open_in_new
import tackle.shared.compose.generated.resources.a2_material_search
import tackle.shared.compose.generated.resources.a2_scheduled_refresh
import tackle.shared.compose.generated.resources.a2_status_app_info
import tackle.shared.compose.generated.resources.a2_status_bookmark
import tackle.shared.compose.generated.resources.a2_status_bookmarked
import tackle.shared.compose.generated.resources.a2_status_favorite
import tackle.shared.compose.generated.resources.a2_status_favorite_active
import tackle.shared.compose.generated.resources.a2_status_more
import tackle.shared.compose.generated.resources.a2_status_muted
import tackle.shared.compose.generated.resources.a2_status_pinned
import tackle.shared.compose.generated.resources.a2_status_play
import tackle.shared.compose.generated.resources.a2_status_reblog
import tackle.shared.compose.generated.resources.a2_status_reblog_active
import tackle.shared.compose.generated.resources.a2_status_reply
import tackle.shared.compose.generated.resources.a2_status_share
import tackle.shared.compose.generated.resources.a2_tab_home
import tackle.shared.compose.generated.resources.a2_tab_notifications
import tackle.shared.compose.generated.resources.a2_tab_profile
import tackle.shared.compose.generated.resources.a2_tab_publications
import tackle.shared.compose.generated.resources.a2_visibility_direct
import tackle.shared.compose.generated.resources.a2_visibility_private
import tackle.shared.compose.generated.resources.a2_visibility_public
import tackle.shared.compose.generated.resources.a2_visibility_unlisted
import tackle.shared.compose.generated.resources.editor_keyboard
import tackle.shared.compose.generated.resources.post_quote

// D04.1 / D04.2. Identical SVGs share one resource. See docs/design/atlas-resources.md.
internal enum class AtlasIcon(val resource: DrawableResource) {
    ATTACHMENT_CANCEL(Res.drawable.a2_attachment_cancel),
    ATTACHMENT_DONE(Res.drawable.a2_attachment_done),
    ATTACHMENT_DOWNLOAD(Res.drawable.a2_attachment_download),
    ATTACHMENT_DOWNLOAD_ALT(Res.drawable.a2_attachment_download_alt),
    AUTH_RETRY(Res.drawable.a2_auth_retry),
    EDITOR_ADD(Res.drawable.a2_editor_add),
    EDITOR_ALERT(Res.drawable.a2_editor_alert),
    EDITOR_ATTACHMENT(Res.drawable.a2_editor_attachment),
    EDITOR_ATTACHMENT_BROKEN(Res.drawable.a2_editor_attachment_broken),
    EDITOR_BACK(Res.drawable.a2_editor_back),
    EDITOR_CHART(Res.drawable.a2_editor_chart),
    EDITOR_DELETE(Res.drawable.a2_editor_delete),
    EDITOR_EDIT(Res.drawable.a2_editor_edit),
    EDITOR_EMOJI(Res.drawable.a2_editor_emoji),
    EDITOR_FILE_AUDIO(Res.drawable.a2_editor_file_audio),
    EDITOR_FILE_IMAGE(Res.drawable.a2_editor_file_image),
    EDITOR_FILE_UNKNOWN(Res.drawable.a2_editor_file_unknown),
    EDITOR_FILE_VIDEO(Res.drawable.a2_editor_file_video),
    EDITOR_LANGUAGE(Res.drawable.a2_editor_language),
    EDITOR_SCHEDULED(Res.drawable.a2_editor_scheduled),
    EDITOR_SEND(Res.drawable.a2_editor_send),
    HOME_INBOX(Res.drawable.a2_home_inbox),
    HOME_LISTS(Res.drawable.a2_home_lists),
    MATERIAL_EXPAND_LESS(Res.drawable.a2_material_expand_less),
    MATERIAL_EXPAND_MORE(Res.drawable.a2_material_expand_more),
    MATERIAL_KEYBOARD_ARROW_RIGHT(Res.drawable.a2_material_keyboard_arrow_right),
    MATERIAL_OPEN_IN_NEW(Res.drawable.a2_material_open_in_new),
    MATERIAL_SEARCH(Res.drawable.a2_material_search),
    SCHEDULED_REFRESH(Res.drawable.a2_scheduled_refresh),
    STATUS_APP_INFO(Res.drawable.a2_status_app_info),
    STATUS_BOOKMARK(Res.drawable.a2_status_bookmark),
    STATUS_BOOKMARKED(Res.drawable.a2_status_bookmarked),
    STATUS_FAVORITE(Res.drawable.a2_status_favorite),
    STATUS_FAVORITE_ACTIVE(Res.drawable.a2_status_favorite_active),
    STATUS_MORE(Res.drawable.a2_status_more),
    STATUS_MUTED(Res.drawable.a2_status_muted),
    STATUS_PINNED(Res.drawable.a2_status_pinned),
    STATUS_PLAY(Res.drawable.a2_status_play),
    STATUS_REBLOG(Res.drawable.a2_status_reblog),
    STATUS_REBLOG_ACTIVE(Res.drawable.a2_status_reblog_active),
    STATUS_REPLY(Res.drawable.a2_status_reply),
    STATUS_SHARE(Res.drawable.a2_status_share),
    TAB_HOME(Res.drawable.a2_tab_home),
    TAB_NOTIFICATIONS(Res.drawable.a2_tab_notifications),
    TAB_PROFILE(Res.drawable.a2_tab_profile),
    TAB_PUBLICATIONS(Res.drawable.a2_tab_publications),
    VISIBILITY_DIRECT(Res.drawable.a2_visibility_direct),
    VISIBILITY_PRIVATE(Res.drawable.a2_visibility_private),
    VISIBILITY_PUBLIC(Res.drawable.a2_visibility_public),
    VISIBILITY_UNLISTED(Res.drawable.a2_visibility_unlisted),
    // D08.71, post-commands.html#quote.
    STATUS_QUOTE(Res.drawable.post_quote),
    // D08.26, list-members.html#B.
    LIST_REMOVE(Res.drawable.a2_list_remove),
    // D08.9.8, editor-emojis.html#icon-keyboard.
    EDITOR_KEYBOARD(Res.drawable.editor_keyboard),
}

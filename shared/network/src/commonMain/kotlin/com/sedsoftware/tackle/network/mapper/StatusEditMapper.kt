package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.network.response.StatusEditResponse
import com.sedsoftware.tackle.utils.DateTimeUtils
import com.sedsoftware.tackle.utils.StringUtils
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom

internal object StatusEditMapper {
    fun map(from: StatusEditResponse): StatusEdit {
        val createdAt = from.createdAt.toLocalDateTimeCustom()
        return StatusEdit(
            createdAt = createdAt,
            createdAtPretty = DateTimeUtils.prettify(createdAt),
            content = from.content,
            contentAsPlainText = StringUtils.decodeHtml(from.content),
            sensitive = from.sensitive,
            spoilerText = from.spoilerText,
            mediaAttachments = from.mediaAttachments.map(MediaAttachmentMapper::map),
            pollOptions = from.poll?.options.orEmpty().map { it.title },
            emojis = CustomEmojiMapper.map(from.emojis),
        )
    }
}

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewFilteredStatuses() = ScreenPreview {
    val source = StatusPreviewStubs.statusWithImageAttachments
    val post = source.copy(account = source.account.copy(avatar = "", avatarStatic = ""), content = "Race results from the weekend")
    val warning = Filter("1", "Race spoilers", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
    val blur = warning.copy(id = "2", title = "Finish line photos", filterAction = FilterAction.BLUR)
    Column {
        listOf(warning, blur).forEach { filter ->
            val row = post.copy(id = filter.id, filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
            StatusContent(StatusComponentPreview(status = row))
        }
    }
}

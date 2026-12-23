package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.root.ListsComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.lists_change_failed

@Composable
internal fun ListsContent(component: ListsComponent) {
    val model by component.model.subscribeAsState()
    val selected = model.selected
    val state = rememberLazyListState()
    val rows = rememberListRows()
    val back = remember { FocusRequester() }
    if (selected != null) {
        key(selected.id) { Members(component, model, selected, back) }
        return
    }
    if (model.accountHandle == null) {
        ListsCatalog(component, model, state, rows, back)
        return
    }
    PickerWindow(component, model, state, rows, back)
}

@Composable
internal fun ChangeError() {
    Text(
        stringResource(Res.string.lists_change_failed),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 8.dp),
    )
}

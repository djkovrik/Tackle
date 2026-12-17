package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.editor_close
import tackle.shared.compose.generated.resources.featured_add
import tackle.shared.compose.generated.resources.featured_change_error
import tackle.shared.compose.generated.resources.featured_follow
import tackle.shared.compose.generated.resources.featured_remove
import tackle.shared.compose.generated.resources.profile_address

internal class FeatureDraft(value: String = "", edited: Boolean = false, var submitted: Int = -1) {
    var text by mutableStateOf(value)
        private set
    var changed by mutableStateOf(edited)
        private set

    fun edit(value: String) {
        text = value
        changed = true
        submitted = -1
    }

    fun markAction(count: Int = -1) {
        changed = false
        submitted = count
    }
}

@Composable
internal fun rememberFeatureDraft(successCount: Int): FeatureDraft {
    val draft = rememberSaveable(
        saver = listSaver<FeatureDraft, Any>(
            save = { listOf(it.text, it.changed, it.submitted) },
            restore = { FeatureDraft(it[0] as String, it[1] as Boolean, it[2] as Int) },
        ),
    ) { FeatureDraft() }
    LaunchedEffect(successCount) {
        if (draft.submitted in 0 until successCount) draft.edit("")
    }
    return draft
}

@Composable
internal fun FeatureInput(
    draft: FeatureDraft,
    label: StringResource,
    enabled: Boolean,
    valid: Boolean,
    busy: Boolean,
    failed: Boolean,
    add: (String) -> Unit,
    retry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TackleTextField(
                value = draft.text,
                onValueChange = draft::edit,
                label = { Text(stringResource(label)) },
                enabled = !busy,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TackleButton(
                text = stringResource(Res.string.featured_add),
                enabled = enabled && !busy && valid,
                onClick = {
                    add(draft.text.trim())
                },
            )
        }
        if (label == Res.string.profile_address) {
            Text(
                stringResource(Res.string.featured_follow),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (busy) Text(stringResource(Res.string.edit_saving))
        if (failed && !draft.changed && enabled) Retry(stringResource(Res.string.featured_change_error), retry)
    }
}

@Composable
internal fun RemoveFeature(name: String, enabled: Boolean, remove: () -> Unit) {
    IconButton(onClick = remove, enabled = enabled, modifier = Modifier.padding(end = 8.dp)) {
        Icon(
            painterResource(Res.drawable.editor_close),
            contentDescription = stringResource(Res.string.featured_remove, name),
            modifier = Modifier.size(20.dp),
        )
    }
}

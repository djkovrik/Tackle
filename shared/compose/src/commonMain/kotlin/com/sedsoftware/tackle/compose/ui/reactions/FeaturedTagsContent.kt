package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.featured_empty
import tackle.shared.compose.generated.resources.featured_error
import tackle.shared.compose.generated.resources.featured_suggestions
import tackle.shared.compose.generated.resources.featured_suggestions_error
import tackle.shared.compose.generated.resources.featured_tag
import tackle.shared.compose.generated.resources.profile_featured_tags
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun FeaturedTagsContent(component: FeaturedTagsComponent) {
    val model by component.model.subscribeAsState()
    val draft = rememberFeatureDraft(model.successCount)
    val state = rememberLazyListState()
    LaunchedEffect(model.changeFailed) {
        if (model.changeFailed) state.scrollToItem(0)
    }
    TackleScreenTemplate(
        titleResource = Res.string.profile_featured_tags,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                val tag = draft.text.trim().removePrefix("#").trim()
                FeatureInput(
                    draft = draft,
                    label = Res.string.featured_tag,
                    enabled = !model.loading && !model.failed,
                    valid = tag.isNotEmpty() &&
                        tag.none { it.isWhitespace() || it == '#' } && model.tags.none { it.name.equals(tag, true) },
                    busy = model.busy,
                    failed = model.changeFailed,
                    add = {
                        draft.markAction(model.successCount)
                        component.onAdd(it)
                    },
                    retry = component::onRetryChange,
                )
            }
            items(model.tags, key = { it.id }) { tag ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 20.dp)) {
                    Text("#${tag.name}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    RemoveFeature("#${tag.name}", !model.busy && !model.loading) {
                        draft.markAction()
                        component.onRemove(tag.id)
                    }
                }
            }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.failed -> Retry(stringResource(Res.string.featured_error), component::onRetry)
                    model.tags.isEmpty() -> Text(stringResource(Res.string.featured_empty), modifier = Modifier.padding(20.dp))
                }
            }
            item {
                if (model.suggestionsFailed && !model.busy) {
                    Retry(stringResource(Res.string.featured_suggestions_error), component::onRetry)
                } else if (model.suggestions.isNotEmpty()) {
                    Suggestions(model) {
                        draft.markAction()
                        component.onAdd(it)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(model: FeaturedTagsComponent.Model, add: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(
            stringResource(Res.string.featured_suggestions),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            model.suggestions.forEach { name ->
                SuggestionChip(onClick = { add(name) }, enabled = !model.busy && !model.loading, label = { Text("#$name") })
            }
        }
    }
}

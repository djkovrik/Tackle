package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.status.PostLinks
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.main.StatusComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alert_row_hide_post
import tackle.shared.compose.generated.resources.alert_row_show_post
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.status_filtered_post

@Composable
internal fun AlertPost(source: AlertSource, component: StatusComponent) {
    val model by component.model.subscribeAsState()
    val status = model.status
    if (model.hidden || status.id.isBlank()) return
    val key = source.alert.key
    var expandedId by rememberSaveable(status.id) { mutableStateOf<String?>(null) }
    val expanded = expandedId == status.id
    val action = stringResource(if (expanded) Res.string.alert_row_hide_post else Res.string.alert_row_show_post)
    val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    // Never put restricted text into the preview's semantics, even after a previous reveal.
    val preview = when {
        expanded -> action
        model.postWarnings.isNotEmpty() -> stringResource(Res.string.status_filtered_post)
        status.spoilerText.isNotEmpty() -> status.spoilerText
        status.sensitive || status.contentAsPlainText.isBlank() -> action
        else -> status.contentAsPlainText
    }
    val tag = if (expanded) "alerts-collapse-post-$key" else "alerts-preview-$key"
    Text(
        preview, Modifier.fillMaxWidth().testTag(tag).semantics { stateDescription = state }
            .clickable(role = Role.Button, onClickLabel = action) {
                if (source.current()) expandedId = if (expanded) null else status.id
            }.tackleActionSize().padding(horizontal = 18.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (expanded) {
        val preferences = LocalReadingPreferences.current
        val visible = model.postVisible && model.expandPost(preferences)
        val post = remember(source, component, visible, status, preferences, model.translationDisplayed) {
            AlertLinks(source, component) {
                val current = component.model.value
                expandedId == status.id && current.postVisible && current.expandPost(preferences) && current.status == status
            }
        }
        DisposableEffect(post) { onDispose { post.active = false } }
        key(status.quote?.openableId) { StatusContent(post, links = post.links) }
    }
}

private class AlertLinks(
    private val source: AlertSource,
    private val post: StatusComponent,
    private val contentVisible: () -> Boolean,
) : StatusComponent by post {
    private val key = source.alert.key
    private val body = "alerts-thread-$key"
    private val quote = "alerts-quote-$key"
    private val author = "alerts-author-$key"
    private val text = "alerts-text-$key"
    private val quoteId = post.model.value.status.quote?.openableId
    val links = with(source.navigation) {
        PostLinks(control(key, body), control(key, author), control(key, quote), control(key, text)) { mention, index ->
            if (active && source.current() && contentVisible()) {
                origin = listOf(key, text, index.toString())
                post.onMentionClick(mention)
            }
        }
    }
    var active = true

    override fun onStatusClick(quoted: Boolean) {
        if (!active || !post.model.value.postVisible) return
        if (quoted && !canOpenQuote()) return
        source.open(if (quoted) quote else body) { post.onStatusClick(quoted) }
    }

    private fun canOpenQuote() =
        contentVisible() && quoteId != null && post.model.value.status.quote?.openableId == quoteId

    override fun onAuthorClick() {
        if (active && post.model.value.postVisible) source.open(author, post::onAuthorClick)
    }
}

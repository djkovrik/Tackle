package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.FollowSettings
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_done
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.editor_language_all
import tackle.shared.compose.generated.resources.editor_language_empty
import tackle.shared.compose.generated.resources.editor_language_search
import tackle.shared.compose.generated.resources.follow_settings_back
import tackle.shared.compose.generated.resources.follow_settings_check
import tackle.shared.compose.generated.resources.follow_settings_continue
import tackle.shared.compose.generated.resources.follow_settings_discard
import tackle.shared.compose.generated.resources.follow_settings_discard_title
import tackle.shared.compose.generated.resources.follow_settings_failed
import tackle.shared.compose.generated.resources.follow_settings_reset
import tackle.shared.compose.generated.resources.follow_settings_title
import tackle.shared.compose.generated.resources.follow_settings_uncertain
import tackle.shared.compose.generated.resources.follow_settings_unknown
import tackle.shared.compose.generated.resources.profile_close
import tackle.shared.compose.generated.resources.social_languages
import tackle.shared.compose.generated.resources.social_notify
import tackle.shared.compose.generated.resources.social_reblogs

private enum class SettingsPage { Options, Languages, Discard }

// Distinct visits prevent a captured Done action from committing a previous selection after Back and reopen.
private class SettingsVisit(val page: SettingsPage)

private const val PICKER_HEIGHT = 0.84f

@Composable
internal fun FollowSettingsDialog(component: AccountProfileComponent, model: Model) {
    val settings = model.followSettings ?: return
    var visit by remember(component, model.visit) { mutableStateOf(SettingsVisit(SettingsPage.Options)) }
    var returning by remember(component, model.visit) { mutableStateOf(false) }
    val source = visit
    fun current() = source === visit && component.model.value.followSettings === settings && !component.model.value.relationshipBusy
    fun back() {
        if (!current()) return
        returning = source.page == SettingsPage.Languages
        when {
            source.page != SettingsPage.Options -> visit = SettingsVisit(SettingsPage.Options)
            settings.dirty -> visit = SettingsVisit(SettingsPage.Discard)
            else -> component.onCloseOptions(model)
        }
    }

    if (source.page == SettingsPage.Discard) {
        com.sedsoftware.tackle.compose.ui.BeforeWindowClose(source, ::back)
    }
    ProfileFormWindow(::back) {
        FollowSettingsBody(
            model, picking = source.page == SettingsPage.Languages, discarding = source.page == SettingsPage.Discard,
            interactive = true, returning = returning, back = ::back,
            open = { if (current()) visit = SettingsVisit(SettingsPage.Languages) },
            edit = {
                if (current()) {
                    component.onEditOptions(it, model)
                    if (source.page == SettingsPage.Languages) {
                        returning = true
                        visit = SettingsVisit(SettingsPage.Options)
                    }
                }
            },
            save = {
                if (current()) {
                    returning = false
                    component.onSaveOptions(model)
                }
            },
            discard = { if (current()) component.onCloseOptions(model) },
        )
    }
}

@Composable
internal fun ProfileFormWindow(back: () -> Unit, content: @Composable () -> Unit) {
    val latest = androidx.compose.runtime.rememberUpdatedState(content)
    val body = androidx.compose.runtime.remember { androidx.compose.runtime.movableContentOf { latest.value() } }
    if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        val dismiss by rememberUpdatedState(back)
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = back,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { value ->
                    // Keep one sheet mounted when a drag or scrim tap goes up one level.
                    if (value == SheetValue.Hidden) dismiss()
                    value != SheetValue.Hidden
                },
            ),
            shape = TackleShapes.sheet, containerColor = MaterialTheme.colorScheme.surface,
        ) { body() }
    } else {
        Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) { body() }
        }
    }
}

@Composable
internal fun FollowSettingsBody(
    model: Model,
    picking: Boolean = false,
    initialQuery: String = "",
    discarding: Boolean = false,
    interactive: Boolean = false,
    returning: Boolean = false,
    back: () -> Unit = {},
    open: () -> Unit = {},
    edit: (FollowOptions) -> Unit = {},
    save: () -> Unit = {},
    discard: () -> Unit = {},
) {
    val settings = model.followSettings ?: return
    val title = stringResource(
        when {
            discarding -> Res.string.follow_settings_discard_title
            picking -> Res.string.social_languages
            else -> Res.string.follow_settings_title
        },
    )
    val close = remember { FocusRequester() }
    val languages = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    val busy = model.relationshipBusy
    if (interactive && !busy && !picking) {
        LaunchedEffect(discarding, settings.failed) {
            withFrameNanos { }
            when {
                discarding -> close
                returning && !settings.checking -> languages
                settings.failed -> retry
                else -> close
            }.requestFocus()
        }
    }
    val names = remember(settings.locales) {
        settings.locales.filter { it.languageName.isNotBlank() }
            .associate { it.languageCode.lowercase() to it.languageName }
    }
    Column(
        Modifier.imePadding().fillMaxWidth().heightIn(max = 620.dp)
            .then(if (picking) Modifier.fillMaxHeight(PICKER_HEIGHT) else Modifier)
            .semantics { paneTitle = title }.onPreviewKeyEvent {
                if (it.key == Key.Escape || it.key == Key.Back) {
                    if (it.type == KeyEventType.KeyUp) back()
                    true
                } else false
            },
    ) {
        when {
            discarding -> DiscardOptions(title, close, back, discard)
            picking -> LanguagePicker(settings, names, initialQuery, title, interactive, back, edit)
            else -> {
                OptionsHeader(title, close, back, save, busy, !settings.checking && settings.dirty && settings.valid)
                OptionsForm(model.account?.handle() ?: model.address, settings, names, busy, languages, retry, open, edit, save)
            }
        }
    }
}

@Composable
private fun OptionsHeader(
    title: String,
    focus: FocusRequester,
    back: () -> Unit,
    save: () -> Unit,
    busy: Boolean,
    enabled: Boolean,
    picking: Boolean = false,
) {
    val close = stringResource(if (picking) Res.string.follow_settings_back else Res.string.profile_close)
    val action: @Composable () -> Unit = {
        MulberryButton(
            stringResource(if (picking) Res.string.collections_done else Res.string.edit_save), save,
            Modifier.testTag(if (picking) "follow.done" else "follow.save"),
            ButtonSize.Compact, ButtonPriority.Text, enabled = enabled && !busy, loading = busy,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(TackleSpacing.step)) {
        val wrap = maxWidth < 260.dp * LocalDensity.current.fontScale
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    back, Modifier.focusRequester(focus).testTag(if (picking) "follow.back" else "follow.close")
                        .tackleActionSize().semantics { contentDescription = close }, enabled = !busy,
                ) { AtlasGlyph(if (picking) AtlasIcon.EDITOR_BACK else AtlasIcon.ATTACHMENT_CANCEL) }
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (!wrap) action()
            }
            if (wrap) action()
        }
    }
}

@Composable
private fun OptionsForm(
    address: String,
    settings: FollowSettings,
    names: Map<String, String>,
    busy: Boolean,
    languages: FocusRequester,
    retry: FocusRequester,
    open: () -> Unit,
    edit: (FollowOptions) -> Unit,
    save: () -> Unit,
) {
    val draft = settings.draft
    val enabled = !busy && !settings.checking
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val summary = if (draft.languages.isEmpty()) stringResource(Res.string.editor_language_all)
    else draft.languages.joinToString { names[it.lowercase()] ?: it.uppercase() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 12.dp)) {
        Text(address, Modifier.padding(8.dp), color = muted, style = MaterialTheme.typography.bodyMedium)
        MulberryChoice(
            stringResource(Res.string.social_reblogs), ChoiceKind.Switch, draft.reblogs,
            { edit(draft.copy(reblogs = it)) }, Modifier.testTag("follow.reblogs"), enabled,
        )
        MulberryChoice(
            stringResource(Res.string.social_notify), ChoiceKind.Switch, draft.notify,
            { edit(draft.copy(notify = it)) }, Modifier.testTag("follow.notify"), enabled,
        )
        HorizontalDivider(Modifier.padding(8.dp))
        Row(
            Modifier.fillMaxWidth().focusRequester(languages).testTag("follow.languages")
                .clickable(enabled = enabled, role = Role.Button, onClick = open).tackleActionSize().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.social_languages), style = MaterialTheme.typography.bodyLarge)
                Text(summary, color = muted, style = MaterialTheme.typography.bodySmall)
            }
            AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, tint = muted)
        }
        if (settings.failed && !busy) {
            Text(
                stringResource(if (settings.checking) Res.string.follow_settings_uncertain else Res.string.follow_settings_failed),
                Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
            MulberryButton(
                stringResource(if (settings.checking) Res.string.follow_settings_check else Res.string.common_retry),
                save, Modifier.focusRequester(retry).testTag("follow.retry"), priority = ButtonPriority.Text,
            )
        }
    }
}

@Composable
private fun LanguagePicker(
    settings: FollowSettings,
    names: Map<String, String>,
    initialQuery: String,
    title: String,
    interactive: Boolean,
    back: () -> Unit,
    edit: (FollowOptions) -> Unit,
) {
    val draft = settings.draft
    // Keep exact server codes, even when the device has no localized name for them.
    val choices = remember(names, draft.languages, settings.original.languages) {
        (draft.languages + settings.original.languages + names.keys).distinctBy { it.lowercase() }
    }
    var selection by remember { mutableStateOf(draft.languages) }
    androidx.compose.runtime.DisposableEffect(settings, selection) {
        settings.onLanguageSelection(selection)
        onDispose { settings.onLanguageSelection(settings.draft.languages) }
    }
    var query by remember { mutableStateOf(initialQuery) }
    val term = query.trim()
    val matches = choices.filter { code ->
        code.contains(term, ignoreCase = true) || names[code.lowercase()]?.contains(term, ignoreCase = true) == true
    }
    val state = rememberLazyListState()
    val previous = remember { FocusRequester() }
    val search = remember { FocusRequester() }
    var focusSearch by remember { mutableStateOf(interactive) }
    if (focusSearch) LaunchedEffect(Unit) { state.scrollToItem(0) }
    Column {
        OptionsHeader(
            title, previous, back, { edit(draft.copy(languages = selection)) },
            busy = false, enabled = true, picking = true,
        )
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 8.dp), state = state) {
            item {
                if (focusSearch) LaunchedEffect(Unit) {
                    withFrameNanos { }
                    search.requestFocus()
                    focusSearch = false
                }
                MulberrySearchField(
                    query, { query = it }, stringResource(Res.string.editor_language_search),
                    Modifier.padding(horizontal = 8.dp).focusRequester(search).testTag("follow.search"),
                )
            }
            item {
                MulberryButton(
                    stringResource(if (selection.isEmpty()) Res.string.editor_language_all else Res.string.follow_settings_reset),
                    {
                        selection = emptyList()
                        query = ""
                        focusSearch = true
                    },
                    Modifier.testTag("follow.all"), ButtonSize.Compact, ButtonPriority.Text, enabled = selection.isNotEmpty(),
                )
            }
            if (matches.isEmpty()) item {
                Text(
                    stringResource(Res.string.editor_language_empty),
                    Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            items(matches, key = { it }) { code ->
                val name = names[code.lowercase()]
                MulberryChoice(
                    name ?: code.uppercase(), ChoiceKind.Checkbox, selection.any { it.equals(code, ignoreCase = true) },
                    { checked ->
                        val remaining = selection.filterNot { it.equals(code, ignoreCase = true) }
                        selection = if (checked) remaining + code else remaining
                    },
                    Modifier.testTag("follow.language.${code.lowercase()}"),
                    supportingText = if (name == null) stringResource(Res.string.follow_settings_unknown) else code,
                )
            }
        }
    }
}

@Composable
private fun DiscardOptions(title: String, focus: FocusRequester, back: () -> Unit, discard: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge)) {
        Text(title, Modifier.padding(bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        MulberryButton(
            stringResource(Res.string.follow_settings_continue), back,
            Modifier.fillMaxWidth().focusRequester(focus).testTag("follow.continue"), priority = ButtonPriority.Text,
        )
        MulberryButton(
            stringResource(Res.string.follow_settings_discard), discard,
            Modifier.fillMaxWidth().testTag("follow.discard"), priority = ButtonPriority.DestructiveText,
        )
    }
}

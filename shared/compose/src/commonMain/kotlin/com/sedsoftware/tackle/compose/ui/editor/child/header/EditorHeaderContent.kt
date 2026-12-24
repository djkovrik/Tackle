package com.sedsoftware.tackle.compose.ui.editor.child.header

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.LanguageSelectorDialog
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_audience
import tackle.shared.compose.generated.resources.editor_author_address
import tackle.shared.compose.generated.resources.editor_author_close
import tackle.shared.compose.generated.resources.editor_choose_language
import tackle.shared.compose.generated.resources.editor_content_description_send
import tackle.shared.compose.generated.resources.editor_language_default
import tackle.shared.compose.generated.resources.editor_publish_action
import tackle.shared.compose.generated.resources.editor_reply_title
import tackle.shared.compose.generated.resources.editor_schedule_action
import tackle.shared.compose.generated.resources.editor_title
import tackle.shared.compose.generated.resources.inbox_new
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.status_content_description_back

private const val DISABLED_OPACITY = 0.46f

@Composable
internal fun EditorHeaderContent(
    model: EditorHeaderComponent.Model,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isReply: Boolean = false,
    isDirect: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    languageComponent: EditorHeaderComponent? = null,
    onVisibilityPickerRequest: () -> Unit = {},
    onSendClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    addressInitiallyOpen: Boolean = false,
    scheduled: Boolean = false,
) {
    val title = stringResource(
        when {
            isReply -> Res.string.editor_reply_title
            isDirect -> Res.string.inbox_new
            else -> Res.string.editor_title
        }
    )
    val action = stringResource(
        when {
            scheduled -> Res.string.editor_schedule_action
            isDirect -> Res.string.editor_content_description_send
            else -> Res.string.editor_publish_action
        }
    )
    val username = model.nickname.removePrefix("@").substringBefore('@')
    val domain = model.nickname.removePrefix("@").substringAfter('@', "").ifBlank { model.domain.removePrefix("@") }
    val address = if (username.isNotBlank() && domain.isNotBlank()) "@$username@$domain" else ""
    val trigger = remember { FocusRequester() }
    var open by remember(address, enabled) { mutableStateOf(addressInitiallyOpen && address.isNotEmpty() && enabled) }
    var restore by remember(address) { mutableStateOf(false) }
    val dismiss = {
        open = false
        restore = true
    }
    BoxWithConstraints(modifier.fillMaxWidth().semantics { paneTitle = title }) {
        val popupWidth = (maxWidth - TackleSpacing.quoteInset * 2).coerceIn(0.dp, 328.dp)
        val previewCard = addressInitiallyOpen && LocalInspectionMode.current
        val stacked = maxWidth < 315.dp || LocalDensity.current.fontScale >= 1.5f
        Column {
            Box {
                val publish: @Composable () -> Unit = {
                    // Dispose the old action when switching between immediate and scheduled sends.
                    androidx.compose.runtime.key(onSendClick) {
                        MulberryButton(
                            text = action,
                            onClick = onSendClick,
                            size = ButtonSize.Compact,
                            enabled = enabled && model.sendButtonAvailable,
                            loading = !enabled,
                            modifier = Modifier.semantics { contentDescription = action },
                        )
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(TackleSpacing.step),
                    horizontalAlignment = Alignment.End,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeaderIcon(
                            AtlasIcon.EDITOR_BACK, stringResource(Res.string.status_content_description_back),
                            if (open) dismiss else onBackClick, enabled,
                        )
                        AuthorButton(
                            model.avatar, username, domain, address, open, enabled, { open = !open },
                            Modifier.weight(1f).focusRequester(trigger),
                        )
                        if (!stacked) publish()
                    }
                    if (stacked) publish()
                }
                if (open && !previewCard) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = dismiss,
                        modifier = Modifier.width(popupWidth),
                        offset = DpOffset(TackleSpacing.quoteInset, 0.dp),
                        shape = TackleShapes.media,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AddressContent(address, dismiss)
                    }
                } else if (restore && enabled) {
                    LaunchedEffect(Unit) {
                        trigger.requestFocus()
                        restore = false
                    }
                }
            }
            Box {
                HeaderSettings(
                    model, enabled, containerColor, contentColor, languageComponent,
                    onVisibilityPickerRequest.takeUnless { fixedAudience(isDirect, isReply) },
                )
                // Paparazzi renders the host window only. Use the same card over the controls there.
                if (open && previewCard) {
                    Surface(
                        modifier = Modifier.padding(start = TackleSpacing.quoteInset).width(popupWidth),
                        shape = TackleShapes.media,
                        shadowElevation = TackleSpacing.step,
                    ) {
                        AddressContent(address, dismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthorButton(
    avatar: String,
    username: String,
    domain: String,
    address: String,
    open: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.editor_author_address, address)
    val state = stringResource(if (open) Res.string.menu_expanded else Res.string.menu_collapsed)
    Row(
        modifier.clip(TackleShapes.control)
            .clickable(enabled = enabled && address.isNotEmpty(), role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                stateDescription = state
            }.tackleActionSize(),
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TackleImage(
            imageUrl = avatar,
            imageParams = null,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(36.dp).clip(TackleShapes.avatar),
        )
        Column(Modifier.weight(1f)) {
            Text(
                if (username.isEmpty()) "" else "@$username", maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                domain, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddressContent(address: String, dismiss: () -> Unit) {
    val close = remember { FocusRequester() }
    Row(
        Modifier.fillMaxWidth().padding(start = TackleSpacing.quoteInset).onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                dismiss()
                true
            } else false
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(address, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        HeaderIcon(
            AtlasIcon.ATTACHMENT_CANCEL, stringResource(Res.string.editor_author_close),
            dismiss, true, Modifier.focusRequester(close),
        )
    }
    LaunchedEffect(Unit) { close.requestFocus() }
}

@Composable
private fun HeaderIcon(icon: AtlasIcon, description: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(TackleShapes.avatar).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }.tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        AtlasGlyph(icon, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun fixedAudience(direct: Boolean, reply: Boolean): Boolean = direct && !reply

@Composable
private fun HeaderSettings(
    model: EditorHeaderComponent.Model,
    enabled: Boolean,
    background: Color,
    foreground: Color,
    languageComponent: EditorHeaderComponent?,
    onVisibility: (() -> Unit)?,
) {
    val audience = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    LaunchedEffect(model.statusVisibilityPickerDisplayed) {
        if (model.statusVisibilityPickerDisplayed) {
            restore = true
        } else if (restore && enabled) {
            audience.requestFocus()
            restore = false
        }
    }
    val visibilityIcon = model.statusVisibility.audienceIcon()
    val label = stringResource(model.statusVisibility.getTitle())
    val description = stringResource(Res.string.editor_audience) + " · " + label
    val language = model.selectedLocale.languageCode.uppercase().ifBlank { stringResource(Res.string.editor_language_default) }
    val languageLabel = stringResource(Res.string.editor_choose_language, model.selectedLocale.languageName.ifBlank { language })
    val state = stringResource(if (model.localePickerDisplayed) Res.string.menu_expanded else Res.string.menu_collapsed)
    val trigger = remember(languageComponent) { FocusRequester() }
    var returnToCode by remember(languageComponent) { mutableStateOf(false) }
    LaunchedEffect(languageComponent, model.localePickerDisplayed) {
        if (model.localePickerDisplayed) returnToCode = true
        else if (returnToCode && enabled) {
            trigger.requestFocus()
            returnToCode = false
        }
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge),
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
    ) {
        Picker(
            label, enabled, background, foreground, onVisibility,
            modifier = Modifier.focusRequester(audience).testTag("editor:audience").semantics { contentDescription = description },
            icon = visibilityIcon,
        )
        Box {
            Picker(
                language, enabled && model.localePickerAvailable, background, foreground,
                onClick = { languageComponent?.onLocalePickerRequest(true) },
                modifier = Modifier.focusRequester(trigger).testTag("editor:language").semantics {
                    contentDescription = languageLabel
                    stateDescription = state
                },
            )
            if (enabled && model.localePickerDisplayed && languageComponent != null) {
                androidx.compose.runtime.key(languageComponent) { LanguageSelectorDialog(languageComponent, model) }
            }
        }
    }
}

internal fun StatusVisibility.audienceIcon(): AtlasIcon = when (this) {
    StatusVisibility.PUBLIC, StatusVisibility.UNKNOWN -> AtlasIcon.VISIBILITY_PUBLIC
    StatusVisibility.PRIVATE -> AtlasIcon.VISIBILITY_PRIVATE
    StatusVisibility.DIRECT -> AtlasIcon.VISIBILITY_DIRECT
    StatusVisibility.UNLISTED -> AtlasIcon.VISIBILITY_UNLISTED
}

@Composable
private fun Picker(
    label: String,
    enabled: Boolean,
    background: Color,
    foreground: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    icon: AtlasIcon? = null,
) {
    Box(
        modifier.clip(TackleShapes.media)
            .then(if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick))
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 38.dp).alpha(if (enabled) 1f else DISABLED_OPACITY)
                .background(background, TackleShapes.media)
                .padding(horizontal = TackleSpacing.postBlock, vertical = TackleSpacing.step),
            horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) AtlasGlyph(icon, Modifier.size(20.dp), foreground)
            Text(label, color = foreground, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
            AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE, Modifier.size(18.dp), foreground)
        }
    }
}

@Preview
@Composable
private fun EditorHeaderContentPreviewLight() {
    TackleScreenPreview {
        EditorHeaderContent(
            model = EditorHeaderComponent.Model(
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                recommendedLocale = AppLocale("English", "en"),
                selectedLocale = AppLocale("English", "en"),
                availableLocales = emptyList(),
                localePickerAvailable = true,
                localePickerDisplayed = false,
                statusVisibility = StatusVisibility.PUBLIC,
                statusVisibilityPickerDisplayed = false,
                sendButtonAvailable = true,
            ),
        )
    }
}

@Preview
@Composable
private fun EditorHeaderContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        EditorHeaderContent(
            model = EditorHeaderComponent.Model(
                avatar = "https://mastodon.social/avatars/original/missing.png",
                nickname = "djkovrik",
                domain = "mastodon.social",
                recommendedLocale = AppLocale("English", "en"),
                selectedLocale = AppLocale("English", "en"),
                availableLocales = emptyList(),
                localePickerAvailable = true,
                localePickerDisplayed = false,
                statusVisibility = StatusVisibility.PUBLIC,
                statusVisibilityPickerDisplayed = false,
                sendButtonAvailable = true,
            ),
        )
    }
}

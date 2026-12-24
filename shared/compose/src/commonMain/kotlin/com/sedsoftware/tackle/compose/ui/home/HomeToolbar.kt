package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.home.HomeTabComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.home_bookmarks
import tackle.shared.compose.generated.resources.home_favourites
import tackle.shared.compose.generated.resources.home_menu_inbox
import tackle.shared.compose.generated.resources.home_menu_scheduled
import tackle.shared.compose.generated.resources.home_sections
import tackle.shared.compose.generated.resources.instance_title
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.main_tab_home

@Composable
internal fun homeCommands(component: HomeTabComponent): List<List<MenuCommand>> = listOf(
    listOf(MenuCommand(stringResource(Res.string.home_menu_inbox), AtlasIcon.HOME_INBOX, onClick = component::onInboxClick)),
    listOf(
        MenuCommand(stringResource(Res.string.lists_title), AtlasIcon.HOME_LISTS, onClick = component::onListsClick),
        MenuCommand(stringResource(Res.string.home_favourites), AtlasIcon.STATUS_FAVORITE, onClick = component::onFavouritesClick),
        MenuCommand(stringResource(Res.string.home_bookmarks), AtlasIcon.STATUS_BOOKMARK, onClick = component::onBookmarksClick),
        MenuCommand(
            stringResource(Res.string.home_menu_scheduled), AtlasIcon.EDITOR_SCHEDULED, onClick = component::onScheduledPostsClick,
        ),
    ),
    listOf(MenuCommand(stringResource(Res.string.instance_title), AtlasIcon.STATUS_APP_INFO, onClick = component::onInstanceClick)),
)

@Composable
internal fun HomeToolbar(component: HomeTabComponent, width: Dp, height: Dp, create: @Composable () -> Unit = {}) {
    val label = stringResource(Res.string.home_sections)
    val trigger = remember { FocusRequester() }
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(56.dp) }
    var expanded by remember { mutableStateOf(false) }
    // Decompose may keep Home composed during the outgoing transition.
    var returning by rememberSaveable { mutableStateOf(false) }
    var restore by remember { mutableStateOf(returning) }
    LaunchedEffect(Unit) { returning = false }
    val dismiss = {
        expanded = false
        restore = true
    }
    Column {
        HomeBar(Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } }) {
            create()
            MenuTrigger(
                label, MenuPresentation.Dropdown, onClick = { expanded = true },
                modifier = Modifier.focusRequester(trigger), expanded = expanded, toolbar = true,
            )
        }
        if (expanded) {
            Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth()) {
                Popup(
                    alignment = Alignment.TopEnd,
                    onDismissRequest = dismiss,
                    properties = PopupProperties(focusable = true),
                ) {
                    HomePanel(
                        homeCommands(component), width, height - barHeight - 8.dp, dismiss,
                        choose = { command ->
                            if (expanded) {
                                returning = true
                                dismiss()
                                command.onClick()
                            }
                        },
                    )
                }
            }
        } else if (restore) {
            LaunchedEffect(Unit) {
                trigger.requestFocus()
                restore = false
            }
        }
    }
}

@Composable
internal fun HomeBar(modifier: Modifier = Modifier, trigger: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = TackleSpacing.step),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.main_tab_home),
                modifier = Modifier.weight(1f).padding(start = TackleSpacing.step).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            trigger()
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun HomePanel(
    groups: List<List<MenuCommand>>,
    width: Dp,
    availableHeight: Dp,
    dismiss: () -> Unit,
    choose: (MenuCommand) -> Unit,
    focusFirst: Boolean = true,
    trailing: @Composable (MenuCommand) -> Unit = {},
) {
    val preferred = with(LocalDensity.current) { 272.sp.toDp() }
    Surface(
        modifier = Modifier.width(minOf(preferred, width - 16.dp).coerceAtLeast(0.dp))
            .heightIn(max = availableHeight.coerceAtLeast(0.dp)),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        MenuRows(
            stringResource(Res.string.home_sections), groups, MenuPresentation.Dropdown, dismiss, choose,
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
            focusFirst = focusFirst, toolbar = true, trailing = trailing,
        )
    }
}

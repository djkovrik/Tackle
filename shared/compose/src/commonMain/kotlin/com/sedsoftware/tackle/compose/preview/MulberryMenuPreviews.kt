package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.MenuWidth
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.status.postCommands
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberryDropdown() = MenuSample(MenuPresentation.Dropdown)

@Preview
@Composable
private fun PreviewCatalogMulberrySheet160() = MenuSample(MenuPresentation.Sheet)

// Render settled content in the snapshot window, without popup or sheet transitions.
@Composable
private fun MenuSample(presentation: MenuPresentation) = ScreenPreview {
    val sheet = presentation == MenuPresentation.Sheet
    val groups = listOf(
        listOf(MenuCommand("Редактировать", AtlasIcon.EDITOR_EDIT) {}, MenuCommand("Закрепить", AtlasIcon.STATUS_PINNED) {}),
        listOf(MenuCommand("Отключить уведомления об обсуждении", AtlasIcon.STATUS_MUTED) {}),
        listOf(MenuCommand("Удалить", AtlasIcon.EDITOR_DELETE, destructive = true) {}),
    )
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (sheet) SHEET_SCALE else 1f)) {
        MulberryTheme {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(
                    modifier = if (sheet) {
                        Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    } else {
                        Modifier.width(320.dp).align(Alignment.TopCenter)
                    },
                    horizontalAlignment = Alignment.End,
                ) {
                    MenuTrigger("Ещё", presentation, onClick = {}, expanded = true)
                    Surface(
                        shape = if (sheet) TackleShapes.sheet else TackleShapes.media,
                        modifier = if (sheet) Modifier.fillMaxWidth() else Modifier.width(MenuWidth),
                    ) {
                        Column(
                            modifier = Modifier.padding(top = if (sheet) 0.dp else 8.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (sheet) MenuHandle()
                            MenuRows("Ещё", groups, presentation, {}, {}, focusFirst = false)
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCatalogMulberryMessages() = ScreenPreview {
    MulberryTheme {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.width(320.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MulberryMessage("Обновление ленты", MessageKind.Info)
                MulberryMessage("Ссылка скопирована", MessageKind.Success)
                MulberryMessage("Показаны сохранённые посты", MessageKind.Warning)
                MulberryMessage("Не удалось обновить ленту", MessageKind.Error, action = MessageAction("Повторить") {})
                MulberryMessage("Нет подключения к сети", MessageKind.Error)
            }
        }
    }
}

private const val SHEET_SCALE = 1.6f

// Compare the two real sheet commands without opening a platform window.
@Preview
@Composable
private fun PreviewCandidateAtlasActions() = ScreenPreview {
    MulberryTheme {
        Surface(Modifier.fillMaxSize()) {
            Column {
                for (action in listOf(StatusContextAction.BOOKMARK, StatusContextAction.UNBOOKMARK)) {
                    val groups = postCommands(listOf(listOf(action))) {}
                    MenuRows(groups.single().single().label, groups, MenuPresentation.Sheet, {}, {}, focusFirst = false)
                }
            }
        }
    }
}

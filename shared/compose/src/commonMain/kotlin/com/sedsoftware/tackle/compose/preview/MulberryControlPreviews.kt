package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberryButtons() = ControlSample {
    ButtonSize.entries.forEach { size ->
        Text(size.name, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MulberryButton("Отмена", {}, size = size, priority = ButtonPriority.Secondary)
            MulberryButton("Отправить", {}, size = size, icon = AtlasIcon.EDITOR_SEND)
        }
        MulberryButton("Повторить", {}, size = size, priority = ButtonPriority.Text, icon = AtlasIcon.AUTH_RETRY)
        MulberryButton("Войти", {}, Modifier.fillMaxWidth(), size = size, enabled = false)
        MulberryButton("Войти", {}, Modifier.fillMaxWidth(), size = size, loading = true)
    }
}

@Preview
@Composable
private fun PreviewCatalogMulberryFocus() = ControlSample(scale = 1.6f) {
    val focus = remember { FocusRequester() }
    val label = "Отправить запрос на подписку"
    MulberryButton(label, {}, Modifier.fillMaxWidth().focusRequester(focus))
    MulberryButton(label, {}, Modifier.fillMaxWidth())
    LaunchedEffect(focus) { focus.requestFocus() }
}

@Preview
@Composable
private fun PreviewCatalogMulberryFields() = ControlSample {
    MulberryTextField("", {}, "Имя")
    MulberryTextField("Елена Соколова", {}, "Имя")
    MulberryTextField("example", {}, "Адрес сервера", errorMessage = "Укажите домен сервера")
    MulberryTextField("example.org", {}, "Адрес сервера", enabled = false)
    MulberrySearchField("", {}, "Поиск")
    MulberrySearchField("Архитектура", {}, "Поиск")
    val bio = "Снимаю город на плёнку. Делюсь фотографиями, маршрутами для прогулок и историями старых домов."
    MulberryAboutField(bio, {}, "О себе", counter = "${bio.length} / 500")
    MulberryAboutField("", {}, "О себе", enabled = false)
}

@Preview
@Composable
private fun PreviewCatalogMulberryChoices() = ControlSample {
    val heading = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
    Text("Уведомления", style = heading)
    var push by remember { mutableStateOf(true) }
    var replies by remember { mutableStateOf(false) }
    MulberryChoice("Получать уведомления", ChoiceKind.Switch, push, { push = it })
    MulberryChoice("Ответы", ChoiceKind.Checkbox, replies, { replies = it })
    MulberryChoice("Упоминания", ChoiceKind.Checkbox, true, {}, enabled = false)
    MulberryChoice("Звук", ChoiceKind.Switch, false, {}, enabled = false)
    Text("Оформление", style = heading)
    var theme by remember { mutableStateOf("Системное") }
    Column(Modifier.selectableGroup()) {
        listOf("Системное", "Светлое", "Тёмное").forEach { option ->
            MulberryChoice(option, ChoiceKind.Radio, theme == option, { theme = option })
        }
        MulberryChoice("Другое", ChoiceKind.Radio, false, {}, enabled = false)
    }
}

@Preview
@Composable
private fun PreviewCatalogMulberryControls160() = ControlSample(scale = 1.6f) {
    MulberryButton("Отправить запрос на подписку", {}, size = ButtonSize.Compact)
    MulberryButton("Войти через example.org", {}, Modifier.fillMaxWidth())
    MulberryTextField("example", {}, "Сервер", errorMessage = "Укажите домен сервера")
    MulberrySearchField("Фотография", {}, "Поиск")
    MulberryAboutField("Гуляю по городу и снимаю на плёнку.", {}, "О себе")
    MulberryChoice("Показывать уведомления об ответах", ChoiceKind.Switch, true, {})
}

@Composable
private fun ControlSample(scale: Float = 1f, content: @Composable () -> Unit) = ScreenPreview {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        MulberryTheme {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.width(320.dp).verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

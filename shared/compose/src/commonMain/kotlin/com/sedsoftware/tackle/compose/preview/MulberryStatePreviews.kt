package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberryLoading() = StateSample {
    MulberryLoading("Загрузка ленты", StatePlacement.Screen)
}

@Preview
@Composable
private fun PreviewCatalogMulberryEmpty() = StateSample {
    var search by remember { mutableStateOf(false) }
    if (search) {
        Text("Поиск людей", Modifier.padding(16.dp))
    } else {
        MulberryEmpty(
            "В ленте пока нет постов",
            "Здесь появятся публикации тех, на кого вы подписаны.",
            StatePlacement.Screen,
            action = MessageAction("Найти людей") { search = true },
        )
    }
}

@Preview
@Composable
private fun PreviewCatalogMulberryFailure160() = StateSample(STATE_SCALE) {
    RetrySample(StatePlacement.Screen)
}

@Preview
@Composable
private fun PreviewCatalogMulberrySections() = StateSample {
    Column {
        Text("Подборки", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        MulberryLoading("Загрузка подборок", StatePlacement.Embedded, reduceMotion = true)
        MulberryEmpty("Нет постов", "В этой подборке пока нет публикаций.", StatePlacement.Embedded)
        HorizontalDivider()
        RetrySample(StatePlacement.Embedded)
    }
}

@Preview
@Composable
private fun PreviewCatalogMulberryPage160() = StateSample(STATE_SCALE) {
    Column {
        Text("Последняя публикация в ленте", Modifier.padding(16.dp))
        HorizontalDivider()
        var loading by remember { mutableStateOf(false) }
        if (loading) {
            MulberryLoading("Загрузка следующих постов", StatePlacement.Embedded, reduceMotion = true)
        } else {
            MulberryPageFailure("Не удалось загрузить следующие посты", MessageAction("Повторить") { loading = true })
        }
    }
}

@Composable
private fun RetrySample(placement: StatePlacement) {
    var loading by remember { mutableStateOf(false) }
    if (loading) {
        MulberryLoading("Загрузка ленты", placement, reduceMotion = true)
    } else {
        MulberryFailure(
            "Не удалось загрузить ленту",
            "Проверьте подключение к сети и попробуйте ещё раз.",
            MessageAction("Повторить") { loading = true },
            placement,
        )
    }
}

@Composable
private fun StateSample(scale: Float = 1f, content: @Composable () -> Unit) = ScreenPreview {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        MulberryTheme {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Surface(Modifier.width(320.dp).fillMaxSize(), content = content)
            }
        }
    }
}

private const val STATE_SCALE = 1.6f

# DESIGN.1 · Исходный интерфейс на хостах

Исходные состояния до M01.1 проверены на трёх хостах 20–21 декабря 2026 года. [Каталог](catalog.html) и [атлас](foundations.html) уже собраны. Здесь фиксируем то, чего не видно в статических снимках Paparazzi. Для каждого сценария использовать текущую сборку до миграции и тестовые данные. Повторно проходить уже подтверждённые строки нужно только при изменении соответствующего интерфейса.

| Хост | Пост с аудио | Просмотр видео | Локальные миниатюры | Выбор файлов |
|---|---|---|---|---|
| Desktop JVM · Windows 11 | [MP3 и пауза](baseline/windows/README.md#recheck) | [MP4 и GIFV после исправления](baseline/windows/README.md#recheck) | [Две миниатюры и ALT](baseline/windows/README.md#editor) | [Отмена и выбор](baseline/windows/README.md#editor) |
| Android · Pixel 6a | [MP3, пауза](baseline/android/README.md#audio) | [MP4, GIF, YouTube](baseline/android/README.md#video) | [Проверено, дефект удаления](baseline/android/README.md#thumbs) | [Отмена и множественный выбор](baseline/android/README.md#picker) |
| iOS · iPhone 17 Simulator | [MP3 без управления](baseline/ios/README.md#audio) | [MP4](baseline/ios/README.md#video), [GIFV](baseline/ios/README.md#gif), [YouTube](baseline/ios/README.md#youtube) | [Две миниатюры, ALT и дефект удаления](baseline/ios/README.md#thumbs) | [Отмена, один и два файла](baseline/ios/README.md#picker) |

1. Открыть в ленте [пост с аудио](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/media/StatusAttachmentAudio.kt). Зафиксировать высоту и вид панели при открытии, запуске и паузе. Если панель отсутствует, записать фактическое поведение.
2. Из ленты открыть [видео](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/VideoViewerContent.kt). Зафиксировать первый кадр, доступные элементы управления, звук при открытии и возврат к посту. Испытания нового способа управления относятся к M01a и M01b.
3. В [редакторе](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) открыть системный выбор файлов, отменить, затем выбрать локальные тестовые изображения. Зафиксировать окно выбора и [миниатюры](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/attachment/EditorAttachmentsContent.kt), открыть детали, вернуться и убрать вложение. Публиковать ничего не требуется.

В каждую проверенную ячейку поставить ссылку на результат с датой, SHA, моделью устройства или параметрами окна, ОС, темой и снимком либо записью. Если поверхность на платформе отсутствует, указать причину и чем это подтверждено. Не включать в материалы личные файлы, данные аккаунта и токены.

Сверка `abb64ca..44a8527` по shared, composeApp и iosApp выявила только CatalogPreviews.kt и 14 эталонов. В `44a8527..9270648` рабочие маршруты сохранились. С `8158f88` общий [AttachmentPlayer](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AttachmentPlayer.kt) вызывает платформенные реализации. На момент DESIGN.1 Android и iOS сохранили mediaplayer-kmp 2.0.9 и флаги запуска. [Исправление iOS и повторная проверка](baseline/ios/playback.md) описаны отдельно. На Desktop JavaFX загружает аудио по нажатию, видео при открытии. [Решения](decisions.md) D06.7–D06.9, D08.7 и D08.7.1 остаются применимыми. Проверки управления и запуска без звука остаются в [M01a и M01b](migration-core.md).

В `9270648..0d2b3a5` изменились настройки сборки, привязки UIKit и разбор текста редактора. Рабочие маршруты и вызовы плеера остались прежними. [Исправления и ограничения iOS](baseline/ios/README.md#build) учтены в [roadmap](../mvp-roadmap.md). Следующий этап — [M01.1](migration-core.md#m01).

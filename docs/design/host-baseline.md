# DESIGN.1 · Исходный интерфейс на хостах

Остаток инвентаризации перед M01.1. [Каталог](catalog.html) и [атлас](foundations.html) уже собраны. Здесь фиксируем то, чего не видно в статических снимках Paparazzi. Для каждого сценария использовать текущую сборку до миграции и тестовые данные. Начать с первого доступного хоста. Повторно проходить уже подтверждённые строки нужно только при изменении соответствующего интерфейса.

| Хост | Пост с аудио | Просмотр видео | Локальные миниатюры | Выбор файлов |
|---|---|---|---|---|
| Desktop JVM · Windows 11 | [MP3 и пауза](baseline/windows/README.md#recheck) | [MP4 и GIFV после исправления](baseline/windows/README.md#recheck) | [Две миниатюры и ALT](baseline/windows/README.md#editor) | [Отмена и выбор](baseline/windows/README.md#editor) |
| Android · Pixel 6a | [MP3, пауза](baseline/android/README.md#audio) | [MP4, GIF, YouTube](baseline/android/README.md#video) | [Проверено, дефект удаления](baseline/android/README.md#thumbs) | [Отмена и множественный выбор](baseline/android/README.md#picker) |
| iOS | Не проверено | Не проверено | Не проверено | Не проверено |

1. Открыть в ленте [пост с аудио](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/media/StatusAttachmentAudio.kt). Зафиксировать высоту и вид панели при открытии, запуске и паузе. Если панель отсутствует, записать фактическое поведение.
2. Из ленты открыть [видео](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/VideoViewerContent.kt). Зафиксировать первый кадр, доступные элементы управления, звук при открытии и возврат к посту. Испытания нового способа управления относятся к M01a и M01b.
3. В [редакторе](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) открыть системный выбор файлов, отменить, затем выбрать локальные тестовые изображения. Зафиксировать окно выбора и [миниатюры](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/attachment/EditorAttachmentsContent.kt), открыть детали, вернуться и убрать вложение. Публиковать ничего не требуется.

В каждую проверенную ячейку поставить ссылку на результат с датой, SHA, моделью устройства или параметрами окна, ОС, темой и снимком либо записью. Если поверхность на платформе отсутствует, указать причину и чем это подтверждено. Не включать в материалы личные файлы, данные аккаунта и токены.

Сверка `abb64ca..44a8527` по shared, composeApp и iosApp выявила только CatalogPreviews.kt и 14 эталонов. Рабочие маршруты не менялись, [решения](decisions.md) остаются применимыми. При смене базы повторить сверку. Итог записать в [roadmap](../mvp-roadmap.md). При незакрытых проверках передать следующей сессии конкретный хост и сценарий. После закрытия DESIGN.1 перейти к [M01.1](migration-core.md#m01).

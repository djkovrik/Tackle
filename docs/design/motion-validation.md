# Tackle · Проверка движения M0–M7

26.12.2026 · `feature/animations` · база `2bde04d6` · [план](motion-plan.md) · [12 примеров](../../.lazyweb/design-research/motion-2026-12-26/report.html) · [подборка Lazyweb](https://www.lazyweb.com/agentic-search/406a392a-9b05-42cf-adf8-e81a025cec17).

[Локальный плеер с синхронным сравнением](../../captures/index.html) · [протокол M6](motion-haptics.md). В Git не входят ни видео, ни исходные кадры, ни архив для просмотра. Ссылки на них действуют в рабочей копии с каталогом `captures`.

## Что вошло

| Этап | Результат |
|---|---|
| M0 | Общая кривая (0,2 / 0 / 0,1 / 1), системный масштаб Compose, override для тестов и preview. SwiftUI передаёт изменения Reduce Motion. В Windows проверен явный override, автоматическая реакция на настройку хоста не подтверждена. |
| M1 | Масштабируется рисунок внутри действия поста, включая меню. Нажатие 70 мс до 0,90, отпускание 120 мс, отмена сразу. В MulberryButton блокировка и доступное состояние ожидания сразу, подпись остаётся 120 мс. Смена в обе стороны занимает 220 мс. Отдельная проверка короткого ответа и смены операции. |
| M2 | Один ход высоты формы на получение сведений и раскрытие длинного описания. Высота 190 мс, проявление 150 мс, гашение описания 100 мс. При смене домена исчезают прежние данные и обработчики, удержанное на переместившейся кнопке касание отменяется. Разделы Instance проявляются независимо. |
| M3 | Подтверждение конкретной отправки доставляется подписанной строке без сохранения события. Доли вычисляет существующая модель. Полосы растут одновременно за 240 мс. При скрытых результатах нет ни чисел, ни заливки. На Pixel один участник выбрал два ответа, у обоих показано 100%. |
| M4 | Только первое появление данных после ожидания. Сохранены маршруты возврата, порядок, разделители и работа HomeMarker. Восстановление позиции, повтор загрузки, готовый кеш и подгрузка не запускают проявление. |
| M5 | Документ, предупреждение и текст с переводом, первое вложение, вариант опроса, панель выбора. При скрытии CW за 170 мс гаснет и сжимается сохранённый рисунок, ссылки и семантика удаляются сразу. Перевод заменяет исходный текст по действующему контракту. У заявок на подписку доступны одиночные решения. Пример 09 применён к существующему групповому выбору запросов уведомлений. |
| M6 | Только кандидат для Debug, по умолчанию выключен. Фильтр обычного подтверждённого поста и однократный вызов до закрытия активного редактора. На Desktop вызов хоста отсутствует. |
| M7 | Для Home ↔ Thread выбран отдельный animator Decompose 3.4.0 с проявлением и сдвигом входящего экрана на 8 dp за 190 мс. Знак зависит от направления и RTL. Для интерактивного жеста оставлен штатный переход. Остальные маршруты, выход из аккаунта и медиа сохранили свои правила. |

## Что снято с поставки

- В пробной сборке 05 строка раскрывалась за 260 мс, с 45-й мс начиналось проявление за 190 мс. На кадрах 37–40 в Home уже одновременно видны редактор и движущиеся строки. Когда редактор исчезает, смещение почти закончилось. В открытой ветке виден тот же конфликт. Сдвиг и второе проявление не оставлены. Для высокой строки и фото нет гарантии сохранения якоря при изменении высоты. Не введены ни таймер после pop, ни отложенная прокрутка. Ответ из ленты открывает новую ветку и не считается локальной вставкой.
- В изолированной пробе 06 `animateItem` на общем контейнере с ключом id закрывает зазор и двигает соседей даже при простой замене набора из тестового API. Он не отличает действие пользователя от фонового обновления и фильтрации. В продукте нет отдельного действия обмена соседей. Для удаления и перестановки оставлена мгновенная раскладка. Сортировка не добавлялась.
- Вариант 01 с одной прозрачностью оставляет скачок кнопки входа. Вариант 11 с масштабом не применяется к обычному входу из Home и возврату. Физическая оценка 12 не завершена, поэтому по умолчанию сигнал не включён.

## Как снято

Pixel 6a, Android 17, 1080 × 2400, масштаб анимации 1×. Отдельный пакет `com.sedsoftware.tackle.motion`, обе версии Debug, без push. Закрытые тестовые узлы запущены штатными скриптами. Проверены HTTPS-ответы обоих серверов. На первом сервере у двух тестовых пользователей 39 новых записей с префиксом TackleMotion, включая ветки, цветовую таблицу, CW и опросы. Для данных использованы клиент и сервисы установленного Mastodon. Оригинальная установка Tackle сохранена. Обрезаны системная панель и область адреса. На телефоне исходный и новый пост имеют разный текст, поскольку публиковались поочерёдно.

Desktop JVM на Windows, Compose Multiplatform 1.8.2, 412 × 800 dp, плотность 1, EN, светлая тема. Запись тестового рендера приложения через Skiko, шаг часов 32 мс и 31,25 кадра/с. Паузы удерживают кадр. Для возвратов использованы RootContent, настоящий стек и редактор с подменой API, для локальных эффектов — рабочие компоненты с управляемыми моделями. В столбце «Проба» показан отдельный эксперимент вне поставляемого кода.

## Записи по сценариям

| ID | Сценарий | Запись |
|---|---|---|
| M01-press | 02 · Действия поста | [Pixel](../../captures/TM-press-01.mp4) · [Desktop до](../../captures/before/M01-press.mp4) · [Desktop после](../../captures/after/M01-press.mp4) |
| M01-error | 02 · Отказ сервера | [Desktop после](../../captures/after/M01-error.mp4) |
| M01-loading | 03 · Ожидание | [Desktop до](../../captures/before/M01-loading.mp4) · [Desktop после](../../captures/after/M01-loading.mp4) · [RU · 160% · тёмная](../../captures/large/M01-loading.mp4) · [Без движения](../../captures/reduced/M01-loading.mp4) |
| M02-server | 01 · Сведения сервера | [Desktop до](../../captures/before/M02-server.mp4) · [Desktop после](../../captures/after/M02-server.mp4) · [RU · 160% · тёмная](../../captures/large/M02-server.mp4) · [Без движения](../../captures/reduced/M02-server.mp4) |
| M02-description | 01 · Описание | [Desktop до](../../captures/before/M02-description.mp4) · [Desktop после](../../captures/after/M02-description.mp4) · [RU · 160% · тёмная](../../captures/large/M02-description.mp4) · [Без движения](../../captures/reduced/M02-description.mp4) |
| M02-section | 10 · Разделы | [Desktop до](../../captures/before/M02-section.mp4) · [Desktop после](../../captures/after/M02-section.mp4) |
| M03-vote | 04 · Результаты | [Pixel](../../captures/TM-vote-01.mp4) · [Desktop до](../../captures/before/M03-vote.mp4) · [Desktop после](../../captures/after/M03-vote.mp4) · [RU · 160% · тёмная](../../captures/large/M03-vote.mp4) · [Без движения](../../captures/reduced/M03-vote.mp4) |
| M03-hidden | 04 · Скрытые итоги | [Pixel](../../captures/TM-hidden-01.mp4) · [Desktop до](../../captures/before/M03-hidden.mp4) · [Desktop после](../../captures/after/M03-hidden.mp4) |
| M04-load | 06 · Первая загрузка | [Desktop до](../../captures/before/M04-load.mp4) · [Desktop после](../../captures/after/M04-load.mp4) |
| M04-insert | 05 · Возврат в Home | [Pixel до](../../captures/TM-before-home-01.mp4) · [Pixel после](../../captures/TM-after-home-01.mp4) · [Desktop до](../../captures/before/M04-insert.mp4) · [Desktop после](../../captures/after/M04-insert.mp4) · [Проба Desktop](../../captures/trial/M04-insert.mp4) |
| M04-reply | 05 · Открытая ветка | [Pixel до](../../captures/TM-before-reply-01.mp4) · [Pixel после](../../captures/TM-after-reply-01.mp4) · [Desktop до](../../captures/before/M04-reply.mp4) · [Desktop после](../../captures/after/M04-reply.mp4) · [Проба Desktop](../../captures/trial/M04-reply.mp4) |
| M04-reply-nested | 05 · Ответ потомку | [Pixel до](../../captures/TM-before-nested-01.mp4) · [Pixel после](../../captures/TM-after-nested-01.mp4) |
| M04-reply-new | 05 · Новая ветка | [Pixel до](../../captures/TM-before-new-01.mp4) · [Pixel после](../../captures/TM-after-new-01.mp4) · [Desktop до](../../captures/before/M04-reply-new.mp4) · [Desktop после](../../captures/after/M04-reply-new.mp4) |
| M04-delete | 06 · Удаление | [Проба Desktop](../../captures/trial/M04-delete.mp4) |
| M04-move | 06 · Смена соседей | [Проба Desktop](../../captures/trial/M04-move.mp4) |
| M05-media | 07 · Первое вложение | [Desktop до](../../captures/before/M05-media.mp4) · [Desktop после](../../captures/after/M05-media.mp4) |
| M05-option | 07 · Вариант опроса | [Desktop до](../../captures/before/M05-option.mp4) · [Desktop после](../../captures/after/M05-option.mp4) |
| M05-warning | 08 · Предупреждение | [Pixel](../../captures/TM-warning-01.mp4) · [Desktop до](../../captures/before/M05-warning.mp4) · [Desktop после](../../captures/after/M05-warning.mp4) · [RU · 160% · тёмная](../../captures/large/M05-warning.mp4) · [Без движения](../../captures/reduced/M05-warning.mp4) |
| M05-translation | 08 · Перевод | [Desktop до](../../captures/before/M05-translation.mp4) · [Desktop после](../../captures/after/M05-translation.mp4) |
| M05-selection | 09 · Выбор запросов | [Desktop до](../../captures/before/M05-selection.mp4) · [Desktop после](../../captures/after/M05-selection.mp4) |
| M05-document | 10 · Документ | [Desktop до](../../captures/before/M05-document.mp4) · [Desktop после](../../captures/after/M05-document.mp4) |
| M06-publish | 12 · Подтверждение | [Pixel до](../../captures/TM-before-home-01.mp4) · [Pixel после](../../captures/TM-after-home-01.mp4) · [Desktop после](../../captures/after/M06-publish.mp4) |
| M07-route | 11 · Ветка | [Pixel](../../captures/TM-route-01.mp4) · [Desktop до](../../captures/before/M07-route.mp4) · [Desktop после](../../captures/after/M07-route.mp4) · [RU · 160% · тёмная](../../captures/large/M07-route.mp4) · [Без движения](../../captures/reduced/M07-route.mp4) |
| M07-cancel | 11 · Отмена | [Pixel](../../captures/TM-cancel-01.mp4) · [Desktop после](../../captures/after/M07-cancel.mp4) |

## Проверки и границы

- Прошли `testDebugUnitTest` (3042, включая 1772 снимка `verifyPaparazziDebug` без изменения эталонов), `detekt`, `assembleDebug`, `:composeApp:compileKotlinDesktop` и Desktop-тесты (840 в compose, 213 в root и 119 в status). Корневой `:koverXmlReport` показывает 96,62% строк (8182 из 8468, по фильтрам проекта без compose и root).
- Целевой прогон охватил 69 Desktop-тестов, включая авторизацию, удержание кнопки, короткий ответ, смену цели, фокус, восстановление чтения, опрос и повтор после ошибки. В RootSessionTest прошли 67 тестов. После независимого ревью исправлены отмена на кнопках подсказок, пропуск проявления при восстановлении маркера и повторная подписка после отказа голосования.
- В изолированной сборке 21 сценарий Desktop и ещё 10 запусков с крупным шрифтом либо уменьшенным движением. Интерактивный возврат через Essenty BackDispatcher доведён до 50% и отменён с проверкой того же экземпляра Thread. Запись системного жеста на Pixel подтверждает сохранение ветки, степень прогресса по записи установить нельзя.
- Визуально проверены светлые и тёмные пары PostCounts, StatusPollSubmission, StatusWarnings, AuthServerDetails. В этих кадрах нет новых наложений и обрезки. [Каталог эталонов](../../shared/compose/src/test/snapshots/images). Эталоны не менялись.
- [Архив плеера и записей](../../captures/Tackle-motion.zip) содержит 69 локальных MP4. Все ролики декодируются, длительность каждого от 5 до 10 с, ZIP проверен. Для просмотра архива распаковать его и открыть index.html.
- Прокрутка на Pixel без screenrecord. В обоих случаях переход к началу, шесть одинаковых вводов вверх и один обратно. В [базе](../../captures/gfx-before.txt) 36 задержанных кадров из 261, в [итоговой сборке](../../captures/gfx-final.txt) 33 из 261. После прогрева в [базе](../../captures/gfx-before-warm.txt) 9 из 301, p95 20 мс и p99 30 мс. В [первом](../../captures/gfx-final-warm.txt), [втором](../../captures/gfx-final-warm2.txt) и [третьем](../../captures/gfx-final-warm3.txt) повторах новой сборки 15/290, 10/295 и 9/298, p95 21/19/17 мс и p99 89/81/69 мс. В новых прогонах p99 выше. Один контрольный прогон, инерция прокрутки и сборка Debug не позволяют установить причину или исключить регрессию. Промежуточные высоты строк в рабочей ленте не применялись.

### Открытые проверки

Нет хоста macOS/Xcode. Для iOS нужны компиляция фреймворка и SwiftUI, возврат и отмена жеста, VoiceOver, изменение Reduce Motion без перезапуска и запись экрана. Для оценки импульса, его силы и задержки нужен физический iPhone. На Android нужна субъективная оценка отклика и TalkBack. Не проверялись API ниже 30 и смена системных настроек на Pixel. Не закрыты все сочетания языка, темы, шрифта и устройства, отдельный ручной проход RTL, IME в форме входа и сравнение Thread → Profile на телефоне. Для оценки производительности повторить парные трассы в сборке для профилирования, сопоставить запросы пагинации и фактические смещения по id. Проверки маркера в автотестах не заменяют этот замер.

## Изменённые файлы

- [build.gradle.kts](../../composeApp/build.gradle.kts) · `composeApp/build.gradle.kts`
- [MainActivity.kt](../../composeApp/src/androidMain/kotlin/com/sedsoftware/tackle/MainActivity.kt) · `composeApp`
- [MainViewController.kt](../../composeApp/src/iosMain/kotlin/MainViewController.kt) · `composeApp`
- [ContentView.swift](../../iosApp/iosApp/ContentView.swift) · `iosApp/iosApp/ContentView.swift`
- [iOSApp.swift](../../iosApp/iosApp/iOSApp.swift) · `iosApp/iosApp/iOSApp.swift`
- [RootComponentFactory.kt](../../shared/component/root/src/androidMain/kotlin/com/sedsoftware/tackle/root/RootComponentFactory.kt) · `shared/component/root`
- [RootComponentDefault.kt](../../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/integration/RootComponentDefault.kt) · `shared/component/root`
- [RootSessionTest.kt](../../shared/component/root/src/commonTest/kotlin/com/sedsoftware/tackle/root/integration/RootSessionTest.kt) · `shared/component/root`
- [RootComponentFactory.kt](../../shared/component/root/src/iosMain/kotlin/com/sedsoftware/tackle/root/RootComponentFactory.kt) · `shared/component/root`
- [StatusComponent.kt](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/StatusComponent.kt) · `shared/component/status`
- [StatusComponentDefault.kt](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/integration/StatusComponentDefault.kt) · `shared/component/status`
- [StatusStore.kt](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/store/StatusStore.kt) · `shared/component/status`
- [StatusStoreProvider.kt](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/store/StatusStoreProvider.kt) · `shared/component/status`
- [StatusPollComponentTest.kt](../../shared/component/status/src/commonTest/kotlin/com/sedsoftware/tackle/main/integration/StatusPollComponentTest.kt) · `shared/component/status`
- [StatusStoreTest.kt](../../shared/component/status/src/commonTest/kotlin/com/sedsoftware/tackle/main/store/StatusStoreTest.kt) · `shared/component/status`
- [LoadingDotsText.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/custom/LoadingDotsText.kt) · `shared/compose`
- [InlineReveal.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/InlineReveal.kt) · `shared/compose`
- [Motion.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/Motion.kt) · `shared/compose`
- [MulberryButton.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/MulberryButton.kt) · `shared/compose`
- [MulberryMenu.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/MulberryMenu.kt) · `shared/compose`
- [PostPress.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/PostPress.kt) · `shared/compose`
- [TackleStatusButton.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/TackleStatusButton.kt) · `shared/compose`
- [AtlasTab.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/icon/AtlasTab.kt) · `shared/compose`
- [StatePlacement.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/state/StatePlacement.kt) · `shared/compose`
- [ComposeExt.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/extension/ComposeExt.kt) · `shared/compose`
- [RootContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/RootContent.kt) · `shared/compose`
- [ScreenAuthorize.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/content/ScreenAuthorize.kt) · `shared/compose`
- [ScreenFailedToConnect.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/content/ScreenFailedToConnect.kt) · `shared/compose`
- [ServerInfo.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/content/ServerInfo.kt) · `shared/compose`
- [EditorContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) · `shared/compose`
- [EditorPollContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/poll/EditorPollContent.kt) · `shared/compose`
- [HomeCreateButton.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeCreateButton.kt) · `shared/compose`
- [Announcements.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/instance/Announcements.kt) · `shared/compose`
- [InstanceContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/instance/InstanceContent.kt) · `shared/compose`
- [AlertRequestsContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/AlertRequestsContent.kt) · `shared/compose`
- [PostMenu.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/PostMenu.kt) · `shared/compose`
- [SpoilerText.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/SpoilerText.kt) · `shared/compose`
- [StatusContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContent.kt) · `shared/compose`
- [StatusContentWrapper.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContentWrapper.kt) · `shared/compose`
- [StatusWarnings.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusWarnings.kt) · `shared/compose`
- [StatusPoll.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusPoll.kt) · `shared/compose`
- [StatusText.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusText.kt) · `shared/compose`
- [StatusListContent.kt](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/StatusListContent.kt) · `shared/compose`
- [ButtonMotionTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ButtonMotionTest.kt) · `shared/compose`
- [FeedStateTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/FeedStateTest.kt) · `shared/compose`
- [InlineMotionTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/InlineMotionTest.kt) · `shared/compose`
- [ServerMotionTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ServerMotionTest.kt) · `shared/compose`
- [StatusLayoutTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/StatusLayoutTest.kt) · `shared/compose`
- [StatusPollTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/StatusPollTest.kt) · `shared/compose`
- [ThreadFocusTest.kt](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ThreadFocusTest.kt) · `shared/compose`
- [Протокол тактильного отклика](motion-haptics.md)
- [Этот отчёт](motion-validation.md)
- [Передача следующей сессии](../mvp-roadmap.md)

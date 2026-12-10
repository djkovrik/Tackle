# Что уже доступно в Tackle

Срез на 10 декабря 2026 года, ревизия `7a95153`. Ниже зафиксированы пути от действий пользователя до их обработчиков в production-коде. Проверка была статической. Доступность на конкретном сервере, обмен OAuth и работа нативных диалогов на устройствах требуют отдельного прогона.

## Экраны и действия

| Сценарий | Что уже подключено | Где заканчивается сценарий |
|---|---|---|
| Вход и повторный запуск | Экран принимает адрес сервера, запрашивает и кеширует его конфигурацию, регистрирует приложение, запускает OAuth, сохраняет токен и проверяет аккаунт. После успешной проверки открывается Home. При ошибке проверки сохранённых данных есть повтор. | Сохраняется одна активная сессия. Кнопка Join Mastodon открывает сайт. Пользовательского выхода и переключателя аккаунтов в текущей навигации нет. [AuthFlowManager][auth] · [AuthStoreProvider][auth-store] · [Настройки сессии][settings] |
| Домашняя и публичные ленты | Home открывает ленту подписок. В Publications есть две выборки, с `local=true` и с `remote=true`. Тег в публикации открывает отдельную ленту. Общий список поддерживает обновление жестом и догрузку через `max_id`. | Вторая публичная выборка содержит удалённые публикации. Ветка `Timeline.List` и сетевой запрос по ID списка уже есть, но экрана выбора или открытия списка нет. [Менеджер лент][feeds] · [Публичные вкладки][public] · [Маршруты][root] |
| Действия с публикацией | Из карточки вызываются добавление в избранное, репост, закладка, отключение уведомлений о ветке и обратные действия. Для своих публикаций доступны закрепление, открепление и удаление. Есть перевод текста, возврат к оригиналу, голосование в опросе, открытие внешней ссылки и отправка ссылки средствами платформы. | Личных списков избранного и закладок пока нет. Для перевода меню сравнивает язык публикации с локалью устройства. Доступность перевода на данном сервере нужно учитывать отдельно. [Меню и операции][status-manager] · [Адаптер REST][status-api] |
| Ветка, ответ, автор | Карточка передаёт `ReplyCalled` и `MentionClicked` родителю. Внешние ссылки и теги уже имеют обработчики. | Root пропускает события ответа и упоминания. Экран ветки и маршрут к профилю автора отсутствуют. Первичный и отложенный POST передают `inReplyToId = null`. [Компонент публикации][status] · [Root][root] · [Запросы публикаций][wire] |
| Новый пост | Кнопка Home открывает редактор. Редактор собирает текст, язык, видимость, предупреждение, медиа или опрос. Есть выбор эмодзи инстанса и подсказки по аккаунтам и тегам. Обычный результат добавляется в Home. | Предупреждение с текстом одновременно выставляет `sensitive=true`. Независимой настройки чувствительности вложений, редактирования опубликованного поста и цитирования в этом сценарии нет. [Сборка запроса][editor] · [Подсказки][editor-manager] · [Адаптер редактора][editor-api] |
| Отложенная публикация | Можно выбрать дату и время отправки. Редактор проверяет интервал и обрабатывает ответ `ScheduledStatus`. После успеха Root закрывает редактор. | **Кнопка отложенных постов в Home вызывает исключение** через `TODO("Open scheduled statuses")`. Нужны загрузка очереди, перенос времени, отмена и проверка перехода из Home. [Кнопка][home-ui] · [Диспетчер событий][root] |
| Медиа | Редактор выбирает файл, проверяет MIME и размер изображения или видео по конфигурации сервера, показывает ход загрузки, даёт повторить её, изменить описание и фокус. В ленте есть раскрытие чувствительных медиа, альтернативный текст, галерея, видео/GIFV и встроенный аудиоплеер. В просмотрщиках изображений и видео подключено сохранение в файл. | У файлов неизвестного типа в карточке обработчики скачивания и отмены пусты. Путь сохранения из просмотрщика существует отдельно. [Загрузка][upload] · [Описание и фокус][details] · [Карточка][card] · [Сохранение][download] |
| Предупреждения и фильтры | Карточка сворачивает пост с предупреждением и может скрыть чувствительное вложение. Маппер переносит результаты серверных фильтров в `Status.filtered`. | Компоненты ленты и карточка не применяют `filtered` при показе. Для пользовательских фильтров нужны и управление правилами, и обработка результата в контексте просмотра. [Маппер][status-map] · [Список][feed-ui] · [Отображение публикации][card-wrapper] |
| Explore, Notifications, Profile | Main создаёт все три вкладки. Каждая отображает текст из статической модели. | Поиск по аккаунтам и хештегам используется редактором. Самостоятельный поиск, содержимое профиля, отношения с аккаунтами и получение уведомлений ещё предстоит связать с этими экранами. [Навигация вкладок][main] · [Explore][explore] · [Notifications][notifications] · [Profile][profile] |

## Платформы, данные и проверка

- Android создаёт `AndroidCodeAuthFlowFactory` и регистрирует Activity. Desktop использует JVM-фабрику и обратный адрес на localhost. На iOS SwiftUI встраивает Compose-контроллер, который создаёт iOS-фабрику OAuth. На Desktop действие «поделиться» копирует ссылку с заголовком в буфер. Для проверки релизной сборки на каждом хосте нужны вход и повторный запуск с сохранённой сессией, выбор файла, публикация, воспроизведение и сохранение медиа. [Android][android] · [Desktop][desktop] · [Буфер обмена][clipboard] · [iOS][ios] · [SwiftUI][swift]
- Схема SQLDelight содержит сведения об инстансе и его эмодзи. Публикации удерживает Store в памяти. Для чтения домашней ленты требуется сеть после холодного запуска. Модель настроек уже хранит идентификаторы OAuth, токен, данные собственного аккаунта и последний выбранный язык. [Схема][db] · [Store ленты][feed-store] · [Настройки][settings]
- Есть поведенческие тесты компонентов, Store и Manager, фикстуры сетевых мапперов и визуальные эталоны. Тесты карточки и Home проверяют отправку событий. Чтобы закрыть ответ, переход в профиль и отложенные посты, нужны проверки приёма этих событий родителем и результата навигации. Основной CI запускает Detekt и `testDebugUnitTest` на Ubuntu. Проверки на сервере, устройствах и Xcode в этом аудите не выполнялись. [Тесты карточки][status-tests] · [Тесты Home][home-tests] · [Сетевые фикстуры][fixtures] · [Основной CI][ci]

[auth]: ../shared/component/auth/src/commonMain/kotlin/com/sedsoftware/tackle/auth/domain/AuthFlowManager.kt
[auth-store]: ../shared/component/auth/src/commonMain/kotlin/com/sedsoftware/tackle/auth/store/AuthStoreProvider.kt
[settings]: ../shared/domain/src/commonMain/kotlin/com/sedsoftware/tackle/domain/api/TackleSettings.kt
[feeds]: ../shared/component/statuslist/src/commonMain/kotlin/com/sedsoftware/tackle/statuslist/domain/StatusListManager.kt
[public]: ../shared/component/tab/publications/src/commonMain/kotlin/com/sedsoftware/tackle/publications/integration/PublicationsTabComponentDefault.kt
[root]: ../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/integration/RootComponentDefault.kt
[status-manager]: ../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/domain/StatusManager.kt
[status-api]: ../shared/component/main/src/commonMain/kotlin/com/sedsoftware/tackle/main/gateway/StatusComponentApi.kt
[status]: ../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/integration/StatusComponentDefault.kt
[wire]: ../shared/network/src/commonMain/kotlin/com/sedsoftware/tackle/network/internal/TackleAuthorizedApi.kt
[editor]: ../shared/component/editor/src/commonMain/kotlin/com/sedsoftware/tackle/editor/integration/EditorComponentDefault.kt
[editor-manager]: ../shared/component/editor/src/commonMain/kotlin/com/sedsoftware/tackle/editor/domain/EditorManager.kt
[editor-api]: ../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/gateway/editor/EditorTabComponentApi.kt
[home-ui]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeTabContent.kt
[upload]: ../shared/component/editor/child/attachments/src/commonMain/kotlin/com/sedsoftware/tackle/editor/attachments/domain/EditorAttachmentsManager.kt
[details]: ../shared/component/editor/child/details/src/commonMain/kotlin/com/sedsoftware/tackle/editor/details/domain/EditorAttachmentDetailsManager.kt
[card]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContent.kt
[download]: ../shared/component/main/child/viewmedia/src/commonMain/kotlin/com/sedsoftware/tackle/main/viewmedia/domain/FileDownloadManager.kt
[status-map]: ../shared/network/src/commonMain/kotlin/com/sedsoftware/tackle/network/mapper/StatusMapper.kt
[feed-ui]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/StatusListContent.kt
[card-wrapper]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContentWrapper.kt
[main]: ../shared/component/main/src/commonMain/kotlin/com/sedsoftware/tackle/main/integration/MainComponentDefault.kt
[explore]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/explore/ExploreTabContent.kt
[notifications]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/NotificationsTabContent.kt
[profile]: ../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileTabContent.kt
[android]: ../composeApp/src/androidMain/kotlin/com/sedsoftware/tackle/MainActivity.kt
[desktop]: ../composeApp/src/desktopMain/kotlin/main.kt
[clipboard]: ../composeApp/src/desktopMain/kotlin/com/sedsoftware/tackle/PlatformToolsFactory.kt
[ios]: ../composeApp/src/iosMain/kotlin/MainViewController.kt
[swift]: ../iosApp/iosApp/ContentView.swift
[db]: ../shared/database/src/commonMain/sqldelight/com/sedsoftware/tackle/database/TackleAppDatabase.sq
[feed-store]: ../shared/component/statuslist/src/commonMain/kotlin/com/sedsoftware/tackle/statuslist/store/StatusListStoreProvider.kt
[status-tests]: ../shared/component/status/src/commonTest/kotlin/com/sedsoftware/tackle/main/integration/StatusComponentTest.kt
[home-tests]: ../shared/component/tab/home/src/commonTest/kotlin/com/sedsoftware/tackle/home/integration/HomeTabComponentTest.kt
[fixtures]: ../shared/network/src/commonTest/resources/responses
[ci]: ../.github/workflows/AnalysisAndTest.yml

# M02.3 · Состояния ленты

[Решения D05.6](../../README.md#d05-6) и [D05.7](../../README.md#d05-7) · [Проверки](../../testing-handoff.md#m02-3) · [Главная до изменения](../M02.2/README.md)

Приёмка открыта. Четырнадцать сцен показаны в обеих темах. В первых шести сценах проверить различие между ожиданием, пустой выдачей и отказом, доступность поиска людей и повтора. Уведомление об обновлении оставляет видимыми посты. Повтор страницы находится под последним постом. Проверки таймера и переходов описаны в передаче на тестирование.

В сценах SnackbarOffline и SnackbarScheduleError проверить, что уведомление оставляет доступной кнопку отправки. У восьми прежних сцен новое имя в Paparazzi начинается с `Candidate`. Здесь для сравнения префикс снят. Исходные файлы сохранены.

| Сцена | До изменения | M02.3 |
|---|---|---|
| HomeFirstLoad | Новая сцена | [Светлая](HomeFirstLoad-light.png) · [Тёмная](HomeFirstLoad-dark.png) |
| HomeEmptyFeed | Новая сцена | [Светлая](HomeEmptyFeed-light.png) · [Тёмная](HomeEmptyFeed-dark.png) |
| HomeFirstFailure | Новая сцена | [Светлая](HomeFirstFailure-light.png) · [Тёмная](HomeFirstFailure-dark.png) |
| HomeRefreshFailure | Новая сцена | [Светлая](HomeRefreshFailure-light.png) · [Тёмная](HomeRefreshFailure-dark.png) |
| HomePageLoading | Новая сцена | [Светлая](HomePageLoading-light.png) · [Тёмная](HomePageLoading-dark.png) |
| HomePageFailure | Новая сцена | [Светлая](HomePageFailure-light.png) · [Тёмная](HomePageFailure-dark.png) |
| SnackbarOffline | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BSnackbarOffline-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BSnackbarOffline-dark%5D.png) | [Светлая](SnackbarOffline-light.png) · [Тёмная](SnackbarOffline-dark.png) |
| SnackbarScheduleError | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BSnackbarScheduleError-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BSnackbarScheduleError-dark%5D.png) | [Светлая](SnackbarScheduleError-light.png) · [Тёмная](SnackbarScheduleError-dark.png) |
| BookmarksRetry | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BBookmarksRetry-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BBookmarksRetry-dark%5D.png) | [Светлая](BookmarksRetry-light.png) · [Тёмная](BookmarksRetry-dark.png) |
| FavouritesEmpty | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BFavouritesEmpty-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BFavouritesEmpty-dark%5D.png) | [Светлая](FavouritesEmpty-light.png) · [Тёмная](FavouritesEmpty-dark.png) |
| ListTimelineEmpty | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BListTimelineEmpty-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BListTimelineEmpty-dark%5D.png) | [Светлая](ListTimelineEmpty-light.png) · [Тёмная](ListTimelineEmpty-dark.png) |
| ProfileMedia | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfileMedia-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfileMedia-dark%5D.png) | [Светлая](ProfileMedia-light.png) · [Тёмная](ProfileMedia-dark.png) |
| ProfilePinned | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfilePinned-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfilePinned-dark%5D.png) | [Светлая](ProfilePinned-light.png) · [Тёмная](ProfilePinned-dark.png) |
| ProfileReplies | [Светлая](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfileReplies-light%5D.png) · [Тёмная](../../../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BProfileReplies-dark%5D.png) | [Светлая](ProfileReplies-light.png) · [Тёмная](ProfileReplies-dark.png) |

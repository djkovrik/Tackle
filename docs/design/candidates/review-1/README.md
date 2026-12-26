# Второе ревью · исправления после первого просмотра

[Открыть сравнение](../../review.html#review-1) · [Все сцены](../../review.html) · [Матрица](../../review-matrix.md) · [Код 362c1907](https://github.com/djkovrik/Tackle/commit/362c19073659e9d9e4cfc3cf0b1ac50b3ed7866a)

В локальном дереве актуальной документации выполни `git lfs pull`, открой `docs/design/review.html` и выбери «Второе ревью». Первыми идут сцены из замечаний. Слева кандидат первого просмотра, справа исправленный. В общем каталоге слева остаётся исходный эталон при его наличии. Смена темы сохраняет страницу. Решение о каждой паре остаётся за Сергеем. Нет автоматической приёмки неизменённых сцен или замены эталонов.

## Что проверить

| Сценарий | Изменение и ожидаемый результат |
|---|---|
| CatalogMulberrySheet160 · D05.4 | В превью убрана фиксированная ширина 320 dp. Мобильная шторка занимает окно от края до края также на ширине свыше 640 dp. На Desktop остаются прежние ограничения шторок и отдельные меню. |
| AlertsRequests, AlertsRequestDetails · D08.59 | «Отклонить» перед «Принять». Каждая строка команд центрирована, включая групповой выбор и перенос при крупном шрифте. Отмена возвращает фокус. |
| ExploreLoading · D08.13–14 | В результатах поиска и разделах «Обзора» индикатор загрузки отстоит от вкладок на 8 dp и от краёв на 16 dp. Вкладки и уже загруженные строки остаются на своих местах. |
| Bookmarks, Favourites, PostCounts, ProfileTaggedPosts, DiscoveryTagRetry, DiscoveryTagTimeline, FilteredStatuses, HashtagTimeline, ListTimeline, ReadingCollapsed · D06.1 | В общей шапке автора «Правки» перед закладкой. Значок и время центрированы в одной колонке с учётом локализованного времени. Без значков ссылка и время выровнены по краю, сохранена цель нажатия от 48 dp. Проверить также раскрытые посты, продвижения, цитаты и ветку. |

## Границы проверки

- Код приложения `362c19073659e9d9e4cfc3cf0b1ac50b3ed7866a`. Для сравнения взят архив PR на 7390c44c (код adce4f57). Это отдельная версия снимков, число шагов осталось 82.
- В обеих темах заново отрисованы 879 пар. По байтам и пикселям изменились 57 пар (114 PNG), совпали 822 пар (1644 PNG). Обычные сцены CatalogFields, CatalogPickers проверены отдельно. Архив теперь содержит 2684 PNG. Все 2570 прежних версий PNG и 438 исходных эталонов совпадают с предыдущими SHA-256.
- В Linux прошли все 2143 Desktop-теста (30 модулей, 810 Compose) и 1228 Android unit-тестов (29 модулей). После разделения тестового класса по замечанию Detekt и уточнения ожидания ответа очереди повторены 57 тестов без ошибок, Detekt прошёл. Код приложения при этом не менялся. Собраны Android Debug с тестовым URL relay и без него, Desktop JAR. Запуск и закрытие Desktop проверены под Xvfb в изолированном профиле. На данных фикстур проверены входы через Root и возврат фокуса. Для шторок проверена ширина при 320 и 840 dp, для запросов — обе темы и RU/EN при 320 dp и 160%. Paparazzi прошёл 1758 проверок кандидатов и 4 обычных. Chromium при 320 px открыл все шесть страниц второго ревью в обеих темах без сброса страницы.
- Использованы локальные образцы и утверждённые решения. Скриншоты не проверяют системные жесты, реальные окна устройств и полную клавиатурную навигацию. Windows, iOS и физический Android на этой ревизии не проверяли. Предыдущие результаты остаются привязаны к прежним сборкам. Визуальная приёмка, DESIGN.3 и RELEASE.3 открыты.

## Изменённые пары

| Сцена | Предыдущая версия | Сейчас |
|---|---|---|
| AlertsRequestDetails | [M09.2 светлая](../M09.2/AlertsRequestDetails-light.png) · [тёмная](../M09.2/AlertsRequestDetails-dark.png) | [светлая](AlertsRequestDetails-light.png) · [тёмная](AlertsRequestDetails-dark.png) |
| AlertsRequests | [M09.2 светлая](../M09.2/AlertsRequests-light.png) · [тёмная](../M09.2/AlertsRequests-dark.png) | [светлая](AlertsRequests-light.png) · [тёмная](AlertsRequests-dark.png) |
| Bookmarks | [M09.2 светлая](../M09.2/Bookmarks-light.png) · [тёмная](../M09.2/Bookmarks-dark.png) | [светлая](Bookmarks-light.png) · [тёмная](Bookmarks-dark.png) |
| CandidateDirectoryLoading | [M05.1 светлая](../M05.1/CandidateDirectoryLoading-light.png) · [тёмная](../M05.1/CandidateDirectoryLoading-dark.png) | [светлая](CandidateDirectoryLoading-light.png) · [тёмная](CandidateDirectoryLoading-dark.png) |
| CandidateRequestPageRetryEn160 | [M09.2 светлая](../M09.2/CandidateRequestPageRetryEn160-light.png) · [тёмная](../M09.2/CandidateRequestPageRetryEn160-dark.png) | [светлая](CandidateRequestPageRetryEn160-light.png) · [тёмная](CandidateRequestPageRetryEn160-dark.png) |
| CandidateRequestPageRetryRu160 | [M09.2 светлая](../M09.2/CandidateRequestPageRetryRu160-light.png) · [тёмная](../M09.2/CandidateRequestPageRetryRu160-dark.png) | [светлая](CandidateRequestPageRetryRu160-light.png) · [тёмная](CandidateRequestPageRetryRu160-dark.png) |
| CandidateRequestQueueEn160 | [M09.2 светлая](../M09.2/CandidateRequestQueueEn160-light.png) · [тёмная](../M09.2/CandidateRequestQueueEn160-dark.png) | [светлая](CandidateRequestQueueEn160-light.png) · [тёмная](CandidateRequestQueueEn160-dark.png) |
| CandidateRequestQueueRu160 | [M09.2 светлая](../M09.2/CandidateRequestQueueRu160-light.png) · [тёмная](../M09.2/CandidateRequestQueueRu160-dark.png) | [светлая](CandidateRequestQueueRu160-light.png) · [тёмная](CandidateRequestQueueRu160-dark.png) |
| CandidateRequestReconcileEn160 | [M09.2 светлая](../M09.2/CandidateRequestReconcileEn160-light.png) · [тёмная](../M09.2/CandidateRequestReconcileEn160-dark.png) | [светлая](CandidateRequestReconcileEn160-light.png) · [тёмная](CandidateRequestReconcileEn160-dark.png) |
| CandidateRequestReconcileRu160 | [M09.2 светлая](../M09.2/CandidateRequestReconcileRu160-light.png) · [тёмная](../M09.2/CandidateRequestReconcileRu160-dark.png) | [светлая](CandidateRequestReconcileRu160-light.png) · [тёмная](CandidateRequestReconcileRu160-dark.png) |
| CandidateRequestSelectedEn160 | [M09.2 светлая](../M09.2/CandidateRequestSelectedEn160-light.png) · [тёмная](../M09.2/CandidateRequestSelectedEn160-dark.png) | [светлая](CandidateRequestSelectedEn160-light.png) · [тёмная](CandidateRequestSelectedEn160-dark.png) |
| CandidateRequestSelectedRu160 | [M09.2 светлая](../M09.2/CandidateRequestSelectedRu160-light.png) · [тёмная](../M09.2/CandidateRequestSelectedRu160-dark.png) | [светлая](CandidateRequestSelectedRu160-light.png) · [тёмная](CandidateRequestSelectedRu160-dark.png) |
| CandidateSectionsMedia | [M06.3 светлая](../M06.3/CandidateSectionsMedia-light.png) · [тёмная](../M06.3/CandidateSectionsMedia-dark.png) | [светлая](CandidateSectionsMedia-light.png) · [тёмная](CandidateSectionsMedia-dark.png) |
| CandidateSectionsPinned | [M06.3 светлая](../M06.3/CandidateSectionsPinned-light.png) · [тёмная](../M06.3/CandidateSectionsPinned-dark.png) | [светлая](CandidateSectionsPinned-light.png) · [тёмная](CandidateSectionsPinned-dark.png) |
| CandidateSectionsPosts | [M06.3 светлая](../M06.3/CandidateSectionsPosts-light.png) · [тёмная](../M06.3/CandidateSectionsPosts-dark.png) | [светлая](CandidateSectionsPosts-light.png) · [тёмная](CandidateSectionsPosts-dark.png) |
| CandidateSectionsReplies | [M06.3 светлая](../M06.3/CandidateSectionsReplies-light.png) · [тёмная](../M06.3/CandidateSectionsReplies-dark.png) | [светлая](CandidateSectionsReplies-light.png) · [тёмная](CandidateSectionsReplies-dark.png) |
| CandidateTagDetailsRetry | [M05.3 светлая](../M05.3/CandidateTagDetailsRetry-light.png) · [тёмная](../M05.3/CandidateTagDetailsRetry-dark.png) | [светлая](CandidateTagDetailsRetry-light.png) · [тёмная](CandidateTagDetailsRetry-dark.png) |
| CandidateTagNoHistory | [M05.3 светлая](../M05.3/CandidateTagNoHistory-light.png) · [тёмная](../M05.3/CandidateTagNoHistory-dark.png) | [светлая](CandidateTagNoHistory-light.png) · [тёмная](CandidateTagNoHistory-dark.png) |
| CatalogMulberrySheet160 | [M01.5 светлая](../M01.5/CatalogMulberrySheet160-light.png) · [тёмная](../M01.5/CatalogMulberrySheet160-dark.png) | [светлая](CatalogMulberrySheet160-light.png) · [тёмная](CatalogMulberrySheet160-dark.png) |
| DiscoveryTagRetry | [M05.3 светлая](../M05.3/DiscoveryTagRetry-light.png) · [тёмная](../M05.3/DiscoveryTagRetry-dark.png) | [светлая](DiscoveryTagRetry-light.png) · [тёмная](DiscoveryTagRetry-dark.png) |
| DiscoveryTagTimeline | [M05.3 светлая](../M05.3/DiscoveryTagTimeline-light.png) · [тёмная](../M05.3/DiscoveryTagTimeline-dark.png) | [светлая](DiscoveryTagTimeline-light.png) · [тёмная](DiscoveryTagTimeline-dark.png) |
| ExploreLoading | [M05.2 светлая](../M05.2/ExploreLoading-light.png) · [тёмная](../M05.2/ExploreLoading-dark.png) | [светлая](ExploreLoading-light.png) · [тёмная](ExploreLoading-dark.png) |
| Favourites | [M09.2 светлая](../M09.2/Favourites-light.png) · [тёмная](../M09.2/Favourites-dark.png) | [светлая](Favourites-light.png) · [тёмная](Favourites-dark.png) |
| FilteredStatuses | [M02.12 светлая](../M02.12/FilteredStatuses-light.png) · [тёмная](../M02.12/FilteredStatuses-dark.png) | [светлая](FilteredStatuses-light.png) · [тёмная](FilteredStatuses-dark.png) |
| HashtagTimeline | [M09.2 светлая](../M09.2/HashtagTimeline-light.png) · [тёмная](../M09.2/HashtagTimeline-dark.png) | [светлая](HashtagTimeline-light.png) · [тёмная](HashtagTimeline-dark.png) |
| HomeBackToReading | [M02.12 светлая](../M02.12/HomeBackToReading-light.png) · [тёмная](../M02.12/HomeBackToReading-dark.png) | [светлая](HomeBackToReading-light.png) · [тёмная](HomeBackToReading-dark.png) |
| HomeIconRail | [M02.12 светлая](../M02.12/HomeIconRail-light.png) · [тёмная](../M02.12/HomeIconRail-dark.png) | [светлая](HomeIconRail-light.png) · [тёмная](HomeIconRail-dark.png) |
| HomeLabelledRail | [M02.12 светлая](../M02.12/HomeLabelledRail-light.png) · [тёмная](../M02.12/HomeLabelledRail-dark.png) | [светлая](HomeLabelledRail-light.png) · [тёмная](HomeLabelledRail-dark.png) |
| HomePageFailure | [M02.12 светлая](../M02.12/HomePageFailure-light.png) · [тёмная](../M02.12/HomePageFailure-dark.png) | [светлая](HomePageFailure-light.png) · [тёмная](HomePageFailure-dark.png) |
| HomePageLoading | [M02.12 светлая](../M02.12/HomePageLoading-light.png) · [тёмная](../M02.12/HomePageLoading-dark.png) | [светлая](HomePageLoading-light.png) · [тёмная](HomePageLoading-dark.png) |
| HomePositionRetry | [M02.12 светлая](../M02.12/HomePositionRetry-light.png) · [тёмная](../M02.12/HomePositionRetry-dark.png) | [светлая](HomePositionRetry-light.png) · [тёмная](HomePositionRetry-dark.png) |
| HomeRefreshFailure | [M02.12 светлая](../M02.12/HomeRefreshFailure-light.png) · [тёмная](../M02.12/HomeRefreshFailure-dark.png) | [светлая](HomeRefreshFailure-light.png) · [тёмная](HomeRefreshFailure-dark.png) |
| HomeTimeline | [M02.12 светлая](../M02.12/HomeTimeline-light.png) · [тёмная](../M02.12/HomeTimeline-dark.png) | [светлая](HomeTimeline-light.png) · [тёмная](HomeTimeline-dark.png) |
| HomeToTop | [M02.12 светлая](../M02.12/HomeToTop-light.png) · [тёмная](../M02.12/HomeToTop-dark.png) | [светлая](HomeToTop-light.png) · [тёмная](HomeToTop-dark.png) |
| ListTimeline | [M05.8 светлая](../M05.8/ListTimeline-light.png) · [тёмная](../M05.8/ListTimeline-dark.png) | [светлая](ListTimeline-light.png) · [тёмная](ListTimeline-dark.png) |
| PostCounts | [M03.1 светлая](../M03.1/PostCounts-light.png) · [тёмная](../M03.1/PostCounts-dark.png) | [светлая](PostCounts-light.png) · [тёмная](PostCounts-dark.png) |
| ProfilePosts | [M09.2 светлая](../M09.2/ProfilePosts-light.png) · [тёмная](../M09.2/ProfilePosts-dark.png) | [светлая](ProfilePosts-light.png) · [тёмная](ProfilePosts-dark.png) |
| ProfileReplies | [M09.2 светлая](../M09.2/ProfileReplies-light.png) · [тёмная](../M09.2/ProfileReplies-dark.png) | [светлая](ProfileReplies-light.png) · [тёмная](ProfileReplies-dark.png) |
| ProfileTaggedPosts | [M09.2 светлая](../M09.2/ProfileTaggedPosts-light.png) · [тёмная](../M09.2/ProfileTaggedPosts-dark.png) | [светлая](ProfileTaggedPosts-light.png) · [тёмная](ProfileTaggedPosts-dark.png) |
| PublicationsFederated | [M02.12 светлая](../M02.12/PublicationsFederated-light.png) · [тёмная](../M02.12/PublicationsFederated-dark.png) | [светлая](PublicationsFederated-light.png) · [тёмная](PublicationsFederated-dark.png) |
| PublicationsLocal | [M02.12 светлая](../M02.12/PublicationsLocal-light.png) · [тёмная](../M02.12/PublicationsLocal-dark.png) | [светлая](PublicationsLocal-light.png) · [тёмная](PublicationsLocal-dark.png) |
| PublicationsRemote | [M02.12 светлая](../M02.12/PublicationsRemote-light.png) · [тёмная](../M02.12/PublicationsRemote-dark.png) | [светлая](PublicationsRemote-light.png) · [тёмная](PublicationsRemote-dark.png) |
| ReadingCollapsed | [M02.12 светлая](../M02.12/ReadingCollapsed-light.png) · [тёмная](../M02.12/ReadingCollapsed-dark.png) | [светлая](ReadingCollapsed-light.png) · [тёмная](ReadingCollapsed-dark.png) |
| ReadingExpanded | [M02.12 светлая](../M02.12/ReadingExpanded-light.png) · [тёмная](../M02.12/ReadingExpanded-dark.png) | [светлая](ReadingExpanded-light.png) · [тёмная](ReadingExpanded-dark.png) |
| StatusBoostedAuthor | [M02.12 светлая](../M02.12/StatusBoostedAuthor-light.png) · [тёмная](../M02.12/StatusBoostedAuthor-dark.png) | [светлая](StatusBoostedAuthor-light.png) · [тёмная](StatusBoostedAuthor-dark.png) |
| StatusImageGallery | [M02.12 светлая](../M02.12/StatusImageGallery-light.png) · [тёмная](../M02.12/StatusImageGallery-dark.png) | [светлая](StatusImageGallery-light.png) · [тёмная](StatusImageGallery-dark.png) |
| StatusImageWithoutPreview | [M02.12 светлая](../M02.12/StatusImageWithoutPreview-light.png) · [тёмная](../M02.12/StatusImageWithoutPreview-dark.png) | [светлая](StatusImageWithoutPreview-light.png) · [тёмная](StatusImageWithoutPreview-dark.png) |
| StatusLinkVariants | [M02.12 светлая](../M02.12/StatusLinkVariants-light.png) · [тёмная](../M02.12/StatusLinkVariants-dark.png) | [светлая](StatusLinkVariants-light.png) · [тёмная](StatusLinkVariants-dark.png) |
| StatusPoll | [M02.12 светлая](../M02.12/StatusPoll-light.png) · [тёмная](../M02.12/StatusPoll-dark.png) | [светлая](StatusPoll-light.png) · [тёмная](StatusPoll-dark.png) |
| StatusPollRefreshing | [M02.12 светлая](../M02.12/StatusPollRefreshing-light.png) · [тёмная](../M02.12/StatusPollRefreshing-dark.png) | [светлая](StatusPollRefreshing-light.png) · [тёмная](StatusPollRefreshing-dark.png) |
| StatusPollResults | [M02.12 светлая](../M02.12/StatusPollResults-light.png) · [тёмная](../M02.12/StatusPollResults-dark.png) | [светлая](StatusPollResults-light.png) · [тёмная](StatusPollResults-dark.png) |
| StatusQuoteAccepted | [M02.12 светлая](../M02.12/StatusQuoteAccepted-light.png) · [тёмная](../M02.12/StatusQuoteAccepted-dark.png) | [светлая](StatusQuoteAccepted-light.png) · [тёмная](StatusQuoteAccepted-dark.png) |
| StatusQuoteRevoked | [M02.12 светлая](../M02.12/StatusQuoteRevoked-light.png) · [тёмная](../M02.12/StatusQuoteRevoked-dark.png) | [светлая](StatusQuoteRevoked-light.png) · [тёмная](StatusQuoteRevoked-dark.png) |
| StatusQuoteUnavailable | [M02.12 светлая](../M02.12/StatusQuoteUnavailable-light.png) · [тёмная](../M02.12/StatusQuoteUnavailable-dark.png) | [светлая](StatusQuoteUnavailable-light.png) · [тёмная](StatusQuoteUnavailable-dark.png) |
| StatusUnknownFiles | [M02.12 светлая](../M02.12/StatusUnknownFiles-light.png) · [тёмная](../M02.12/StatusUnknownFiles-dark.png) | [светлая](StatusUnknownFiles-light.png) · [тёмная](StatusUnknownFiles-dark.png) |
| StatusVideoWithoutPreview | [M02.12 светлая](../M02.12/StatusVideoWithoutPreview-light.png) · [тёмная](../M02.12/StatusVideoWithoutPreview-dark.png) | [светлая](StatusVideoWithoutPreview-light.png) · [тёмная](StatusVideoWithoutPreview-dark.png) |
| ThreadPosts | [M09.2 светлая](../M09.2/ThreadPosts-light.png) · [тёмная](../M09.2/ThreadPosts-dark.png) | [светлая](ThreadPosts-light.png) · [тёмная](ThreadPosts-dark.png) |

<details>
<summary>Без изменений · 822 пар</summary>

AccountProfile, AccountProfileCollections, AccountProfileError, AccountProfileFeaturedTags, Alerts, AlertsDetails,
AlertsEmpty, AlertsError, AlertsPending, AlertsPolicy, AlertsRetry, AlternateTextFifth,
AlternateTextSheet, AlternateTextSparse, AttachmentDetails, AttachmentDetailsLoadFailed, AttachmentDetailsVideoWithoutPreview, AuthConnectionFailed,
AuthLearnMoreSheet, AuthRegistrationApproval, AuthRegistrationClosed, AuthRegistrationInvite, AuthRegistrationOpen, AuthRegistrationPending,
AuthRegistrationWaiting, AuthServerDetails, AuthSignIn, AuthSplash, AuthWaiting, AuthorMenu,
BookmarksEmpty, BookmarksRetry, CandidateAlertRowsLegacyEn160, CandidateAlertRowsLegacyRu160, CandidateAlertRowsMissingEn160, CandidateAlertRowsMissingRu160,
CandidateAlertRowsMixedEn160, CandidateAlertRowsMixedRu160, CandidateAlertRowsNoticesEn160, CandidateAlertRowsNoticesRu160, CandidateAlertRowsParticipantsEn160, CandidateAlertRowsParticipantsRu160,
CandidateAlertRowsWarningEn160, CandidateAlertRowsWarningRu160, CandidateAlertsAllMenuEn160, CandidateAlertsAllMenuRu160, CandidateAlertsClearEn160, CandidateAlertsClearRu160,
CandidateAlertsFeedEn160, CandidateAlertsFeedRu160, CandidateAlertsFilteredMenuEn160, CandidateAlertsFilteredMenuRu160, CandidateAlertsQueuesEn160, CandidateAlertsQueuesRu160,
CandidateAlertsUnknownEn160, CandidateAlertsZeroEn160, CandidateAlternateTextEn160, CandidateAlternateTextLong, CandidateAlternateTextRu160, CandidateAlternateTextVideo,
CandidateAnnouncementsDisabled, CandidateAnnouncementsEmpty, CandidateAnnouncementsEn160, CandidateAnnouncementsLoadError, CandidateAnnouncementsLong, CandidateAnnouncementsRu160,
CandidateAtlasActions, CandidateAttachmentAudioEn160, CandidateAttachmentFocus, CandidateAttachmentLoading, CandidateAttachmentRetryRu160, CandidateAttachmentSaving,
CandidateAudioReady, CandidateAuthBrowserLoginEn160, CandidateAuthBrowserLoginFailed, CandidateAuthBrowserLoginRu160, CandidateAuthBrowserRegistrationEn160, CandidateAuthBrowserRegistrationFailed,
CandidateAuthBrowserRegistrationRu160, CandidateAuthBrowserReopened, CandidateAuthConnectionFailedCompact, CandidateAuthConnectionFailedEn160, CandidateAuthConnectionFailedRu160, CandidateAuthEntryEn160,
CandidateAuthEntryRu160, CandidateAuthHelpEn160, CandidateAuthHelpRu160, CandidateAuthInviteEn160, CandidateAuthInviteRu160, CandidateAuthKeyboardEn160,
CandidateAuthKeyboardRu160, CandidateAuthRetrying, CandidateAuthRetryingCompact, CandidateAuthRetryingEn160, CandidateAuthRetryingRu160, CandidateAuthServerChecking,
CandidateAuthServerCompact, CandidateAuthServerError, CandidateAuthSplashCompact, CandidateAuthSplashEn160, CandidateAuthSplashRu160, CandidateCollectionAddDialog,
CandidateCollectionCheckMember, CandidateCollectionDenied, CandidateCollectionDiscardRu160, CandidateCollectionEdit, CandidateCollectionEditorEn160, CandidateCollectionEditorRu160,
CandidateCollectionKeyboardEn160, CandidateCollectionKeyboardRu160, CandidateCollectionLimits, CandidateCollectionLookupError, CandidateCollectionManageEn160, CandidateCollectionManageRu160,
CandidateCollectionNew, CandidateCollectionPaused, CandidateCollectionPickerEn160, CandidateCollectionPickerPaused, CandidateCollectionPickerRu160, CandidateCollectionSaving,
CandidateCollectionSendError, CandidateCollectionsEmpty, CandidateCollectionsEn160, CandidateCollectionsFeatured, CandidateCollectionsGuest, CandidateCollectionsHidden,
CandidateCollectionsManage, CandidateCollectionsOwner, CandidateCollectionsPageRetry, CandidateCollectionsRu160, CandidateDirectMessageEmptyEn160, CandidateDirectMessageEmptyRu160,
CandidateDirectMessageExpanded, CandidateDirectMessageExpandedEn160, CandidateDirectMessageExpandedRu160, CandidateDirectMessageGroupEn160, CandidateDirectMessageGroupRu160, CandidateDirectMessageInvalidEn160,
CandidateDirectMessageInvalidRu160, CandidateDirectMessageKeyboardEn160, CandidateDirectMessageKeyboardRu160, CandidateDirectMessageRemoved, CandidateDirectMessageRemovedEn160, CandidateDirectMessageRemovedRu160,
CandidateDirectoryEn160, CandidateDirectoryFiltersEn160, CandidateDirectoryFiltersRu160, CandidateDirectoryPageRetry, CandidateDirectoryRetry, CandidateDirectoryRu160,
CandidateDirectoryUnavailable, CandidateDiscoveryActionsEn160, CandidateDiscoveryActionsRu160, CandidateDiscoveryExpired, CandidateDiscoveryHiddenRu160, CandidateDiscoveryPageRetry,
CandidateDiscoveryPostsEn160, CandidateDiscoveryPostsRu160, CandidateDiscoveryUnsupported, CandidateEditDiscardRu160, CandidateEditLimit, CandidateEditMediaRu160,
CandidateEditPollEn160, CandidateEditText, CandidateEditUnavailable, CandidateEditorAudience, CandidateEditorAudienceRu160, CandidateEditorDirectRu160,
CandidateEditorEmojiLimit, CandidateEditorHintsDesktop, CandidateEditorHintsEn160, CandidateEditorHintsRu160, CandidateEditorLanguageEmptyEn160, CandidateEditorLanguageListEn160,
CandidateEditorLanguageRecentRu160, CandidateEditorLanguageSearchRu160, CandidateEditorMissingRecipient, CandidateEditorPolicy, CandidateEditorPolicyEn160, CandidateEditorPollLimit,
CandidateEditorPollNoDuration, CandidateEditorPollRu160, CandidateEditorPollSettingsEn160, CandidateEditorPollSettingsRu160, CandidateEditorQuoteEn160, CandidateEditorQuotePrivate,
CandidateEditorQuoteUnsupported, CandidateEditorScheduleAppliedRu160, CandidateEditorScheduleCalendarEn160, CandidateEditorScheduleErrorEn160, CandidateEditorScheduleRu160, CandidateEditorWarningConfirmEn160,
CandidateEditorWarningEmpty, CandidateEditorWarningRu160, CandidateEmojiEmptyRu160, CandidateEmojiPanelRu160, CandidateEmojiSearchEn160, CandidateEndorsementInputEn160,
CandidateEndorsementInputRu160, CandidateEndorsementRemovalEn160, CandidateEndorsementRemovalRu160, CandidateEndorsementsEn160, CandidateEndorsementsRu160, CandidateExploreEn160,
CandidateExploreRu160, CandidateFeaturedInputEn160, CandidateFeaturedInputRu160, CandidateFeaturedRemovalEn160, CandidateFeaturedRemovalRu160, CandidateFeaturedTagsEn160,
CandidateFeaturedTagsRu160, CandidateFilterCatalogEn160, CandidateFilterCatalogRu160, CandidateFilterDialogEn160, CandidateFilterDialogRu160, CandidateFilterDurationEn160,
CandidateFilterDurationRu160, CandidateFilterKeywordEn160, CandidateFilterKeywordRu160, CandidateFilterListRetryEn160, CandidateFilterListRetryRu160, CandidateFilterNewEn160,
CandidateFilterNewRu160, CandidateFilterNoRulesEn160, CandidateFilterNoRulesRu160, CandidateFilterOpenRetryEn160, CandidateFilterOpenRetryRu160, CandidateFilterPostLinkEn160,
CandidateFilterPostLinkRu160, CandidateFilterPostsEn160, CandidateFilterPostsRu160, CandidateFilterTimedEn160, CandidateFilterTimedRu160, CandidateFilterWordsEn160,
CandidateFilterWordsRu160, CandidateFollowActiveEn160, CandidateFollowActiveRu160, CandidateFollowAllEn160, CandidateFollowCheck, CandidateFollowCodeEn160,
CandidateFollowDiscardEn160, CandidateFollowDropdownEn160, CandidateFollowEmptyEn160, CandidateFollowFailedRu160, CandidateFollowKeyboardRu160, CandidateFollowLanguagesRu160,
CandidateFollowMenuRu160, CandidateFollowOpen, CandidateFollowPrivateRu160, CandidateFollowQueueEmptyEn160, CandidateFollowQueueEmptyRu160, CandidateFollowQueueFailedEn160,
CandidateFollowQueueFailedRu160, CandidateFollowQueueHistoryEmptyEn160, CandidateFollowQueueHistoryEmptyRu160, CandidateFollowQueueHistoryEn160, CandidateFollowQueueHistoryRu160, CandidateFollowQueueInactiveEn160,
CandidateFollowQueueInactiveRu160, CandidateFollowQueueIncomingEn160, CandidateFollowQueueIncomingRu160, CandidateFollowQueueOutcomeEn160, CandidateFollowQueueOutcomeRu160, CandidateFollowQueuePageRetryEn160,
CandidateFollowQueuePageRetryRu160, CandidateFollowQueuePendingEn160, CandidateFollowQueuePendingRu160, CandidateFollowQueueProfileEn160, CandidateFollowQueueProfileRu160, CandidateFollowQueueReadErrorEn160,
CandidateFollowQueueReadErrorRu160, CandidateFollowQueueRejectEn160, CandidateFollowQueueRejectRu160, CandidateFollowQueueUncertainEn160, CandidateFollowQueueUncertainRu160, CandidateFollowRemoteEn160,
CandidateFollowSettingsRu160, CandidateFollowUnfollowEn160, CandidateFollowWithdrawRu160, CandidateFollowedEn160, CandidateFollowedNoHistory, CandidateFollowedRu160,
CandidateFollowerErrorEn160, CandidateFollowerMutualEn160, CandidateFollowerMutualRu160, CandidateImageGallery, CandidateImageGalleryEn160, CandidateImageGalleryHidden,
CandidateImageGalleryMissingAlt, CandidateImageGalleryRu160, CandidateInboxEmptyEn160, CandidateInboxEmptyRu160, CandidateInboxFilteredEn160, CandidateInboxFilteredRu160,
CandidateInboxGroupEn160, CandidateInboxGroupRu160, CandidateInboxLoadErrorEn160, CandidateInboxLoadErrorRu160, CandidateInboxLoadingEn160, CandidateInboxLoadingRu160,
CandidateInboxPageRetryEn160, CandidateInboxPageRetryRu160, CandidateInboxPendingEn160, CandidateInboxPendingRu160, CandidateInboxProtectedEn160, CandidateInboxProtectedRu160,
CandidateInboxReadEn160, CandidateInboxReadRu160, CandidateInboxRemoveEn160, CandidateInboxRemoveRu160, CandidateInstanceDocumentsOpen, CandidateInstanceEn160,
CandidateInstanceFourRules, CandidateInstanceReadErrors, CandidateInstanceRu160, CandidateInstanceThreeRules, CandidateListEditorBlank, CandidateListEditorCheck,
CandidateListEditorDelete, CandidateListEditorDialog, CandidateListEditorDiscard, CandidateListEditorEn160, CandidateListEditorError, CandidateListEditorKeyboardEn160,
CandidateListEditorKeyboardRu160, CandidateListEditorNew, CandidateListEditorReplies, CandidateListEditorRu160, CandidateListEditorSaving, CandidateListEditorTitleOnly,
CandidateListTimelineEn160, CandidateListTimelineRetry, CandidateListTimelineRu160, CandidateListTimelineShortEn160, CandidateListsEn160, CandidateListsLoading,
CandidateListsManage, CandidateListsManageEn160, CandidateListsManageRu160, CandidateListsRu160, CandidateListsUnsupported, CandidateMembersCheckEn160,
CandidateMembersConfirm, CandidateMembersEmpty, CandidateMembersEn160, CandidateMembersError, CandidateMembersFailureRu160, CandidateMembersLoading,
CandidateMembersPageError, CandidateMembersRu160, CandidateNoteDeleteEn160, CandidateNoteDialogEn160, CandidateNoteDiscardRu160, CandidateNoteErrorRu160,
CandidateNoteHiddenEn160, CandidateNoteHiddenRu160, CandidateNoteSheetRu160, CandidatePhotoSingle, CandidatePhotos402, CandidatePhotos411,
CandidatePhotosEn160, CandidatePhotosRu160, CandidatePhotosSix, CandidatePickerCheckRu160, CandidatePickerDialog, CandidatePickerEmpty,
CandidatePickerEn160, CandidatePickerFailureEn160, CandidatePickerLoading, CandidatePickerPendingRu160, CandidatePickerReadError, CandidatePickerRu160,
CandidatePolicyChoicesEn160, CandidatePolicyChoicesRu160, CandidatePolicyDiscardEn160, CandidatePolicyDiscardRu160, CandidatePolicyDraftEn160, CandidatePolicyDraftRu160,
CandidatePolicyLoadingEn160, CandidatePolicyLoadingRu160, CandidatePolicyReadErrorEn160, CandidatePolicyReadErrorRu160, CandidatePolicyReconcileEn160, CandidatePolicyReconcileRu160,
CandidatePolicyRefreshEn160, CandidatePolicyRefreshRu160, CandidatePolicySaveErrorEn160, CandidatePolicySaveErrorRu160, CandidatePolicySavingEn160, CandidatePolicySavingRu160,
CandidatePolicyUnsupportedEn160, CandidatePolicyUnsupportedRu160, CandidatePostEditorAddress, CandidatePostEditorEn160, CandidatePostEditorExact, CandidatePostEditorRu160,
CandidatePostEditorThreshold, CandidatePostEditorUnknown, CandidatePreferencesAccountEn160, CandidatePreferencesAccountRu160, CandidatePreferencesCacheFailed, CandidatePreferencesClearedEn160,
CandidatePreferencesClearedRu160, CandidatePreferencesConfirm, CandidatePreferencesConfirmEn160, CandidatePreferencesConfirmRu160, CandidatePreferencesLoadFailed, CandidatePreferencesRetryEn160,
CandidatePreferencesRetryRu160, CandidateProfileApprovalEn160, CandidateProfileAvatarRu160, CandidateProfileDiscoveryOffEn160, CandidateProfileDiscoveryOnRu160, CandidateProfileDiscoveryUnavailableRu160,
CandidateProfileDiscoveryUnknownEn160, CandidateProfileDiscoveryUnknownRu160, CandidateProfileDiscoveryUnsupportedEn160, CandidateProfileEditorReading, CandidateProfileEditorReloadEn160, CandidateProfileEditorReloadRu160,
CandidateProfileEditorSaving, CandidateProfileEditorWriteEn160, CandidateProfileEditorWriteRu160, CandidateProfileFieldAddRu160, CandidateProfileFieldsEmpty, CandidateProfileFieldsEn160,
CandidateProfileFieldsOverLimit, CandidateProfileFieldsRu160, CandidateProfileHeaderEn160, CandidateProfileLinks, CandidateProfileLinksEn160, CandidateProfileLinksRu160,
CandidateProfileLogoutRu160, CandidateProfileLookupEn160, CandidateProfileLookupRu160, CandidateProfilePhotoDeleteEn160, CandidateProfilePhotoErrorRu160, CandidateProfileReaders,
CandidateProfileTabEn160, CandidateProfileTabRu160, CandidateProfileTagsRu160, CandidatePublicCover, CandidatePublicErrorEn160, CandidatePublicErrorRu160,
CandidatePublicLoading, CandidatePublicMovedEn160, CandidatePublicMovedRu160, CandidatePublicPartial, CandidatePublicPartialEn160, CandidatePublicPartialRu160,
CandidatePublicSkeleton, CandidatePushActiveEn160, CandidatePushActiveRu160, CandidatePushAppBlockedEn160, CandidatePushAppBlockedRu160, CandidatePushChannelBlockedEn160,
CandidatePushChannelBlockedRu160, CandidatePushChannelOffEn160, CandidatePushChannelOffRu160, CandidatePushDirtyEn160, CandidatePushDirtyRu160, CandidatePushDisableEn160,
CandidatePushDisableRu160, CandidatePushDiscardEn160, CandidatePushDiscardRu160, CandidatePushEmptyEn160, CandidatePushEmptyRu160, CandidatePushEnrollErrorEn160,
CandidatePushEnrollErrorRu160, CandidatePushNoneEn160, CandidatePushNoneRu160, CandidatePushPermissionEn160, CandidatePushPermissionRu160, CandidatePushRationaleEn160,
CandidatePushRationaleRu160, CandidatePushReconcileEn160, CandidatePushReconcileRu160, CandidatePushRetryEn160, CandidatePushRetryRu160, CandidatePushSaveErrorEn160,
CandidatePushSaveErrorRu160, CandidatePushSavingEn160, CandidatePushSavingRu160, CandidatePushSetupEn160, CandidatePushSetupRu160, CandidatePushSourceEn160,
CandidatePushSourceRu160, CandidatePushTypesEn160, CandidatePushTypesRu160, CandidatePushUnavailableEn160, CandidatePushUnavailableRu160, CandidatePushUnsupportedEn160,
CandidatePushUnsupportedRu160, CandidateReactionsEn160, CandidateReactionsError, CandidateReactionsLoading, CandidateReactionsPageLoading, CandidateReactionsRu160,
CandidateReportConfirm, CandidateReportConfirmEn160, CandidateReportConfirmRu160, CandidateReportEmptyEn160, CandidateReportEmptyRu160, CandidateReportEvidenceEn160,
CandidateReportEvidenceRu160, CandidateReportExpanded, CandidateReportFormEn160, CandidateReportFormRu160, CandidateReportFromPost, CandidateReportNoOthers,
CandidateReportNoPostsEn160, CandidateReportNoPostsRu160, CandidateReportOpenEn160, CandidateReportOpenRu160, CandidateReportProfile, CandidateReportReadFailedEn160,
CandidateReportReadFailedRu160, CandidateReportRemoved, CandidateReportRetryEn160, CandidateReportRetryRu160, CandidateReportSentEn160, CandidateReportSentRu160,
CandidateReportUnconfirmedEn160, CandidateReportUnconfirmedRu160, CandidateRequestBulkAcceptEn160, CandidateRequestBulkAcceptRu160, CandidateRequestBulkRejectEn160, CandidateRequestBulkRejectRu160,
CandidateRequestPendingEn160, CandidateRequestPendingRu160, CandidateRequestRejectEn160, CandidateRequestRejectRu160, CandidateSafetyBlockAccountEn160, CandidateSafetyBlockAccountRu160,
CandidateSafetyBlockDomainEn160, CandidateSafetyBlockDomainRu160, CandidateSafetyBlockedEn160, CandidateSafetyBlockedRu160, CandidateSafetyCheckEn160, CandidateSafetyCheckRu160,
CandidateSafetyEmpty, CandidateSafetyLoadErrorEn160, CandidateSafetyLoadErrorRu160, CandidateSafetyLocal, CandidateSafetyMutedEn160, CandidateSafetyMutedRu160,
CandidateSafetyPageRetryEn160, CandidateSafetyPageRetryRu160, CandidateSafetyUnknownEn160, CandidateSafetyUnknownRu160, CandidateSafetyUnmuteEn160, CandidateSafetyUnmuteRu160,
CandidateScheduledAppending, CandidateScheduledDetailsEn160, CandidateScheduledDetailsLoading, CandidateScheduledDetailsRetry, CandidateScheduledDetailsRu160, CandidateScheduledDetailsSaving,
CandidateScheduledEn160, CandidateScheduledLoading, CandidateScheduledRu160, CandidateSearchEn160, CandidateSearchOverview, CandidateSearchRail,
CandidateSearchRu160, CandidateSectionsErrorEn160, CandidateSectionsErrorRu160, CandidateSectionsMediaLoading, CandidateSectionsMenuEn160, CandidateSectionsMenuRu160,
CandidateSectionsPinnedEmpty, CandidateSectionsPinnedError, CandidateSectionsRepliesEn160, CandidateSectionsRepliesRu160, CandidateSuggestions, CandidateSuggestionsEmpty,
CandidateTagLongEn160, CandidateTagLongRu160, CandidateTagPageRetry, CandidateVideoEn160, CandidateVideoFailure, CandidateVideoGifv,
CandidateVideoHidden, CandidateVideoLoading, CandidateVideoPaused, CandidateVideoRu160, CandidateWindowCloseDirect, CandidateWindowCloseEditor,
CandidateWindowCloseMultiple, CatalogAttachments, CatalogButtons, CatalogCards, CatalogMulberry, CatalogMulberryButtons,
CatalogMulberryChoices, CatalogMulberryControls160, CatalogMulberryDropdown, CatalogMulberryEmpty, CatalogMulberryFailure160, CatalogMulberryFields,
CatalogMulberryFocus, CatalogMulberryIcons, CatalogMulberryLoading, CatalogMulberryMessages, CatalogMulberryPage160, CatalogMulberrySections,
CatalogMulberryType, CatalogMulberryType130, CatalogMulberryType160, CatalogProgress, CatalogSuggestions, Collections,
CollectionsEditor, CollectionsRequest, CollectionsRevoke, CollectionsUnsupported, DiscoveryDirectory, DiscoveryFollowedTags,
DiscoveryLinkTimeline, DiscoveryLinks, DiscoveryPosts, DiscoverySuggestionsRetry, DiscoveryTags, EditLoadError,
EditLoading, EditMedia, EditPoll, EditPollLocked, EditSaveError, EditSaving,
EmojiPickerSheet, ExploreAccounts, ExploreCollectionResult, ExploreEmptyPosts, ExplorePageRetry, ExploreResults,
ExploreRetry, ExploreTab, FavouritesEmpty, FavouritesRetry, FeaturedTags, FeaturedTagsChangeError,
FeaturedTagsEmpty, FeaturedTagsError, FeaturedTagsSaving, FeaturedTagsSuggestionsError, FilterEditor, FilterKeywordError,
FilterPost, FilterRules, Filters, FollowRequestNotifications, FollowRequests, HistoryEmpty,
HistoryEn160, HistoryError, HistoryLoading, HistoryLong, HistoryRu160, HistorySingle,
HistoryVersions, HistoryWarnings, HomeBackToReading160, HomeEmptyFeed, HomeFirstFailure, HomeFirstLoad,
HomeOverflow100, HomeOverflow99, HomeOverflowZero, HomeRailLargeText, ImageDownloadUnknownSize, ImageDownloaded,
ImageDownloading, ImageViewer, ImageViewerWithoutCaption, Inbox, InboxEditor, InboxEmpty,
InboxError, InboxPageError, InboxRemove, Instance, InstanceAnnouncements, InstanceDocumentsUnavailable,
InstanceReloadError, InstanceWriteError, ListTimelineEmpty, Lists, ListsEditor, ListsEmpty,
ListsError, ListsMembers, ListsMembership, NotificationsTab, PostDelete, PostDeleteFailure,
PostEditor, PostEditorPoll, PostEditorProcessingVideo, PostEditorQuote, PostEditorQuotePolicy, PostEditorReply,
PostEditorScheduled, PostEditorSendingMedia, PostEditorUnfinishedPoll, PostEditorUploadFailed, PostEditorUploadingVideo, Preferences,
PreferencesBusy, PreferencesCleared, PreferencesErrors, ProfileApprovalEnabled, ProfileApprovalLoadError, ProfileApprovalLoading,
ProfileApprovalSaveError, ProfileApprovalSaving, ProfileCollectionConsent, ProfileDiscovery, ProfileEditor, ProfileEditorLoadError,
ProfileEditorSaveError, ProfileEditorSaved, ProfileEditorUnknown, ProfileEndorsements, ProfileEndorsementsChangeError, ProfileEndorsementsEmpty,
ProfileEndorsementsError, ProfileEndorsementsSaving, ProfileFollowError, ProfileFollowSettings, ProfileFollowers, ProfileFollowing,
ProfileLogout, ProfileLookupError, ProfileMedia, ProfileMoved, ProfilePinned, ProfileRequestSent,
ProfileTab, ProfileTaggedPostsEmpty, ProfileTaggedPostsRetry, PublicationsLocal160, PublicationsRemoteEmpty160, PublicationsRemoteRetry,
PushActive, PushBlocked, PushEntry, PushRationale, PushSetup, PushUnavailable,
QuotesBusy, QuotesCheck, QuotesConfirmRevoke, QuotesDropdown, QuotesEmpty, QuotesEn160,
QuotesError, QuotesFiltered, QuotesLimited, QuotesLoading, QuotesOwner, QuotesPageError,
QuotesRetry, QuotesRu160, QuotesSheet, ReactionsBoosts, ReactionsEmpty, ReactionsFavourites,
ReaderMenu, ReportPostMenu, SafetyAccount, SafetyLists, SafetyReport, ScheduledConfirmAfterError,
ScheduledConfirmDelete, ScheduledDetails, ScheduledEmpty, ScheduledError, ScheduledGone, ScheduledInvalidTime,
ScheduledLoadError, ScheduledPageError, ScheduledPosts, ScheduledSaveError, SnackbarOffline, SnackbarScheduleError,
StatusAudio, StatusCardsEn160, StatusCardsRu160, StatusContexts, StatusMediaEn160, StatusMediaRu160,
StatusNarrow160, StatusPhotosFive, StatusPhotosFour, StatusPhotosSeven, StatusPhotosThree, StatusPhotosTwo,
StatusPollChoices, StatusPollClosed, StatusPollEn160, StatusPollHidden, StatusPollOwn, StatusPollRu160,
StatusPollSubmission, StatusPortraitBottom, StatusPortraitCenter, StatusPortraitTop, StatusQuoteStates, StatusWarnings,
StatusWarningsEn160, StatusWarningsRu160, ThreadEn160, ThreadError, ThreadNoVisibleReplies, ThreadRu160,
ThreadUnavailable, TranslationMenu, VideoDownloadUnknownSize, VideoViewer, WindowCloseProfile, WindowCloseSaving.

</details>

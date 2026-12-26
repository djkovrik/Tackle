# DESIGN.3 · Ход реализации

**После M09.3** · [Windows принята по EXE](windows-verification.md). Исторические ограничения ниже сохранены по ревизиям. Следующий этап — [физический Android ↔ Web](local-mastodon-e2e-prompt.md) на 219548be с проверкой затронутых сценариев. [Исправления](candidates/review-2/README.md) не меняют число шагов D09.

**82 из 82 технических шагов. Сергей [утвердил 881 пару снимков](promotion.md).** Упоминания ожидающих утверждения кандидатов ниже относятся к моменту выполнения каждого шага. M01.1–M01.6 ожидают проверки на целевых устройствах. В M01a.1 завершена проверка исходных плееров. Управление аудио M01a.2 реализовано. После пробы M01b.1 реализовано управление видео M01b.2. В M02.1 подключена адаптивная навигация. M02.1a защищает правки профиля при закрытии окна Desktop. В M02.2 подключены меню «Главной» и кнопка создания поста. M02.3 разделяет состояния чтения ленты и повтор сохранения позиции. M02.4 добавляет возврат к началу и отмену перехода. M02.5 сохраняет позиции трёх источников «Публикаций». M02.6 обновляет общую карточку поста. M02.7 обновляет цитаты и внешние ссылки. M02.8 разделяет выбор, отправку голоса и результаты опроса. В M02.9 можно прочитать ALT, оставив фотографии скрытыми. В M02.10 мозаика открывает все оригиналы, а одиночное превью учитывает точку фокуса. M02.11 обновляет превью видео, аудио и файлы. M02.12 завершает реализацию M02 адаптивными счётчиками, меню и подтверждением удаления. В M03.1 обсуждение открывается на выбранном посте и сохраняет место чтения. В M03.2 владелец отзывает цитату независимо от права менять правила. В M03.3 история показывает версии поста в порядке сервера и отдельно скрывает каждую чувствительную версию. M03.4 возвращает фокус и позицию в четырёх списках аккаунтов. В M03.5 описание и сохранение привязаны к конкретной фотографии. В M03.6 просмотр видео из поста использует управление M01b. Повтор обеих строк M01b на трёх хостах открыт. В M03.7 шторка ALT сохраняет исходные номера фото и возвращает фокус к вызвавшей кнопке. В M04.1 редактор показывает адрес автора и сохраняет весь ввод при превышении лимита. В M04.2 добавлены выбор аудитории, правила цитирования и контекст ответа и цитаты. В M04.3 предупреждение и опрос сохраняют введённые данные при отключении в текущем редакторе. В M04.4 добавлены превью вложений и выбор точки фокуса на изображении. В M04.5 панель эмодзи сохраняет категорию, а подсказки заменяют текущий фрагмент целиком. В M04.6 выбор языка публикации сохраняется в истории текущего аккаунта. В M04.7 дата и время добавляются в черновик до отдельной отправки. В M04.8 можно править собственный пост с сохранением вложений и опроса. В M04.9 очередь сгруппирована по местным датам. В M04.10 можно перенести публикацию или отменить её после подтверждения. В M05.1 обновлены разделы обзора и каталог людей. В M05.2 поиск сохраняет место в выдаче при возврате. В M05.3 обновлены списки тегов и шапка ленты тега. В M05.4 разделены действия со ссылкой и обновлены превью постов. В M05.5 обновлены каталог и состав коллекций, в M05.6 — создание и правка, в M05.7 — добавление аккаунта. В M05.8 обновлены каталог списков и лента списка. В M05.9 обновлены редактор списка и экран участников. В M05.10 подключён выбор списков из чужого профиля. В M06.1 сгруппированы действия вкладки профиля. В M06.2 обновлены шапка публичного профиля, переезд и обработка ошибок. В M06.3 в профиль встроены четыре ленты. M06.4 добавляет управление подпиской и выбор языков. В M06.5 доступны личные заметки и удаление подписчика. В M06.6 добавлены знакомые подписчики и теги профиля. В M06.7 редактор различает ошибку записи и сбой последующей загрузки. В M06.8 добавлены предпросмотр снимков и редактирование полей по одной паре. В M06.9 настройку рекомендаций можно изменить в форме и отменить выбор отдельно от прочих правок. В M06.10 добавлены управление рекомендациями по адресу и выбор тегов профиля. В M06.11 обновлены каталог фильтров и просмотр правил. В M06.12 добавлены редакторы фильтра и правил. В M06.13 обновлены списки модерации и управление ограничениями из профиля. В M06.14 обновлены форма жалобы и выбор постов. В M06.15 добавлено подтверждение жалобы. В M06.16 разделены настройки аккаунта и очистка кеша устройства. В M07.1 обновлена навигация в уведомлениях. В M07.2 обновлены строки и группы уведомлений. В M07.3 добавлены решения по запросам уведомлений. В M07.4 обновлены правила уведомлений. В M07.5 обновлены заявки на подписку. В M07.6 обновлены настройки Push на Android. В M07.7 обновлены Входящие. В M07.8 обновлён редактор личного сообщения. В M08.1 обновлены вход и справка о сервере. В M08.2 разделены ожидание входа и регистрация в браузере. В M08.3 обновлены запуск, повтор проверки аккаунта и выход. В M08.4 обновлён обзор сервера. В M08.5 обновлены объявления сервера. В M09.1 сверены маршруты, права команд поста и завершение работы Desktop. В M09.2 проверены потребители, атлас и состав ресурсов сборок. В [M09.3](m09-3.md#results) исправлен состав Desktop runtime, собраны результаты и подготовлен индекс сравнений. Проверка прав на распространение остаётся открытой. Приёмка на устройствах открыта. [Ограничение Desktop](testing-handoff.md#desktop-audio-release) перенесено в RELEASE.2 по согласованию с Сергеем.

[План D09 B](migration.md) · [Решения](decisions.md) · [Дорожная карта](../mvp-roadmap.md) · [Передача на тестирование](testing-handoff.md)

## Исходное состояние

- DESIGN.1 и DESIGN.2 закрыты. База ветки перед реализацией — [5f1033b](https://github.com/djkovrik/Tackle/commit/5f1033b770cf5ea5ecf65107a53af26bcd719994). [438 исходных снимков](https://github.com/djkovrik/Tackle/tree/5f1033b770cf5ea5ecf65107a53af26bcd719994/shared/compose/src/test/snapshots/images) загружены через Git LFS, `git lfs fsck` прошёл. Это 219 пар светлой и тёмной тем. [Каталог](catalog.html) · [Исходные ресурсы](foundations.html) · [Целевой атлас](atlas.html).
- [Матрица хостов](host-baseline.md) содержит результаты DESIGN.1 для [Android](baseline/android/README.md), [Windows после 8158f88](baseline/windows/README.md#recheck) и [iOS](baseline/ios/README.md). Для M01a и M01b учесть [повторную проверку iOS с AVKit](baseline/ios/playback.md). Управление новыми плеерами требует отдельных экспериментов. Для M04.4 проверить доступность удаления нескольких вложений на Android и iOS.
- Подготовка на Linux выполнена с Gradle 8.11.1, JDK 21, инструментарием JDK 17 и Android SDK 35. Проверки Windows, iOS и физических устройств остаются открытыми. Lazyweb недоступен, ссылки на прежние исследования сохранены в [спецификации](README.md).

## Порядок работы

Ссылка в ID ведёт к критериям соответствующего этапа. В колонке «После» указан предыдущий шаг D09 и дополнительные связи. Если проверка влияет на выбор реализации, записать блокер и продолжить независимую работу. Отложенную приёмку вести отдельно в [плане тестирования](testing-handoff.md). Для M09.3 окончательная приёмка и RELEASE.3 остаются следующей сессии.

Для каждого ID дополнять строку результатом, ссылками на файлы и коммит, командами проверок, результатом ревью и ограничениями. В последней колонке связывать сцену с парами до и после и отложенными проверками. Для новой сцены явно отметить отсутствие исходной пары. Рендеры до приёмки считать кандидатами. Прочерк означает отсутствие результата.

| ID | Задача | После | Статус | Изменения и коммит | Проверки, ревью и ограничения | Сравнение и передача |
|---|---|---|---|---|---|---|
| [M01.1](migration-core.md#m01) | Палитра «Шелковица» | DESIGN.1, DESIGN.2 | Реализовано, ожидает тестирования | [9a2d1da](https://github.com/djkovrik/Tackle/commit/9a2d1dabca6a5eca2e62774c9374a47b693a80bb) · [Палитра](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/theme/MulberryTheme.kt) и [подключение](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/theme/TackleTheme.kt) | Сверены 11 значений каждой темы с D01.1 и D01.2. Минимум по девяти парам в каждой теме — 5,99 и 7,63. После ревью исправлен цвет текста цитаты. [Проверки](#m01-1). | [Светлая](candidates/M01.1/CatalogMulberry-light.png) · [Тёмная](candidates/M01.1/CatalogMulberry-dark.png) · [План](testing-handoff.md#дополнения-по-итерациям-design3). Новая сцена. |
| [M01.2](migration-core.md#m01) | Inter, геометрия и шаблон | M01.1 | Реализовано, ожидает тестирования | [1d11701](https://github.com/djkovrik/Tackle/commit/1d1170178b4a3e73ca83275cda9064739af31caf) · [Типографика](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/theme/MulberryTypography.kt) · [Геометрия](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/theme/MulberryGeometry.kt) · [Шаблон](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/layout/TackleScreenLayout.kt) | [Происхождение шрифтов и проверки](#m01-2) | [План](testing-handoff.md#дополнения-по-итерациям-design3) |
| [M01.3](migration-core.md#m01) | Иконки и графика | M01.2 | Реализовано, ожидает тестирования | [2cd5a8e](https://github.com/djkovrik/Tackle/commit/2cd5a8e6e5362c39c59018f7652a0f43df6a0057) · [Атлас и экспорт](atlas-resources.md) | [Проверки](#m01-3) · 51 WebP воспроизведены из исходников. | [Светлая](candidates/M01.3/CatalogMulberryIcons-light.png) · [Тёмная](candidates/M01.3/CatalogMulberryIcons-dark.png) · [План](testing-handoff.md#дополнения-по-итерациям-design3) · новая сцена без исходной пары |
| [M01.4](migration-core.md#m01) | Кнопки, поля и выбор | M01.3 | Реализовано, ожидает тестирования | [22a9f7c](https://github.com/djkovrik/Tackle/commit/22a9f7cb4508121935aa612fa7321a61e48b8ab2) · [Компоненты](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/) | [Проверки](#m01-4) | [План](testing-handoff.md#дополнения-по-итерациям-design3) · пять новых пар |
| [M01.5](migration-core.md#m01) | Меню, шторки и сообщения | M01.4 | Реализовано, ожидает тестирования | [0c8afcb](https://github.com/djkovrik/Tackle/commit/0c8afcbbb11f480612d1b0f803a46c856d66b983) · [Меню](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/MulberryMenu.kt) · [Сообщения](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/control/MulberryMessage.kt) | [Проверки](#m01-5) | [План](testing-handoff.md#дополнения-по-итерациям-design3) · три новые пары |
| [M01.6](migration-core.md#m01) | Состояния загрузки и каталог | M01.5 | Реализовано, ожидает тестирования | [584b5cb](https://github.com/djkovrik/Tackle/commit/584b5cb9d38cba7f87c876f007021addbba9cca6) · [Состояния](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/state/) · [Каталог](mulberry-catalog.md) | [Проверки](#m01-6) | [План](testing-handoff.md#дополнения-по-итерациям-design3) · пять новых пар |
| [M01a.1](migration-core.md#m01a) | Воспроизведение без штатной панели | M01.6 | Проверка завершена | [14edcfb](https://github.com/djkovrik/Tackle/commit/14edcfb051c6d711c8cbbc437cf1813d6cc7202f) · [Стенд](../../tools/m01a1/) | [Протокол](m01a1-results.md) · [Сверка D09](https://github.com/djkovrik/Tackle/blob/651db769329e74096de86d72fafeff45282a6a2f/docs/design/probes/M01a.1/AUDIT.md) | [Ограничения и передача](testing-handoff.md) |
| [M01a.2](migration-core.md#m01a) | Управление аудио | M01a.1 | Реализовано, ожидает тестирования | [80ff745](https://github.com/djkovrik/Tackle/commit/80ff745f6dbae007f3b7594695b926dc2be2394f) · [Общая модель](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AudioPlayback.kt) · [Управление](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AudioControls.kt) | [Проверки и ревью](#m01a-2) | [Пары Linux](#m01a-2) · [Приёмка](testing-handoff.md#desktop-audio-release) |
| [M01b.1](migration-core.md#m01b) | Запуск видео | M01a.2, M01a.1 | Проба завершена | [e7fd126](https://github.com/djkovrik/Tackle/commit/e7fd1262db459f8adff7d52f1b227e23718b1caa) · [Стенд](../../tools/m01b1) · [Протокол](m01b1-probe.md) | [Ревью и измерения](m01b1-probe.md#протокол) | [Кадры](probes/M01b.1) · [Ограничения Windows](m01b1-probe.md#windows) |
| [M01b.2](migration-core.md#m01b) | Управление видео | M01b.1 | Реализовано, ожидает тестирования | [5787832](https://github.com/djkovrik/Tackle/commit/578783299cec6240f050ba619d762d3f6a0e85b9) · [Модель](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/VideoPlayback.kt) · [Панель](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/VideoControls.kt) | [Ревью и проверки](#m01b-2) · [Linux](probes/M01b.2/README.md) | [Пары](#m01b-2) · [Приёмка](testing-handoff.md#m01b-2) |
| [M02.1](migration-core.md#m02) | Адаптивная навигация | M01b.2 | Реализовано, ожидает тестирования | [2064c7e](https://github.com/djkovrik/Tackle/commit/2064c7e50cf1c1f571dd2368fea50e80d66a5bd2) · [Компоновка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/custom/navigation/AdaptiveNavigation.kt) · [Панель](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/custom/navigation/MainRail.kt) | [Ревью и проверки](#m02-1) | [Сравнение](candidates/M02.1/README.md) · [Приёмка](testing-handoff.md#m02-1) |
| [M02.1a](migration-core.md#m02) | Закрытие окна Desktop | M02.1 | Реализовано, ожидает тестирования | [9ed29aa](https://github.com/djkovrik/Tackle/commit/9ed29aa17659b7bf6b673e26c55568f433f54a43) · [Решение](../../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/WindowClose.kt) · [Диалог](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/WindowCloseContent.kt) | [Ревью и проверки](#m02-1a) | [Сценарии](testing-handoff.md#m02-1a) |
| [M02.2](migration-core.md#m02) | Главная | M02.1a | Реализовано, ожидает тестирования | [3fa79fb](https://github.com/djkovrik/Tackle/commit/3fa79fb58b621e0c30688270adf156328ea25839) · [Меню](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeToolbar.kt) · [Создание поста](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeCreateButton.kt) | [Ревью и проверки](#m02-2) | [Сравнение](candidates/M02.2/README.md) · [Приёмка](testing-handoff.md#m02-2) |
| [M02.3](migration-core.md#m02) | Загрузка и повтор | M02.2 | Реализовано, ожидает тестирования | [b76177a](https://github.com/djkovrik/Tackle/commit/b76177a74e902490ce0d44bada40c808451f8b1c) · [Лента](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/StatusListContent.kt) · [Запросы](../../shared/component/statuslist/src/commonMain/kotlin/com/sedsoftware/tackle/statuslist/store/StatusListStoreProvider.kt) | [Ревью и проверки](#m02-3) | [Сравнение](candidates/M02.3/README.md) · [Приёмка](testing-handoff.md#m02-3) |
| [M02.4](migration-core.md#m02) | Возврат к началу | M02.3 | Реализовано, ожидает тестирования | [f480512](https://github.com/djkovrik/Tackle/commit/f48051293ab40a0cf96a0b05cdf5ca3412637882) · [Переход](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeReturn.kt) · [Граница экрана](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/home/HomeViewport.kt) | [Ревью и проверки](#m02-4) | [Сравнение](candidates/M02.4/README.md) · [Приёмка](testing-handoff.md#m02-4) |
| [M02.5](migration-core.md#m02) | Публикации | M02.4 | Реализовано, ожидает тестирования | [0a6a6c0](https://github.com/djkovrik/Tackle/commit/0a6a6c0b226bf96ca0291344eb9d75973006df57) · [Вкладки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/publications/PublicationsTabs.kt) | [Ревью и проверки](#m02-5) | [Сравнение](candidates/M02.5/README.md) · [Приёмка](testing-handoff.md#m02-5) |
| [M02.6](migration-core.md#m02) | Структура поста | M02.5 | Реализовано, ожидает тестирования | [8b48795](https://github.com/djkovrik/Tackle/commit/8b48795debdf341f69ad425e1e76b1616a11c8d0) · [Карточка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContentWrapper.kt) · [Контекст](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusContentLabel.kt) | [Ревью и проверки](#m02-6) | [Сравнение](candidates/M02.6/README.md) · [Приёмка](testing-handoff.md#m02-6) |
| [M02.7](migration-core.md#m02) | Цитаты и ссылки | M02.6 | Реализовано, ожидает тестирования | [59d01bf](https://github.com/djkovrik/Tackle/commit/59d01bf994de719499268b773694ed80fdea2791) · [Цитата](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusQuoteCard.kt) · [Ссылка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusPreviewCard.kt) | [Ревью и проверки](#m02-7) | [Сравнение](candidates/M02.7/README.md) · [Приёмка](testing-handoff.md#m02-7) |
| [M02.8](migration-core.md#m02) | Опрос | M02.7 | Реализовано, ожидает тестирования | [b7cfe93](https://github.com/djkovrik/Tackle/commit/b7cfe93c89d44025a3d3ba7d48a92f2fd0ba7556) · [StatusPoll](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusPoll.kt) | [Ревью и проверки](#m02-8) | [Сравнение](candidates/M02.8/README.md) · [Приёмка](testing-handoff.md#m02-8) |
| [M02.9](migration-core.md#m02) | Предупреждения и ALT | M02.8 | Реализовано, ожидает тестирования | [9f546aa](https://github.com/djkovrik/Tackle/commit/9f546aa1c594cbab0389bedd9bcf29fd0f4b1a94) · [Предупреждения](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusWarnings.kt) | [Ревью и проверки](#m02-9) | [Сравнение](candidates/M02.9/README.md) · [Приёмка](testing-handoff.md#m02-9) |
| [M02.10](migration-core.md#m02) | Фотографии | M02.9 | Реализовано, ожидает тестирования | [2a3f5e3](https://github.com/djkovrik/Tackle/commit/2a3f5e3b85070fda00713962dd8a958fb305b150) · [Мозаика](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/media/StatusAttachmentImageGallery.kt) | [Ревью и проверки](#m02-10) | [Сравнение](candidates/M02.10/README.md) · [Приёмка](testing-handoff.md#m02-10) |
| [M02.11](migration-core.md#m02) | Медиа и файлы | M02.10, M01a | Реализовано, ожидает тестирования | [Вложения](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/StatusAttachment.kt) | [Ревью и проверки](#m02-11) | [Сравнение](candidates/M02.11/README.md) · [Приёмка](testing-handoff.md#m02-11) |
| [M02.12](migration-core.md#m02) | Действия и счётчики | M02.11 | Реализовано, ожидает тестирования | [Действия](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusActionsRow.kt) | [Проверки](#m02-12) | [Сцены](candidates/M02.12/README.md) |
| [M03.1](migration-core.md#m03) | Ветка | M02.12 | Реализовано, ожидает тестирования | [Обсуждение](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/thread/ThreadContent.kt) | [Проверки](#m03-1) | [Сравнение](candidates/M03.1/README.md) · [Приёмка](testing-handoff.md#m03-1) |
| [M03.2](migration-core.md#m03) | Цитаты | M03.1 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/quotes/QuotesContent.kt) | [Ревью](#m03-2) | [Сцены и приёмка](testing-handoff.md#m03-2) |
| [M03.3](migration-core.md#m03) | История | M03.2 | Реализовано, ожидает тестирования | [Хронология](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/history/HistoryContent.kt) | [Проверки](#m03-3) | [Сцены и приёмка](testing-handoff.md#m03-3) |
| [M03.4](migration-core.md#m03) | Реакции | M03.3 | Реализовано, ожидает тестирования | [Строки аккаунтов](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ReactionAccounts.kt) | [Проверки](#m03-4) | [Сцены и приёмка](testing-handoff.md#m03-4) |
| [M03.5](migration-core.md#m03) | Просмотр фото | M03.4 | Реализовано, ожидает тестирования | [Просмотрщик](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/ImageViewerContent.kt) | [Проверки](#m03-5) | [Сцены и приёмка](testing-handoff.md#m03-5) |
| [M03.6](migration-core.md#m03) | Просмотр видео | M03.5, M01b | Реализовано, ожидает тестирования | [Просмотрщик](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/media/VideoViewerContent.kt) | [Проверки](#m03-6) | [Сцены и приёмка](testing-handoff.md#m03-6) |
| [M03.7](migration-core.md#m03) | Описания ALT | M03.6, M02.9 | Реализовано, ожидает тестирования | [Шторка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/alternatetext/AlternateTextSheet.kt) | [Проверки](#m03-7) | [Сцены и приёмка](testing-handoff.md#m03-7) |
| [M04.1](migration-features.md#m04) | Каркас редактора | M03.7 | Реализовано, ожидает тестирования | [Редактор](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) | [Проверки](#m04-1) | [Сцены и приёмка](testing-handoff.md#m04-1) |
| [M04.2](migration-features.md#m04) | Аудитория, ответ и цитата | M04.1 | Реализовано, ожидает тестирования | [Редактор](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) | [Проверки](#m04-2) | [Сцены и приёмка](testing-handoff.md#m04-2) |
| [M04.3](migration-features.md#m04) | Предупреждения и опрос | M04.2 | Реализовано, ожидает тестирования | [Предупреждение](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/warning/EditorWarningContent.kt) · [Опрос](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/poll/EditorPollContent.kt) | [Проверки](#m04-3) | [Сцены и приёмка](testing-handoff.md#m04-3) |
| [M04.4](migration-features.md#m04) | Вложения и детали | M04.3 | Реализовано, ожидает тестирования | [Вложения](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/attachment/EditorAttachmentsContent.kt) · [Детали](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/details/EditorAttachmentDetailsContent.kt) | [Проверки](#m04-4) | [Сцены и приёмка](testing-handoff.md#m04-4) |
| [M04.5](migration-features.md#m04) | Эмодзи и подсказки | M04.4 | Реализовано, ожидает тестирования | [Эмодзи](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/emoji/EditorEmojisContent.kt) · [Подсказки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/content/InputHintSuggestion.kt) | [Проверки](#m04-5) | [Сцены и приёмка](testing-handoff.md#m04-5) |
| [M04.6](migration-features.md#m04) | Язык | M04.5 | Реализовано, ожидает тестирования | [Меню и поиск](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/child/header/content/LanguageSelectorDialog.kt) · [История](../../shared/settings/src/commonMain/kotlin/com/sedsoftware/tackle/settings/internal/TackleSettingsInternal.kt) | [Проверки](#m04-6) | [Сцены и приёмка](testing-handoff.md#m04-6) |
| [M04.7](migration-features.md#m04) | Планирование | M04.6 | Реализовано, ожидает тестирования | [Шторка B](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/content/ScheduleSelector.kt) · [Редактор](../../shared/component/editor/src/commonMain/kotlin/com/sedsoftware/tackle/editor/integration/EditorComponentDefault.kt) | [Проверки](#m04-7) | [Сцены и приёмка](testing-handoff.md#m04-7) |
| [M04.8](migration-features.md#m04) | Правка поста | M04.7 | Реализовано, ожидает тестирования | [Экран B](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditContent.kt) · [Проверка источника](../../shared/component/editor/src/commonMain/kotlin/com/sedsoftware/tackle/editor/domain/EditManager.kt) | [Проверки](#m04-8) | [Сцены и приёмка](testing-handoff.md#m04-8) |
| [M04.9](migration-features.md#m04) | Очередь | M04.8 | Реализовано, ожидает тестирования | [Очередь B](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/scheduled/ScheduledContent.kt) · [Загрузка страниц](../../shared/component/scheduled/src/commonMain/kotlin/com/sedsoftware/tackle/scheduled/store/ScheduledStoreProvider.kt) | [Проверки](#m04-9) | [Сцены и приёмка](testing-handoff.md#m04-9) |
| [M04.10](migration-features.md#m04) | Детали отложенного поста | M04.9, M04.7 | Реализовано, ожидает тестирования | [Детали B](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/scheduled/ScheduledDetailsContent.kt) · [Проверки запросов](../../shared/component/scheduled/src/commonMain/kotlin/com/sedsoftware/tackle/scheduled/store/ScheduledDetailsStoreProvider.kt) | [Проверки](#m04-10) | [Сцены и приёмка](testing-handoff.md#m04-10) |
| [M05.1](migration-features.md#m05) | Обзор | M04.10 | Реализовано, ожидает тестирования | [Обзор](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/explore/ExploreTabContent.kt) · [Каталог](../../shared/component/discover/src/commonMain/kotlin/com/sedsoftware/tackle/discover/discovery/integration/DiscoveryComponentDefault.kt) | [Проверки](#m05-1) | [Сцены и приёмка](testing-handoff.md#m05-1) |
| [M05.2](migration-features.md#m05) | Результаты поиска | M05.1 | Реализовано, ожидает тестирования | [Выдача](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/explore/SearchResults.kt) · [Запросы](../../shared/component/search/src/commonMain/kotlin/com/sedsoftware/tackle/search/store/SearchStoreProvider.kt) | [Проверки](#m05-2) | [Сцены и приёмка](testing-handoff.md#m05-2) |
| [M05.3](migration-features.md#m05) | Теги | M05.2 | Реализовано, ожидает тестирования | [Списки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/TagList.kt) · [Шапка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/TagHeader.kt) | [Проверки](#m05-3) | [Сцены и приёмка](testing-handoff.md#m05-3) |
| [M05.4](migration-features.md#m05) | Популярные ссылки и посты | M05.3 | Реализовано, ожидает тестирования | [Ссылки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/DiscoveryArticle.kt) · [Посты](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/DiscoveryPost.kt) | [Проверки](#m05-4) | [Сцены и приёмка](testing-handoff.md#m05-4) |
| [M05.5](migration-features.md#m05) | Коллекции | M05.4 | Реализовано, ожидает тестирования | [Каталог](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/CollectionsContent.kt) · [Состав](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/CollectionDetail.kt) | [Проверки](#m05-5) | [Сцены и приёмка](testing-handoff.md#m05-5) |
| [M05.6](migration-features.md#m05) | Редактор коллекции | M05.5 | Реализовано, ожидает тестирования | [Форма](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/CollectionEditor.kt) · [Компонент](../../shared/component/discover/src/commonMain/kotlin/com/sedsoftware/tackle/discover/collections/integration/CollectionsComponentDefault.kt) | [Проверки](#m05-6) | [Сцены и приёмка](testing-handoff.md#m05-6) |
| [M05.7](migration-features.md#m05) | Добавление в коллекцию | M05.6 | Реализовано, ожидает тестирования | [Поиск](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/discover/CollectionAccountPicker.kt) · [Компонент](../../shared/component/discover/src/commonMain/kotlin/com/sedsoftware/tackle/discover/collections/integration/CollectionsComponentDefault.kt) | [Проверки](#m05-7) | [Сцены и приёмка](testing-handoff.md#m05-7) |
| [M05.8](migration-features.md#m05) | Списки и лента списка | M05.7 | Реализовано, ожидает тестирования | [Каталог](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/lists/ListsCatalog.kt) · [Лента](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/ListTimelineHeader.kt) | [Проверки](#m05-8) | [Сцены и приёмка](testing-handoff.md#m05-8) |
| [M05.9](migration-features.md#m05) | Редактор списка и участники | M05.8 | Реализовано, ожидает тестирования | [Редактор](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/lists/ListEditor.kt) · [Участники](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/lists/ListMembers.kt) | [Проверки](#m05-9) | [Сцены и приёмка](testing-handoff.md#m05-9) |
| [M05.10](migration-features.md#m05) | Членство в списках | M05.9 | Реализовано, ожидает тестирования | [Выбор списков](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/lists/ListPicker.kt) · [Членство](../../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/domain/ListChanges.kt) | [Проверки](#m05-10) | [Сцены и приёмка](testing-handoff.md#m05-10) |
| [M06.1](migration-features.md#m06) | Вкладка профиля | M05.10 | Реализовано, ожидает тестирования | [Вкладка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileTabContent.kt) · [Действия](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileActions.kt) | [Проверки](#m06-1) | [Сцены и приёмка](testing-handoff.md#m06-1) |
| [M06.2](migration-features.md#m06) | Публичный профиль | M06.1 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/AccountProfileContent.kt) · [Шапка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ProfileHeader.kt) | [Проверки](#m06-2) | [Сцены и приёмка](testing-handoff.md#m06-2) |
| [M06.3](migration-features.md#m06) | Разделы профиля | M06.2, M02, M03 | Реализовано, ожидает тестирования | [Ленты](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ProfileFeed.kt) · [Выбор раздела](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ProfileSections.kt) | [Проверки](#m06-3) | [Сцены и приёмка](testing-handoff.md#m06-3) |
| [M06.4](migration-features.md#m06) | Подписка | M06.3, M05.10 | Реализовано, ожидает тестирования | [Подписка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/FollowControl.kt) · [Языки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/FollowSettings.kt) | [Проверки](#m06-4) | [Сцены и приёмка](testing-handoff.md#m06-4) |
| [M06.5](migration-features.md#m06) | Заметка и удаление подписчика | M06.4 | Реализовано, ожидает тестирования | [Профиль](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/RelationshipActions.kt) · [Заметка и подтверждение](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/RelationshipDetails.kt) | [Проверки](#m06-5) | [Сцены и приёмка](testing-handoff.md#m06-5) |
| [M06.6](migration-features.md#m06) | Знакомые подписчики и теги | M06.5 | Реализовано, ожидает тестирования | [Ссылки профиля](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ProfileLinks.kt) | [Проверки](#m06-6) | [Сцены и приёмка](testing-handoff.md#m06-6) |
| [M06.7](migration-features.md#m06) | Редактор профиля | M06.6 | Реализовано, ожидает тестирования | [Редактор](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileEditorContent.kt) | [Проверки](#m06-7) | [Сцены и приёмка](testing-handoff.md#m06-7) |
| [M06.8](migration-features.md#m06) | Изображения и поля | M06.7 | Реализовано, ожидает тестирования | [Снимки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileImages.kt) · [Поля](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileFields.kt) | [Проверки](#m06-8) | [Сцены и приёмка](testing-handoff.md#m06-8) |
| [M06.9](migration-features.md#m06) | Видимость профиля | M06.8 | Реализовано, ожидает тестирования | [Настройка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/profile/ProfileDiscovery.kt) | [Проверки](#m06-9) | [Сцены и приёмка](testing-handoff.md#m06-9) |
| [M06.10](migration-features.md#m06) | Рекомендации и теги | M06.9, M06.6 | Реализовано, ожидает тестирования | [Рекомендации](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/ReactionsContent.kt) · [Теги](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/reactions/FeaturedTagsContent.kt) | [Проверки](#m06-10) | [Сцены и приёмка](testing-handoff.md#m06-10) |
| [M06.11](migration-features.md#m06) | Фильтры | M06.10 | Реализовано, ожидает тестирования | [Каталог](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/FilterBrowser.kt) · [Правила](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/FilterRules.kt) | [Проверки](#m06-11) | [Сцены и приёмка](testing-handoff.md#m06-11) |
| [M06.12](migration-features.md#m06) | Редактор фильтра | M06.11 | Реализовано, ожидает тестирования | [Фильтр](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/FilterGroupEditor.kt) · [Правило](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/FilterRuleEditor.kt) | [Объём](#m06-12) | [Проверки](testing-handoff.md#m06-12) |
| [M06.13](migration-features.md#m06) | Модерация | M06.12 | Реализовано, ожидает тестирования | [Списки](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ModerationLists.kt) · [Безопасность](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ModerationEvents.kt) | [Объём](#m06-13) | [Проверки](testing-handoff.md#m06-13) |
| [M06.14](migration-features.md#m06) | Жалоба и выбор постов | M06.13 | Реализовано, ожидает тестирования | [Форма](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ModerationContent.kt) · [Выбор постов](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ReportEvidence.kt) | [Объём](#m06-14) | [Проверки](testing-handoff.md#m06-14) |
| [M06.15](migration-features.md#m06) | Подтверждение жалобы | M06.14 | Реализовано, ожидает тестирования | [Диалог](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ReportConfirmation.kt) · [Результат](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/safety/ModerationEvents.kt) | [Объём](#m06-15) | [Проверки](testing-handoff.md#m06-15) |
| [M06.16](migration-features.md#m06) | Настройки | M06.15 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/preferences/PreferencesContent.kt) | [Объём](#m06-16) | [Проверки](testing-handoff.md#m06-16) |
| [M07.1](migration-features.md#m07) | Вкладка уведомлений | M06.16 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/NotificationsTabContent.kt) | [Объём](#m07-1) | [Проверки](testing-handoff.md#m07-1) |
| [M07.2](migration-features.md#m07) | Строки и группы | M07.1, M03, M06 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/AlertRow.kt) | [Объём](#m07-2) | [Проверки](testing-handoff.md#m07-2) |
| [M07.3](migration-features.md#m07) | Действия | M07.2 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/AlertRequestsContent.kt) | [Объём](#m07-3) | [Проверки](testing-handoff.md#m07-3) |
| [M07.4](migration-features.md#m07) | Политика уведомлений | M07.3 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/AlertPolicyContent.kt) | [Объём](#m07-4) | [Проверки](testing-handoff.md#m07-4) |
| [M07.5](migration-features.md#m07) | Заявки | M07.4 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/FollowRequestsContent.kt) | [Объём](#m07-5) | [Проверки](testing-handoff.md#m07-5) |
| [M07.6](migration-features.md#m07) | Push Android | M07.5 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/notifications/PushSettings.kt) | [Объём](#m07-6) | [Проверки](testing-handoff.md#m07-6) |
| [M07.7](migration-features.md#m07) | Входящие | M07.6 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/inbox/InboxContent.kt) | [Объём](#m07-7) | [Проверки](testing-handoff.md#m07-7) |
| [M07.8](migration-features.md#m07) | Личное сообщение | M07.7, M04 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/editor/EditorContent.kt) | [Объём](#m07-8) | [Проверки](testing-handoff.md#m07-8) |
| [M08.1](migration-features.md#m08) | Вход и справка | M07.8 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/content/ScreenAuthorize.kt) | [Объём](#m08-1) | [Проверки](testing-handoff.md#m08-1) |
| [M08.2](migration-features.md#m08) | Браузерная авторизация | M08.1 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/content/ScreenAuthorize.kt) | [Объём](#m08-2) | [Проверки](testing-handoff.md#m08-2) |
| [M08.3](migration-features.md#m08) | Запуск и выход | M08.2, M06.1 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/auth/AuthContent.kt) | [Объём](#m08-3) | [Проверки](testing-handoff.md#m08-3) |
| [M08.4](migration-features.md#m08) | Сервер | M08.3 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/instance/InstanceContent.kt) | [Объём](#m08-4) | [Проверки](testing-handoff.md#m08-4) |
| [M08.5](migration-features.md#m08) | Объявления | M08.4 | Реализовано, ожидает тестирования | [Экран](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/instance/Announcements.kt) | [Объём](#m08-5) | [Проверки](testing-handoff.md#m08-5) |
| [M09.1](migration.md#m09) | Сверка маршрутов | M08.5 | Реализовано, ожидает тестирования | [Матрица](m09-1.md) | [Сравнение](candidates/M09.1/README.md) | [Проверки](testing-handoff.md#m09-1) |
| [M09.2](migration.md#m09) | Очистка и лицензии | M09.1 | Реализовано, ожидает тестирования | [Инвентаризация](m09-2.md) | [Сравнение](candidates/M09.2/README.md) | [Приёмка](testing-handoff.md#m09-2) |
| [M09.3](migration.md#m09) | Проверки и передача | M09.2 | Реализовано, ожидает тестирования | [4bb8ed09](https://github.com/djkovrik/Tackle/commit/4bb8ed0977e4d0849690ad25feed177ce6c0034e) · [Runtime Desktop и индекс](m09-3.md) | [Прогон и замечания ревью](m09-3.md#results). Открыта приёмка M09 | [82 ID](review-matrix.md) · [Сравнения](review.html) · [Передача](testing-handoff.md#m09-3) |

<a id="m01-1"></a>

## M01.1 · Палитра и системное оформление

- [D01.1](README.md#d01-1) и [D01.2](README.md#d01-2). Прежний вход в тему сохраняет оформление экранов. Внутри него `MulberryTheme` подключает новые роли для перенесённого содержимого. На Android 24–25 у светлых значков навигации чёрная подложка. На iOS сохранено системное поведение.
- На Linux прошли `detekt`, `:composeApp:assembleDebug`, `:composeApp:compileKotlinDesktop`, `:shared:compose:compileDebugKotlinAndroid` и [оба теста палитры](../../shared/compose/src/commonTest/kotlin/com/sedsoftware/tackle/compose/designsystem/theme/MulberryThemeTest.kt) в `:shared:compose:desktopTest` и `:shared:compose:testDebugUnitTest`. После независимого ревью проверено, что Material подбирает основной цвет для текста на нейтральной цитате. Запуск `:composeApp:run` в Xvfb открыл экран входа 800 × 600. Skiko переключился на резервный рендерер после ошибки GL.
- [Сцена CatalogMulberry](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryPreview.kt) записана и проверена через Paparazzi на Linux в обеих темах. Видны акцент, нейтральные поверхности, линия цитаты, предупреждение и ошибка с подписями и значками. Старой пары нет. Также прошли четыре сравнения прежних сцен CatalogButtons и CatalogFields. Контрольные суммы 438 исходных PNG не изменились.
- Отложены [проверка Windows](windows-verification.md), смена темы на Android и iOS, системные панели на устройствах и утверждение кандидатов. Двусторонние действия аккаунтов не затронуты.

<a id="m01-2"></a>

## M01.2 · Inter, геометрия и общая компоновка

- [D02.1](README.md#d02-1), [D02.2](README.md#d02-2), [D03.1](README.md#d03-1), [D03.2](README.md#d03-2). Inter 400 и 600 подключены внутри `MulberryTheme`. Старые экраны сохраняют Open Sans. [TackleScreenTemplate](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/layout/TackleScreenTemplate.kt) на этапе M01.2 передавал компоновку общему шаблону с прежней панелью. Актуальные панель, навигация и семантика описаны в [M09.2](m09-2.md).
- Источник — [Inter.ttf](fonts/Inter.ttf), версия 4.001, SHA-256 `29160a80ff49ddcab2c97711247e08b1fab27a484a329ce8b813d820dc559031`. Для каждой насыщенности открыть исходник через `TTFont(path, recalcTimestamp=False)` из fontTools 4.61.1, вызвать `instantiateVariableFont(font, {"opsz": 14, "wght": weight}, updateFontNames=True)` и сохранить полученный статический шрифт. Оба файла воспроизведены побайтно. Проверены русские буквы, включая Ё и ё.
- [Regular](../../shared/compose/src/commonMain/composeResources/font/inter_regular.ttf) · SHA-256 `0b59f6b6fc9e8a9ad8032802d1797c4237d9288a3e7b7661517070627b577060`. [SemiBold](../../shared/compose/src/commonMain/composeResources/font/inter_semibold.ttf) · SHA-256 `b5996a92e34bb74df9080bf429c33cbed0d3b911926659fcf8b8871ac15ca8a4`. [Лицензия в ресурсах](../../shared/compose/src/commonMain/composeResources/files/Inter-OFL.txt) совпадает с [OFL 1.1](fonts/Inter-OFL.txt). После строки авторских прав в этой копии нет объявления Reserved Font Name. Уведомление об авторских правах в метаданных шрифтов сохранено.
- Linux, JDK 21. Прошли `detekt`, `:composeApp:assembleDebug`, `:composeApp:compileKotlinDesktop`, пять тестов Mulberry в `:shared:compose:desktopTest` и четыре в `:shared:compose:testDebugUnitTest`. В APK проверено побайтовое совпадение обоих TTF и лицензии. При запуске через `:composeApp:run` в Xvfb открылся прежний экран входа 800 × 600. Skiko использовал резервный рендерер после ошибки GL.
- Paparazzi записал и повторно проверил восемь кандидатов. Отдельно прошли восемь проверок прежних HomeTimeline, Preferences, AttachmentDetails и CatalogButtons. SHA-256 всех 438 исходных снимков сохранены. [Команды и сценарии](testing-handoff.md#дополнения-по-итерациям-design3).
- В обеих темах при 130% и 160% время переходит на следующую строку, текст поста занимает три строки вместо двух. Видны Ё, ё, латиница, 🌤, 雨, действия и последняя кнопка. Высота от верхнего края аватара до начала панели в PNG составляет около 235, 321 и 363 пикселей соответственно. Одновременно меняются ширина и масштаб. На сцене палитры заголовок стал компактнее, нижняя граница блока ошибки поднялась на 28 пикселей.
- После независимого ревью добавлен [тест Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/MulberrySampleTest.kt). В компоновке имени и текста проверены семейство из ресурсов Inter и веса 600 и 400. В окне 320 × 300 dp при 160% «Открыть» изначально вне видимой области. После прокрутки каждое из трёх действий видно, имеет семантику нажатия и размеры от 48 × 48 dp.
- Кандидаты ожидают визуальной приёмки. Проверка Windows, системной подстановки на устройствах Android и iOS, прокрутки на устройствах и управления с клавиатуры остаётся открытой. Образец статический.

| Сцена | Светлая | Тёмная |
| --- | --- | --- |
| Палитра до Inter | [Светлая](candidates/M01.1/CatalogMulberry-light.png) | [Тёмная](candidates/M01.1/CatalogMulberry-dark.png) |
| Палитра с Inter | [Светлая](candidates/M01.2/CatalogMulberry-light.png) | [Тёмная](candidates/M01.2/CatalogMulberry-dark.png) |
| 360 dp · 100% | [Светлая](candidates/M01.2/CatalogMulberryType-light.png) | [Тёмная](candidates/M01.2/CatalogMulberryType-dark.png) |
| 320 dp · 130% | [Светлая](candidates/M01.2/CatalogMulberryType130-light.png) | [Тёмная](candidates/M01.2/CatalogMulberryType130-dark.png) |
| 320 dp · 160% | [Светлая](candidates/M01.2/CatalogMulberryType160-light.png) | [Тёмная](candidates/M01.2/CatalogMulberryType160-dark.png) |

<a id="m01-3"></a>

## M01.3 · Атлас A2 и «Искра»

- [D04.1](README.md#d04-1), [D04.2](README.md#d04-2), [D04.3](README.md#d04-3). [Карта ресурсов](atlas-resources.md) сопоставляет 57 основных и два активных SVG с 50 масками. Оригиналы сохранены. Экспорт масок и «Искры» воспроизведён из 1d11701, проверены все альфа-каналы и байты в APK. [SHA-256](atlas-resources.sha256).
- Linux, JDK 21. Прошли `detekt`, `:composeApp:assembleDebug`, `:composeApp:compileKotlinDesktop`, девять тестов Mulberry в `:shared:compose:desktopTest` и четыре в `:shared:compose:testDebugUnitTest`. [Тесты Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/MulberryIconsTest.kt) проверяют выбор вкладки при отключённой анимации, три переключателя, обратные действия, размеры целей и отсутствие повторных описаний.
- Paparazzi записал и проверил [светлый](candidates/M01.3/CatalogMulberryIcons-light.png) и [тёмный](candidates/M01.3/CatalogMulberryIcons-dark.png) варианты. На обоих видны арочный проём, одна подложка выбранной вкладки, галочка продвижения, заливки звезды и закладки, прозрачный фон иллюстрации. Визуальная приёмка открыта.
- После независимого ревью проверены стрелки с циклическим переходом, Home и End, синхронный перенос фокуса и выбора. При ширине 240 dp помещаются пять вкладок, при 200 dp последняя доступна через прокрутку с целью от 48 × 48 dp. При смене выбора во время движения индикатор доходит до последней выбранной вкладки. При отключении анимации в образце он на месте за один кадр.
- Отдельно прошли шесть проверок AuthSignIn, HomeTimeline и CatalogButtons. Сверены SHA-256 всех 438 прежних PNG. Штатный запуск `:composeApp:run` в Xvfb показал прежний экран входа 800 × 600. После ошибки GL Skiko выбрал резервный рендерер.
- Для Windows и устройств остаются физическая клавиатура, диктор и системная настройка движения. В M02 подключить навигацию и проверить счётчики и маршруты, в M08.1 проверить «Искру» в шапке входа. Текущие экраны используют прежние значки.

<a id="m01-4"></a>

## M01.4 · Кнопки, поля и выбор

- [D05.1](README.md#d05-1), [D05.2](README.md#d05-2), [D05.3](README.md#d05-3). [Образцы](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) показывают Compact и Regular, поля с контуром, поиск и описание с заливкой, флажки, радиокнопки и переключатели. Прежние экраны продолжают использовать свои виджеты.
- После независимого ревью рамка фокуса толщиной 2 dp отделена от акцентной заливки полосой поверхности 2 dp внутри цели. В [тестах Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/MulberryControlsTest.kt) размер кнопки с переносом сохраняется при фокусе и загрузке. Повторный Enter и касание во время загрузки блокируются. Нажатие на подпись вызывает обработчик один раз. Повторный выбор активной радиокнопки и нажатие на отключённую строку не вызывают обработчик. В поиске Tab переводит фокус на очистку, Enter очищает запрос и возвращает фокус полю.
- Linux, JDK 21. Прошли `detekt`, `:composeApp:assembleDebug`, `:composeApp:compileKotlinDesktop`, 13 тестов Mulberry в `:shared:compose:desktopTest` и четыре в `:shared:compose:testDebugUnitTest`. При исправлении адреса исчезают сообщение и семантическая ошибка. Ввод двух строк в «О себе» сохраняет перевод строки. Прошли восемь проверок прежних CatalogButtons, CatalogFields, CatalogProgress и CatalogPickers. SHA-256 всех 438 исходных PNG сохранены. Штатный запуск `:composeApp:run` показал исходный экран входа 800 × 600 в Xvfb. Skiko перешёл на резервный рендерер после ошибки GL.
- Paparazzi записал и повторно проверил пять пар при ширине 320 dp. В обеих темах при 160% длинные подписи кнопок и переключателя переносятся целиком, пояснение ошибки видно под полем. В паре фокуса верхняя кнопка выделена контрастным контуром, у нижней та же высота без выделения. Приёмка открыта.
- Отдельно проверить Windows, системные клавиатуры Android и iOS, диктор, курсор, изменение масштаба в работающей форме и реальные ответы сервера. Сценарии ввода относятся к тестовым компонентам, перенос на экраны идёт в следующих этапах.

| Сцена | Светлая | Тёмная |
| --- | --- | --- |
| Compact и Regular | [Светлая](candidates/M01.4/CatalogMulberryButtons-light.png) | [Тёмная](candidates/M01.4/CatalogMulberryButtons-dark.png) |
| Поля A и C | [Светлая](candidates/M01.4/CatalogMulberryFields-light.png) | [Тёмная](candidates/M01.4/CatalogMulberryFields-dark.png) |
| Выбор B | [Светлая](candidates/M01.4/CatalogMulberryChoices-light.png) | [Тёмная](candidates/M01.4/CatalogMulberryChoices-dark.png) |
| Форма · 160% | [Светлая](candidates/M01.4/CatalogMulberryControls160-light.png) | [Тёмная](candidates/M01.4/CatalogMulberryControls160-dark.png) |
| Фокус · 160% | [Светлая](candidates/M01.4/CatalogMulberryFocus-light.png) | [Тёмная](candidates/M01.4/CatalogMulberryFocus-dark.png) |

<a id="m01-5"></a>

## M01.5 · Меню, шторки и сообщения

- [D05.4](README.md#d05-4), [D05.5](README.md#d05-5), [D05.6](README.md#d05-6). Desktop выбирает выпадающее меню, Android и iOS — шторку. Команды задаёт владелец. Для повтора нужен явный обработчик. [Статичные образцы](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryMenuPreviews.kt) показывают содержимое без отдельного окна и переходов.
- В приложении RootContent пока использует TackleSnackbar, StatusContentWrapper открывает прежнее меню. В M02.3 подключить сообщения над навигацией и повтор конкретного чтения, сохранить позицию ленты. В M02.12 подключить команды автора и читателя, подтверждения и перевод фокуса при удалении записи. Не повторять отправку публикации при неизвестном результате.
- После независимого ревью шторка резервирует сверху больший из двух отступов — 56 dp и безопасную область окна. Ограничения задаёт окно Material 3. Состояние кнопки локализовано для русского и английского, именованная панель сохраняет самостоятельную семантику команд.
- [Тесты Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/MulberryMenuTest.kt) проверяют открытие, стрелки по кругу, Home, End, Enter, Escape и возврат фокуса ввода к кнопке. Отдельно заданы режим шторки и окно Skiko 320 × 640 при 160%. Уведомление допускает действие только с непустой подписью и обработчиком. В тесте код экрана убирает действие после вызова. За защиту от повторов во время асинхронной операции отвечает владелец.
- Linux, JDK 21. Прошли `detekt`, `:composeApp:assembleDebug`, `:composeApp:compileKotlinDesktop`, 18 тестов Mulberry в `:shared:compose:desktopTest` и четыре в `:shared:compose:testDebugUnitTest`. При 32 командах измерен отступ над ручкой не менее 56 dp, проверены прокрутка к последней команде и закрытие при отзыве команд. Прошли восемь проверок прежних ReaderMenu, AuthorMenu, SnackbarOffline и SnackbarScheduleError. Сверены SHA-256 всех 438 исходных PNG. Штатный запуск `:composeApp:run` в Xvfb открыл прежний экран входа 800 × 600. После ошибки GL Skiko выбрал резервный рендерер.
- Снимки Paparazzi проверены повторно. В обеих темах длинная команда переносится, удаление выделено, сообщение об отсутствии сети показано как ошибка без действия, сохранённые посты — как предупреждение. Повтор есть у ошибки обновления.
- Для проверки на устройствах остаются системный возврат, закрытие касанием вне шторки и жестом, безопасная область и большой шрифт, фокус TalkBack и VoiceOver, озвучивание сообщений. На Windows проверить нативное окно у края экрана, мышь и клавиатуру. Визуальная приёмка открыта.

| Сцена | Светлая | Тёмная |
| --- | --- | --- |
| Меню A | [Светлая](candidates/M01.5/CatalogMulberryDropdown-light.png) | [Тёмная](candidates/M01.5/CatalogMulberryDropdown-dark.png) |
| Шторка C · 160% | [Светлая](candidates/M01.5/CatalogMulberrySheet160-light.png) | [Тёмная](candidates/M01.5/CatalogMulberrySheet160-dark.png) |
| Сообщения B и C | [Светлая](candidates/M01.5/CatalogMulberryMessages-light.png) | [Тёмная](candidates/M01.5/CatalogMulberryMessages-dark.png) |

<a id="m01-6"></a>

## M01.6 · Состояния ленты и каталог

- [D05.7](README.md#d05-7). [Каталог M01](mulberry-catalog.md) связывает образцы с исходниками и парами снимков. В [product-designer](../../.agents/skills/product-designer/SKILL.md#подключение-компонентов) добавлен пример подключения к существующей теме.
- По итогам независимого ревью MulberryLoading и оба компонента повтора требуют непустых подписей. Область liveRegion перенесена с заголовка на причину ошибки. [Четыре теста Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/MulberryStateTest.kt) проверяют в том числе смену длинной английской причины при неизменном заголовке, единственную область объявления, прокрутку до кнопки 48 dp при 320 × 240 dp и 160%, Enter и один вызов обработчика. Это проверка семантики Compose. Озвучивание проверяется отдельно.
- На Linux прошли detekt, :composeApp:assembleDebug, :composeApp:compileKotlinDesktop, 22 теста Mulberry на Desktop и 4 модульных теста Mulberry Android. В пяти новых парах проверены переносы русских подписей, положение кнопки и видимость поста над ошибкой. Снимки остаются кандидатами.
- В M02.3 проверить исключение повторных запросов, сетевые ошибки, поиск людей из ленты подписок, позицию чтения при обновлении и повторе страницы, отсутствие повторного уведомления. Прежние экраны не переведены на новые состояния. Проверка на Windows, системное ограничение анимации и дикторы на устройствах остаются открытыми.
- Paparazzi повторно сверил 36 текущих кандидатов с файлами каталога и 12 исходных снимков (CatalogProgress, ExploreLoading, ListTimelineEmpty, InboxPageError, AlertsError, HomeTimeline в обеих темах). SHA-256 всех 438 исходных PNG совпали. Перед утверждением кандидатов перенести принятые пары в основной набор и убрать соответствующие имена из списка candidates.
- Через :composeApp:run на Linux/Xvfb открылся прежний экран входа 800 × 600. Skiko переключился на резервный рендер после ошибки GL. Приложение завершилось штатно. Учётная запись не использовалась.

<a id="m01a-2"></a>

## M01a.2 · Управление аудио

Общая панель Compose управляет [MediaPlayer](../../shared/compose/src/androidMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AndroidAudio.kt),
[AVPlayer](../../shared/compose/src/iosMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AudioPlayer.kt)
и [JavaFX](../../shared/compose/src/desktopMain/kotlin/com/sedsoftware/tackle/compose/ui/media/FxAudio.kt).
Выбор по типу AUDIO, исходная строка URL сохраняется. Платформенный экземпляр
AudioPlayback хранит единственную активную попытку. Каждому вхождению соответствует
отдельная привязка. До перехода на M02.11 сохранены карточка 132 dp и отступ
8 dp. При интеграции в списки нужны устойчивые ключи вхождений. Видео и GIFV
сохраняют прежние маршруты, проверка управления ими — M01b.

По итогам ревью разделены подтверждённый конец короткой записи и эвристики
неизвестной длительности JavaFX. Точная конечная точка обрабатывается владельцем
без нативного seek. До подтверждения позиции новая перемотка закрыта, поэтому
команда Pause или Resume не вытесняет вторую ожидающую перемотку. Добавлены
проверки запоздалого завершения, смены URL, освобождения и перехода в фон.
Приёмку реальных жестов и совпадения конца с переходом передали на устройства.

- На Linux прошли `:composeApp:desktopJar`, `:composeApp:assembleDebug`, `detekt`,
  `:shared:compose:desktopTest` и `:shared:compose:testDebugUnitTest --tests '*AudioPlaybackTest' --tests '*Mulberry*Test'`.
  На Desktop 105 тестов, включая 13 проверок модели, три проверки панели
  и восемь проверок JavaFX. На Android выполнены 17 модульных тестов, включая те же 13 проверок модели.
  Обычный запуск `:composeApp:run` открыл экран входа и штатно завершился.
  В Xvfb Skiko перешёл на резервный рендер после ошибки GL.
- [iOS Simulator arm64, macOS 15](https://github.com/djkovrik/Tackle/actions/runs/50986463422/job/157406523112).
  В изолированной ветке проверено совпадение исходников с итоговым патчем.
  Успешны `:shared:compose:compileKotlinIosSimulatorArm64`,
  `:shared:compose:compileTestKotlinIosSimulatorArm64` и сборка Debug через
  Xcode без подписи. Приложение и тесты в этом задании не запускались.
- [Предварительные пробы Android и iOS](https://github.com/djkovrik/Tackle/blob/18bf950cddf3456ca60f18c29b7184ec2c4fa84d/tools/m01a2/mobile/README.md)
  показали управление с сигналом в отдельной сессии Android и обработкой
  дорожки iOS. Результаты стендов относятся к прототипам. Физический выход,
  системные прерывания и полный сценарий в продукте проверяются отдельно.
- Paparazzi проверил 12 исходных снимков (AttachmentDetails и его состояния,
  CatalogAttachments, HomeTimeline, EditMedia в обеих темах). Повторная проверка
  36 кандидатов CatalogMulberry прошла. SHA-256 всех 438 исходных PNG совпали.
- В отдельной копии через `tools/m01a1/stage.py desktop` и `:composeApp:run`
  проверена именно продуктовая карточка на синтетических данных. Надпись
  M01a.1 на снимках относится к повторно использованному стенду. Локальный
  сервер вернул один MP3 по всем четырём адресам, включая два с параметрами.
  В Xvfb указателем проверены ручной запуск, пауза, сдвиг ползунка на 06 / 12,
  продолжение и Stop. В окнах по 100 мс через 350 мс после каждого действия
  на изолированном выходе PulseAudio обнаружен тон 440 Гц при Play и Resume,
  на паузе, при перемотке на паузе и после Stop сигнала не было.
  В ленте при запуске второй записи первая вернулась к Play. После Back число
  входов виртуального приёмника снизилось до нуля. У двух записей одинаковый
  тон, поэтому краткое наложение при переключении отдельно не подтверждено.

| Состояние | До | После |
|---|---|---|
| До запуска | [M01a.1](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio0wait.png) | [Карточка](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/tone.png) |
| Воспроизведение | [M01a.1](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio03.png) | [Пауза и остановка](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/play0.png) |
| Пауза | [M01a.1](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio0P2.png) | [До перемотки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/pause0.png) · [После](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/seek0.png) · [Stop](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/stop0.png) |
| Лента | [M01a.1](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/feedstart.png) | [До запуска](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/feed.png) · [Первая запись](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/A.png) · [Вторая](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.2/linux/B.png) |

**Исключение D09.** По согласованию с Сергеем остаточные риски JavaFX при
медленной передаче и неизвестной длительности проверяются [отдельно в RELEASE.2](testing-handoff.md#desktop-audio-release).
Это позволяет продолжить M01b.1. Релизная приёмка и M02.11 остаются открытыми.

<a id="m01b-1"></a>

## M01b.1 · Запуск видео

[Протокол и команды](m01b1-probe.md) · [сопоставление Viewer и Native](m01b1-probe.md#что-сравниваем) · [результат](m01b1-probe.md#вывод-для-m01b2). В ревью выявлена подмена заголовка без смены источника. Подтверждена в текущем Viewer на Linux и Android. Добавлены раздельные сеансы, проверка освобождения и закрытия во время отложенного ответа.

| Хост | Текущий Viewer | Отдельная поверхность |
|---|---|---|
| Android | [Штатная панель](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/android-control/stock.png) | [Compose поверх TextureView](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/android/held.png) |
| iOS | [Повтор MP4](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/ios-control/originalAgain.png) | [Пауза после обновления](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/ios-control/restored.png) |
| Linux | [Старый кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/linux/mismatch.png) | [Сцена JavaFX](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/linux/square.png) |
| Windows Server | [Исходная проверка](m01a1-results.md) | [Пауза](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/windows/held.png) · [Сбой возобновления](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01b.1/windows/resume.png) |

Новых эталонов нет. Техническая проверка ввода позволяет перейти к M01b.2. Отдельно проверить двойное касание и системный значок анализа кадров на iOS, воспроизведение AAC, кадр после перемотки и продолжение на Windows. Рабочие экраны и настройки хостов не менялись.

<a id="m01b-2"></a>

## M01b.2 · Управление видео

- Вход через VideoViewerContent. На Android убрана зависимость от mediaplayer-kmp. Используются MediaPlayer с TextureView и AVPlayer с AVKit на iOS. События на мобильных обрабатывает Compose. На Desktop управление находится в сцене JavaFX. Новый сеанс начинается с выключенным звуком. У GIFV учитывается конечная длительность цикла. Открытие ленты и ALT само по себе не создаёт плеер.
- По ревью устранили расчёт повторных перемоток от устаревшего отсчёта, сбросили незавершённую пару касаний при другой команде и добавили проверку конца по позиции и команде. Пока часы не движутся или ползунок удерживается, таймер не скрывает панель. [На Linux](probes/M01b.2/README.md) исправили перекрытие кнопки звука ползунком и повторили воспроизведение с измерением тона.
- На Linux прошли `:composeApp:desktopJar`, `:composeApp:assembleDebug`, `:composeApp:run`, `detekt`, `:shared:compose:desktopTest` в Xvfb (127 тестов, включая 11 модели, 10 панели и один тест ленты) и `:shared:compose:testDebugUnitTest --tests '*Video*Test' --tests '*AudioPlaybackTest' --tests '*Mulberry*Test'` (28 тестов). Проверены четыре прежних снимка StatusVideoWithoutPreview и AttachmentDetailsVideoWithoutPreview. Четыре новых кандидата совпали при повторном рендере. Все 438 исходных PNG сохранены побайтно. Проверки git diff --check и git lfs fsck прошли.
- [Сборка iOS Simulator](https://github.com/djkovrik/Tackle/actions/runs/51002909020/job/157460070066) на [f20a55a](https://github.com/djkovrik/Tackle/commit/f20a55a14af84238b986e0e4982d3e327317dbc4) отменена до назначения хоста macOS. Сверены деревья iosMain, commonMain, commonTest и gradle. Компиляция и запуск новой версии на iOS не подтверждены. Выполнить сборку на macOS и [проверку на устройствах](testing-handoff.md#m01b-2).

| Сцена | До | Кандидаты |
|---|---|---|
| Просмотр видео | [Светлая](../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BVideoViewer-light%5D.png) · [Тёмная](../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BVideoViewer-dark%5D.png) | [Светлая](candidates/M01b.2/VideoViewer-light.png) · [Тёмная](candidates/M01b.2/VideoViewer-dark.png) |
| Загрузка без известного размера | [Светлая](../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BVideoDownloadUnknownSize-light%5D.png) · [Тёмная](../../shared/compose/src/test/snapshots/images/com.sedsoftware.tackle.compose_ScreenTest_render%5BVideoDownloadUnknownSize-dark%5D.png) | [Светлая](candidates/M01b.2/VideoDownloadUnknownSize-light.png) · [Тёмная](candidates/M01b.2/VideoDownloadUnknownSize-dark.png) |

Это статические состояния с тестовым кадром. Жесты, смена источника, выход и звук проверяются отдельно. Следующий ID — M02.1. M03.6 включает тёмную поверхность просмотра и лист ALT. Приёмка реальных устройств, включая Windows, остаётся открытой.

<a id="m02-1"></a>

## M02.1 · Адаптивная навигация

- [D07.2 C](home-wide.html#C) и [D07.4 B](keyboard-nav.html). Проверены соответствия пяти дочерних экранов, категорий главного экрана и вкладок. Стек Decompose, обработчик выбора, переходы в RootContent и медиаплееры не менялись. Панель и лента шириной до 640 dp центрируются вместе после вычета системных отступов.
- По независимому ревью исправили потерю фокуса при смене нижних вкладок на боковую панель и обратно. Переносится фокус фактической вкладки, даже если выбрана другая. Фокус внутри содержимого сохраняется. В [тестах Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/AdaptiveNavigationTest.kt) проверены оба направления, появление и закрытие подсказки при фокусе и порог с боковым отступом 24 px при плотности 1.
- На смонтированной «Главной» пройдено 599 → 600 → 839 → 840 → 599 dp. На каждом шаге сохранены узел списка, подписка на модель, пост 15 и его смещение. После первой записи маркера новых записей, обновлений и подгрузок при изменении ширины нет. Контрольная прокрутка к концу вызвала подгрузку. В тесте используются локальные компоненты предпросмотра.
- При ширине 960 dp измерены пять подписей. На 100% и 130% панель 208 dp в обоих языках, на 160% для RU остаются значки, для EN помещаются подписи, на 200% в обоих языках панель 72 dp. Отдельно проверена одна слишком длинная строка при обычном размере. Модель системных отступов учитывает максимум нижних 24 px и клавиатуры 200 px. Повторное закрытие клавиатуры на узком экране возвращает вкладки.
- Linux, Xvfb. `:composeApp:desktopJar :composeApp:assembleDebug detekt :shared:compose:desktopTest` прошли. Из 134 тестов Desktop семь проверяют навигацию, включая каждую из пяти ветвей MainContent с локальными данными. Прошли 28 тестов `:shared:compose:testDebugUnitTest --tests "*Video*Test" --tests "*AudioPlaybackTest" --tests "*Mulberry*Test"`. Обычный `:composeApp:run` открыл вход без учётной записи и завершился штатно. Skiko переключился на резервный рендерер после отказа GL.
- В отдельной копии исходников прошли [повторный рендер и проверка](testing-handoff.md#повторный-рендер-каталога-и-экранов) всех 108 случаев видео и навигации, а также `:shared:compose:verifyPaparazziDebug --tests "*ScreenTest*"` для всех 336 случаев вне списка кандидатов.
- [Сравнение 49 исходных и трёх новых сцен в двух темах](candidates/M02.1/README.md). Все 438 исходных файлов сохранены. Четыре повторных рендера видео совпали побайтно с кандидатами M01b.2. Эталоны не утверждались.
- На устройствах остаются [проверки IME, безопасных областей, подсказок, дикторов, реальных переходов и чтения с серверными маркерами](testing-handoff.md#m02-1). Совмещение поиска с шапкой относится к M05. Следующий ID — M02.1a.

<a id="m02-1a"></a>

## M02.1a · Закрытие окна Desktop

- [D08.72 B](desktop-close.html#B). [Окно](../../composeApp/src/desktopMain/kotlin/main.kt) запрашивает решение у корневого компонента. Источником правок остаётся модель редактора профиля. Проверяются сохранённые в стеке вкладки и экраны. Чистый профиль позволяет выйти сразу, в том числе после отката правок. Изменённый профиль требует явного отказа от правок. Смена маршрута или черновика отменяет старое разрешение на выход.
- По независимому ревью устранили наложение двух подтверждений. Перед вопросом о закрытии окна редактор снимает собственное предупреждение с сохранением черновика. Запись и последующее чтение удерживают окно открытым. После завершения выход возможен только по новому запросу.
- [Тесты закрытия](../../shared/component/root/src/commonTest/kotlin/com/sedsoftware/tackle/root/WindowCloseTest.kt) и [корневой сессии](../../shared/component/root/src/commonTest/kotlin/com/sedsoftware/tackle/root/integration/RootSessionTest.kt) охватывают 11 сценариев. Проверены невалидное поле, закрытие с открытым диалогом профиля, вкладка под «Главной», настройки поверх профиля, повторные запросы, отказ записи, повторное чтение после сбоя и уничтожение корня. При повторе чтения зафиксированы три чтения с учётом начального и одна запись.
- Linux, Xvfb. Прошли `:composeApp:assembleDebug :composeApp:desktopJar detekt` и тесты Desktop в модулях `:shared:component:root` (114), `:shared:component:tab:profile` (22), `:shared:compose` (134). Обычный запуск `:composeApp:run` показал вход без аккаунта, окно штатно закрылось через WM_DELETE_WINDOW. Skiko использовал резервный рендерер после отказа GL.
- В отдельной копии приложения открыли Compose Window с настоящими ProfileEditorContent и WindowCloseContent, тестовой моделью профиля и дополнительным полем ввода. Дважды отправили событие AWT WINDOW_CLOSING при уже открытом вопросе профиля. Подтверждение профиля снялось, запрос окна остался один. Escape и затем Enter при новом запросе оставили окно открытым. В тестовом поле сохранились фокус и выделение 1–4. В состоянии записи два запроса оставили сообщение. После успешного ответа окно осталось открытым до следующего запроса, обработчик выхода вызван один раз. Состояния записи здесь задавались вручную, вызовы API подсчитаны отдельно в тестах компонента. При первом запуске этого стенда Skiko аварийно завершился в fontconfig с системным шрифтом дополнительного поля. Прогон выполнен со стилем текста приложения. На Windows отдельно проверить курсор в реальных полях профиля.
- Снимки Paparazzi показывают содержимое панели и сообщение в двух темах. Для нового окна исторических пар нет. Проверены кандидаты `*WindowClose*` и шесть исходных случаев `*StatusVideoWithoutPreview*`, `*AttachmentDetailsVideoWithoutPreview*`, `*CatalogButtons*`. Сохранены все 438 исходных PNG. Визуальная приёмка открыта.

| Состояние | Светлая | Тёмная |
|---|---|---|
| Правки профиля | [Диалог](candidates/M02.1a/WindowCloseProfile-light.png) | [Диалог](candidates/M02.1a/WindowCloseProfile-dark.png) |
| Сохранение | [Сообщение](candidates/M02.1a/WindowCloseSaving-light.png) | [Сообщение](candidates/M02.1a/WindowCloseSaving-dark.png) |

[Проверить на целевом Desktop](testing-handoff.md#m02-1a). Владельцы других форм подключают их в M04–M08. Полная матрица D08.72 относится к M09. Следующий ID — M02.2.

<a id="m02-2"></a>

## M02.2 · Главная

- [D07.1 B](home-overflow.html#B). Шесть команд распределены по трём группам и вызывают прежние методы HomeTabComponent. В приложении нет достоверного итога непрочитанных. Метки 0, 99 и 100 существуют только в [образцах](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/HomeOverflowPreviews.kt). На первом снимке при 160% метка перекрывала троеточие. Для кнопки применён фиксированный размер 12 dp по макету, для строки оставлено масштабирование текста.
- По независимому ревью скрытая кнопка остаётся доступна с клавиатуры и появляется при фокусе. Движение вложенного содержимого без смещения ленты и программное смещение вне инерционной прокрутки не учитываются. В [тестах](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/HomeOverflowTest.kt) проверены свайпы, первые 24 dp, порог 16 dp при смене направления, Tab и Enter после завершения скрытия, возврат к меню и отступы. При нижней системной области 24 px и плотности 1 кнопка отстоит на 16 dp от правого края и вкладок, последняя команда повтора имеет запас не менее 80 dp. Немедленное переключение проверено явным флагом. Тестовая среда Skiko 1.8.2 не поддерживает передачу effectContext для имитации системного масштаба анимации.
- В пяти классах Desktop прошли 39 тестов. HomeOverflowTest — 11, InboxNavigationTest — 4, InstanceNavigationTest — 4, SafetyNavigationTest — 13, AdaptiveNavigationTest — 7. В тесте входящих после отметки о прочтении дождались обновления семантики перед проверкой. В [новом сценарии](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/SafetyNavigationTest.kt) с локальным API переход к запланированным постам и обратно сохраняет строку 47, её смещение и фокус меню. Зафиксирована одна запись маркера 47.
- В отдельном окне Compose Desktop на Linux под Xvfb AWT Robot открыл меню мышью и нажал снаружи. Меню закрылось без вызова команды. Enter снова открыл его, следующий Enter один раз вызвал «Входящие». Использована рабочая панель со счётчиком вызовов в изолированной копии.
- Linux, Xvfb. Прошли `:composeApp:assembleDebug :composeApp:desktopJar detekt :shared:compose:desktopTest` с 146 тестами Desktop. В `:composeApp:run` открылся экран входа, окно закрылось штатно. После отказа GL Skiko использовал резервный рендерер. В отдельной копии `:shared:compose:verifyPaparazziDebug` прошёл для 16 случаев меню и ленты и 24 исходных случаев, включая списки, хэштеги, избранное, закладки, профиль, видео и кнопки.
- [Восемь пар Paparazzi](candidates/M02.2/README.md) включают три новые сцены и пять сопоставлений с M02.1. Все 438 исходных PNG сохранены. Утверждение пар и [проверки на устройствах](testing-handoff.md#m02-2) остаются открыты. Следующий ID — M02.3.

<a id="m02-3"></a>

## M02.3 · Загрузка ленты и повтор чтения

- При первой загрузке показаны три образца постов. Успешная пустая выдача и первый отказ различаются. Из пустой «Главной» можно открыть поиск аккаунтов. Сбой обновления оставляет посты на месте. Сбой следующей страницы даёт повтор под последним постом. Ошибки ленты обрабатываются на месте, завершение сессии по-прежнему обрабатывает Root.
- По независимому ревью автоматическая догрузка приостанавливается при любом отказе чтения. Повтор проверяет идентификатор ошибки и тип запроса. После исчезновения уведомления обновление можно повторить в конце списка. Кнопка восстановления позиции остаётся доступной независимо и использует отдельную команду. «Найти людей» очищает прежний запрос перед выбором аккаунтов, чтобы не отправить его заново.
- [Тесты ленты](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/FeedStateTest.kt) проверяют русский и английский тексты, сохранение индекса 4 и смещения 17 px при обновлении, возврат через сохранённое состояние, таймер и повтор. [Тест навигации](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/SafetyNavigationTest.kt) проверяет переход из «Главной» после поиска постов на локальных данных. При вводе нового текста выбран фильтр аккаунтов.
- В первом прогоне с широким уведомлением сверху два сценария Desktop не прошли. Входящие не приняли второе явное нажатие «Отправить», а после возврата из уведомлений не наблюдалась запись маркера. Проверили те же сценарии с прежним оформлением и с новым сообщением внизу шириной до 600 dp. Итоговые проверки прошли с исходными тестами InboxNavigationTest и AlertsNavigationTest без изменения их ожиданий.
- На Linux под Xvfb прошли `:composeApp:assembleDebug :composeApp:desktopJar detekt` и `desktopTest` для statuslist (50), main (30), tab:home (5), root (114) и shared:compose (151). У tab:explore отдельных тестов нет. Всего 350 тестов. В `:composeApp:run` открылся экран входа, окно закрылось штатно. После отказа GL Skiko использовал резервный рендерер.
- [Сравнение](candidates/M02.3/README.md) включает шесть новых сцен и восемь перенесённых пар. В отдельной копии прошла проверка Paparazzi для 28 кандидатов и выборочно для 16 прежних снимков. Все 438 исходных PNG совпали побайтово. Приёмка изображений, реальные серверы, iOS, Windows, устройства Android, системные отступы, дикторы и время показа с настройками доступности остаются в [передаче на тестирование](testing-handoff.md#m02-3). Следующий ID — M02.4.

<a id="m02-4"></a>

## M02.4 · Возврат к началу

- «Наверх» и повторное нажатие на активную «Главную» используют один локальный переход. Он мгновенный при любом режиме движения, как в [макете C](home-return.html#C). Отмена находит пост по ID в текущем списке и восстанавливает смещение. Удалённый пост не подменяется соседом. При наведении или фокусе отсчёт приостанавливается.
- После независимого ревью переход прерывает предыдущую прокрутку с приоритетом `PreventUserInput`, проверяет текущий ключ и исключает параллельную команду. Блокировка записи маркера сохраняется после отмены и истечения срока до нового ввода со смещением ленты. При фокусе внутри поста верхняя кнопка скрыта. Порог рассчитывается по замерам предшествующих строк для текущего окна. Повторное измерение за пределами видимости ограничивает сам LazyColumn.
- [Тесты Desktop](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/HomeReturnTest.kt) включают прерывание колеса до сохранения позиции, оба перехода, отмену, перекрытие наведения и фокуса, истечение срока, Page Down, повторную прокрутку после смены вкладки и возврат из меню. При высотах строк 100 и 900 px и окне 600 px проверены смещения 499, 500 и 501 px второй строки и изменение размера окна.
- На Linux под Xvfb прошли `:composeApp:assembleDebug :composeApp:desktopJar detekt` и 361 тест Desktop без пропусков. Из них 50 в statuslist, 31 в main, 5 в tab:home, 114 в root, 161 в shared:compose. В `:composeApp:run` после перехода Skiko на резервный рендерер открылся экран входа. Окно закрылось штатно.
- В отдельной копии приложения на синтетической ленте в окне Desktop 400 × 700 колесо привело к посту 45 со смещением 36 px. Реальные события мыши через AWT Robot для кнопки и активной вкладки дважды дали последовательность 45/36 → 64/0 → 45/36. После каждого действия ждали 950 мс. Счётчики вызовов компонента `onPositionChanged` и `onPullToRefresh` за оба перехода и отмены остались нулевыми. Тестовый стенд в приложение не включён.
- Paparazzi подтвердил 34 снимка «Главной» и 16 прежних снимков выборочно. 28 предыдущих кадров «Главной» совпали с M02.2 и M02.3, все 438 исходных PNG сохранены побайтово. [Шесть новых кадров](candidates/M02.4/README.md) ожидают визуальной приёмки. [Проверки на устройствах](testing-handoff.md#m02-4) открыты. Следующий ID — M02.5.

<a id="m02-5"></a>

## M02.5 · Публикации

- [D08.1 B](publications.html#B) · В шапке остались только вкладки. В семантике есть заголовок «Публикации». Полоса учитывает измеренную ширину подписей и показывает выбранную вкладку при смене источника или ширины окна. Переключение свайпом по ленте не добавляли.
- Три дочерних компонента, `Children` и сохранение позиции в `StatusListContent` остались прежними. Для «Все» фильтров нет, для остальных передаётся только `local=true` или `remote=true`. Убрана явная передача `only_media=false`.
- При проверке и независимом ревью обнаружили старое ожидание `only_media=false` в тесте повторной загрузки после изменения настроек безопасности. Исправлены заглушка и три проверки по два вызова каждого источника. Изменение запроса ограничено `Timeline.Public`. [Проверка HTTP](../../shared/network/src/desktopTest/kotlin/com/sedsoftware/tackle/network/internal/TimelineApiTest.kt) сохраняет отдельный случай с явно заданным `false`.
- При первом рендере «Внешние» обрезались в русской локали на 320 dp при масштабе 160%. Для изначально выбранной последней вкладки полоса начинается у правого края в RU и EN. При дальнейших переключениях и изменении размеров учитываются реальные границы каждой вкладки. [Сравнение](candidates/M02.5/README.md) включает 15 пар. В узкой полосе край неактивной вкладки может выходить за экран.
- [Тесты с RootContent](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/PublicationsFeedsTest.kt) использовали синтетический API. У «Все» и «Локальных» пересекаются 23 ID. Запоздалый пустой ответ «Внешних» сохранил узел списка «Все», положение поста 115 и границы соседнего поста 114. На каждый источник пришёлся один запрос. В заполненных списках после возврата сохранились посты 115, 109 и 202 со смещениями 7, 15 и 23 px. Отдельно LibraryApiTest проверяет отказ HTTP 403 и пустой ответ HTTP 200 на локальном сервере.
- При переходе из профиля через #cycling в обсуждение и назад нажатие по тексту поста через `performTouchInput` сохранило смещение 11 px. В первом опыте `performClick` по всей частично видимой карточке выровнял её по верхней границе. На устройствах отдельно проверить мышь и клавиатуру при частично скрытой карточке. У избранного и закладок проверены сохранение позиции через SaveableStateHolder, пустые списки, повтор и удаление последней отметки.
- [Проверки вкладок](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/PublicationsTabsTest.kt) включают русский и английский, ширины 520, 320 и 200 dp, переход от 100% к 160% с уже выбранными «Внешними», семантику заголовка и вкладок, Tab, Shift+Tab, Enter, стрелки, Home и End. В отдельном окне Linux Desktop под Xvfb с русской локалью, шириной 320 dp и масштабом 160% события AWT Robot перевели «Все» → «Локальные» → «Внешние» → «Все». В окне использовался тестовый компонент. Стенд не входит в приложение.
- На Linux прошли `:composeApp:assembleDebug :composeApp:desktopJar detekt` и 378 тестов Desktop без пропусков. Из них 51 в statuslist, 31 в main, 114 в root, 169 в shared:compose и 13 в TimelineApiTest и LibraryApiTest. В tab:publications нет отдельных тестов. В `:composeApp:run` после перехода Skiko на резервный рендерер открылся экран входа, окно закрылось штатно.
- Paparazzi подтвердил 30 кадров кандидатов и выборочно восемь прежних снимков. Все 438 исходных PNG совпали побайтово. Визуальная приёмка, проверка на реальном сервере, дикторы, системные отступы и устройства Android, iOS и Windows остаются в [передаче на тестирование](testing-handoff.md#m02-5). Следующий ID — M02.6.

<a id="m02-6"></a>

## M02.6 · Структура поста

- [D06.1 C](README.md#d06-1) и [D06.11 A/C/R3](README.md#d06-11). Под именем автора расположен адресат ответа, над автором видны продвижение и закрепление. Текст занимает всю ширину под шапкой. Пять действий остаются в одном ряду. При нехватке места точные числа переносятся под значки. Сокращения и обновление меню относятся к M02.12.
- После независимого ревью закрытое предупреждение скрывает адресата даже при однозначном совпадении ID. Проверены обе версии дерева семантики до раскрытия, при раскрытии и после сворачивания. При неоднозначности или отсутствии данных остаётся «Ответ в ветке».
- [Тесты карточки](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/StatusLayoutTest.kt) проверяют переходы из продвижения к автору оригинала и двум одноимённым пользователям, тег без повторного знака #, отдельное действие истории и отчёт об оригинале. Восстановлена обработка касания обычного текста без перехвата ссылок. После возврата из обсуждения на ленте автора по тегу сохранено смещение 11 px.
- При 320, 360 и 412 dp на русском и английском при 100% и 160% проверены границы и переносы длинных адресов и счётчиков вплоть до 2147483647. Исправлено переполнение семизначного счётчика на 320 dp. В прокручиваемой области 320 × 164 dp при 160% Tab раскрывает каждое действие целиком, Enter вызывает его один раз.
- Linux, JDK 21. Прошли Detekt, Android Debug, Desktop JAR, 181 тест Compose (12 в StatusLayoutTest) и 285 тестов компонентов Status, StatusList, Main и Root. В отдельном окне Linux Desktop под Xvfb при 320 dp и 160% ввод через AWT Robot последовательно активировал карточку, автора, тег, упоминание, URL и пять действий. Использованы синтетические данные и обработчики. Через `:composeApp:run` открыто и закрыто окно входа без авторизации. В Xvfb Skiko переключился на резервный рендерер после ошибки создания контекста GL.
- Paparazzi сверил 248 кадров кандидатов и 278 оставшихся исходных кадров. Полный прогон выявил пропущенную пару CatalogProgress с изменённым в M02.3 индикатором пагинации. Она выделена в кандидаты. Все 438 исходных PNG сохранены. [44 пары для сравнения](candidates/M02.6/README.md) ожидают решения по внешнему виду.
- Проверка с реальным сервером, Windows, Android и iOS на устройствах, экранные дикторы и визуальная приёмка остаются в [передаче на тестирование](testing-handoff.md#m02-6).

<a id="m02-7"></a>

## M02.7 · Цитаты и ссылки

- [D06.2 B2](README.md#d06-2) и [D06.9 B](README.md#d06-9). В цитате аватар 24 dp и адаптивная шапка, текст до четырёх строк, вложение обозначено одной строкой. Нажатие открывает оригинал. Карточка ссылки показывает домен и до трёх строк заголовка. Без обложки 80 dp текст использует всю ширину.
- После независимого ревью [общая проверка адресов](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/model/PreviewDestination.kt) применяется при отображении и перед передачей ссылки платформе. Абсолютные HTTP(S) адреса передаются без замены схемы, порта, пути, параметров и фрагмента. Для поддержанных адресов без схемы добавляется HTTPS. Нормализация адресов учётных записей не менялась. Проверены IDN, IPv6, знак @ в пути и параметрах, вложенные ссылки и отказ для недопустимых адресов. Карточка без пригодной обложки не предлагает раскрыть медиа.
- Защищено [обновление сохранённых копий](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/model/StatusUpdates.kt). При совпадении ревизии локальное действие в закладках не восстанавливает разрешённую цитату поверх отозванной. Проверены продвижение, возврат в сохранённую ленту и обновление во время запроса. Свежая страница сервера может снова разрешить цитату. Сохранены первое добавление доступной цитаты и удаление оригинала в ветке.
- Linux, JDK 21. Прошли Detekt, Android Debug, Desktop JAR, 198 тестов Compose и 290 тестов Status, StatusList, Main и Root. В двух классах карточек 17 тестов. Проверены оба дерева семантики, скрытие после повторного закрытия предупреждения, выбор ID оригинала, ширина 320 dp и масштаб 160% на русском и английском. Для обложки проверено отсутствие вызова компонента изображения, сетевой трафик не измерялся. На Desktop проверены ограничение строк и режим многоточия. Внешний вид подтверждается отдельно.
- В окне Linux Desktop под Xvfb при 320 dp и 160% AWT Robot прошёл по цитате и ссылке через Tab, Shift+Tab и Enter. Подменённые обработчики получили два открытия цитаты и один исходный URL без открытия внешнего поста. Приложение через `:composeApp:run` открыло экран входа без авторизации. В Xvfb Skiko использовал резервный рендерер после ошибки создания контекста GL.
- Paparazzi подтвердил 258 кадров кандидатов и 276 обычных кадров. Все 438 исходных PNG сохранены. [10 пар](candidates/M02.7/README.md) ожидают визуальной приёмки. [Проверка на устройствах](testing-handoff.md#m02-7) остаётся открытой.

<a id="m02-8"></a>

## M02.8 · Опрос в посте

- [D06.3 A2](poll-density.html#A2) и [D05.3 B](choices.html#B). До отправки доступна вся строка от 48 dp с рамкой от 40 dp. Только отдельная кнопка отправляет голос. После отправки или закрытия между рамками 4 dp. Галочка обозначает подтверждённый собственный выбор.
- В [модели Mastodon](https://docs.joinmastodon.org/entities/Poll/) `votes_count` — сумма голосов, `voters_count` — число участников при нескольких ответах. Для одного ответа знаменатель равен числу голосов, для нескольких — числу участников, поэтому сумма долей может превысить 100%. При неизвестном знаменателе остаются только известные числа. При скрытых итогах или пропусках в счётчиках вариантов не показываем числовые результаты. Явный ноль голосов даёт пустую заливку и 0%.
- Независимое ревью выявило риск повторной отправки из другой копии поста и подмены настройки скрытия итогов при редактировании. В пределах сеанса запросы одного опроса с теми же вариантами согласованы между строками. Черновик остаётся в своей строке. После неопределённого исхода нужен GET, после явного отказа сохранённый выбор можно отправить вручную. Известный срок сохраняется при неполном обновлении. Перевод другого опроса не заменяет подписи.
- Локальный HTTP-сервер проверяет один POST с выбранными индексами и сохранение исходного `hide_totals` в PUT независимо от отсутствующих, пустых или нулевых счётчиков. В окне Linux Desktop при 320 dp и 160% клавиши Tab, пробел и Enter с задержкой ответа дали один вызов API для вариантов 0 и 2. На экране 4 участника, 7 голосов, доли 25%, 100% и 50%. Свои варианты отмечены независимо от лидера.
- Android Debug, Desktop JAR и Detekt прошли. В нескольких прогонах прошли 819 тестов Desktop. Из них 208 в Compose, 170 в сети, 3 в домене, 104 в компоненте поста, 52 в списках, 31 в основном компоненте, 116 в корневом и 135 в редакторе с модулем опросов. После правок по статическому анализу повторно проверены затронутые компоненты и 10 тестов StatusPollTest. Приложение запущено через `:composeApp:run` под Xvfb до экрана входа с программным рендерингом.
- Paparazzi подтвердил 272 кадра кандидатов и 276 кадров обычной проверки. Все 438 исходных PNG сохранены. [10 пар снимков](candidates/M02.8/README.md) ожидают визуальной приёмки. [Проверки на устройствах и сервере](testing-handoff.md#m02-8) открыты.

<a id="m02-9"></a>

## M02.9 · Предупреждения и ALT

- [D06.4.2 B](README.md#d06-4-2), [D06.5 B](README.md#d06-5) и [D08.8 C](README.md#d08-8). Авторское предупреждение закрывает текст и ALT. Фильтры и настройки чтения действуют независимо. Для скрытых фото после раскрытия текста доступна одна кнопка ALT. Позиции 1, 3 и 5 сохраняются, даже когда заполнено лишь пятое описание. Одиночный вызов не получает номера.
- При независимом ревью обнаружены устаревшие действия и сохранение описаний после смены источника. Теперь [слот](../../shared/component/root/src/commonMain/kotlin/com/sedsoftware/tackle/root/integration/AlternateTextSlot.kt) существует только в памяти. Восстановление навигации требует открыть ALT заново. При закрытии очищается модель шторки. Повторный вызов проверяет текущие вложения, видимость текста, фильтры и активность строки. Открытие медиа дополнительно требует разрешения показа.
- На Linux Desktop в окне 320 dp при 160% клавиши Tab и Enter раскрыли текст и вызвали одно событие для описаний 1, 3 и 5. Тесты с корневым компонентом проверяют обе версии дерева семантики, обновление, удаление, повторное скрытие, восстановление навигации и смену сеанса. Наблюдение за вызовами TackleImage ограничено входом в компонент в режиме инспекции.
- Прошли Android Debug, Desktop JAR и Detekt. В нескольких прогонах прошёл 531 тест Desktop, включая 219 тестов Compose и 312 тестов домена и компонентов. После усиления проверки активности строки повторно прошёл 21 тест Compose, включая 11 сценариев StatusAlternateTextTest. Приложение запущено через `:composeApp:run` до экрана входа под Xvfb с программным рендерингом.
- Paparazzi подтвердил 284 кадра кандидатов и 274 кадра обычной проверки. Все 438 исторических PNG сохранены. [Десять пар для сравнения](candidates/M02.9/README.md) ожидают визуальной приёмки. [На устройствах](testing-handoff.md#m02-9) остаются проверка диктора, клавиатуры и фактической загрузки фото. Геометрия мозаики относится к M02.10, оформление шторки и возврат фокуса к M03.7.

<a id="m02-10"></a>

## M02.10 · Фотографии

- [Мозаика B](post-photos.html#B) показывает первые четыре фотографии. [Счётчик B1](photo-overflow.html#B1) входит в четвёртую плитку. [Общий ALT](photo-alt.html#B) сохраняет номера из списка вложений. В просмотрщик по ID попадают оригиналы всех фотографий в исходном порядке.
- [Одиночное фото C](single-photo.html#C) ограничено форматом 4:5. При масштабировании точка фокуса пересчитывается в координаты кадра. При отсутствии фокуса видна центральная часть.
- После независимого ревью просмотрщик вписывает оригинал целиком. Плитка подключает общий переход один раз. Если аудио предшествует видео или GIFV, видео сохраняет действие скрытия. В тесте удержанное действие после скрытия не открыло видео.
- На Linux Desktop Sketch декодировал локальные PNG. Для 400 × 1000 в превью 320 × 400 верхняя, средняя и нижняя пробы дали полосы 0/2/4 при Y = +1, 2/5/7 без фокуса и 5/7/9 при Y = −1. На 4:5 и 2:1 видны обе кромки. При смене размеров просмотрщика 320 × 640 → 640 × 320 → 320 × 640 видны все десять полос.
- На синтетическом посте в окне Linux Desktop при 320 dp и 160% клавиши Tab и Enter вызвали один переход к индексу 3 из семи и отдельно ALT с номерами 1, 3, 5. Наблюдатель видел вход в композицию только первых четырёх превью. В тесте Root в просмотрщик переданы семь оригиналов, проверены перелистывание до последнего и обратно, возврат к посту.
- Android Debug, Desktop JAR и Detekt прошли. В отчётах Desktop 549 тестов без ошибок и пропусков, включая 227 тестов Compose и 322 теста домена и компонентов с учётом актуальных результатов Gradle. В Xvfb команда `:composeApp:run` открыла экран входа и завершилась штатно после закрытия окна. Skiko использовал резервный рендеринг.
- Paparazzi подтвердил 300 кадров кандидатов и 274 обычных кадра. Все 438 исходных PNG сохранены. [Сравнение десяти пар](candidates/M02.10/README.md) и [проверки на устройствах](testing-handoff.md#m02-10) ждут приёмки. Lazyweb недоступен, использованы утверждённые макеты.

<a id="m02-11"></a>

## M02.11 · Медиа и файлы

- [Видео B](video-preview.html#B) открывается по всему кадру. GIF и GIFV отмечены отдельно, при неизвестной длительности видео время отсутствует. ALT открывает описание без перехода в просмотрщик. [Аудио B](audio-files.html#B) занимает 56 dp в одну строку. Длинное время переносится. Для неизвестной длительности перемотка скрыта. [Файлы C](audio-files.html#C) сохраняют номера из исходного списка вложений.
- После независимого ревью Play и повтор проверяют разрешение на момент действия, источник и состояние компонента. Пока плеер подтверждает перемотку, ползунок сохраняет фокус и не отправляет ещё одну команду. Файлы и карточки используют общий разбор веб-адресов, для файлов требуется абсолютный HTTP(S). Невалидный основной адрес не перекрывает допустимый резервный.
- Успешны Android Debug, Desktop JAR, Detekt и 598 тестов Desktop в восьми модулях, включая 237 Compose. В Xvfb приложение через `:composeApp:run` открыло экран ввода адреса сервера и штатно закрылось. Skiko перешёл на резервную отрисовку после ошибки инициализации GL.
- В отдельном окне с четырьмя синтетическими адресами MP3 проверены управление мышью, смена владельца и повтор после 503. Сигнал измерен на изолированном виртуальном выходе Linux. [Технический протокол и приёмка](testing-handoff.md#m02-11).
- [Сравнение шести пар](candidates/M02.11/README.md) охватывает три новые и три изменившиеся сцены. Остальные 147 пар совпали побайтово. Все 438 исторических PNG сохранены.
- В отдельной рабочей копии Paparazzi повторно проверил 306 снимков кандидатов и 274 снимка обычного набора без расхождений. Визуальная приёмка остаётся открытой.

<a id="m02-12"></a>
## M02.12 · Действия и счётчики

- База патча — `f7817a093a6db959fc4a4a77487a8190bac01b91`. [D06.10 A + B](post-counts.html) и [D04.2 B + 2](README.md#d04-2) сохраняют пять целей, точное значение для диктора и полный счётчик в ветке. Для перехода к миллионам округляем целочисленный остаток. Модель сохраняет Int, форматтер принимает Long.
- [D08.71 B](post-commands.html#B) использует меню [D05.4](menus.html) и кнопку [D05.5](sheet-icons.html). Команды отбирает StatusManager. Группы содержат доступные действия, включая обратные. Значок цитирования взят из символа quote в утверждённом макете. При подготовке патча Lazyweb был недоступен.
- Решение об удалении одноразовое. Строка проверяет источник, автора и аккаунт. До ответа API пост остаётся на месте. При ошибке под действиями появляется сообщение. При успехе состояние списка удаляет все копии, фокус получает ближайшая сохранившаяся строка. При равном расстоянии выбирается следующая.
- После независимого ревью добавлены защита от одновременного удаления через разные копии в одной сессии, сохранение соседей при удалении выбранного поста и ожидание догрузки при переходе через пустой список.
- Подтверждение связывает исходный ID с сохранёнными адресом сервера и данными авторизации. При выходе из аккаунта сессия теряет силу, даже если пользователь снова войдёт с теми же данными. Результат старой операции не меняет новую сессию.
- Выполнением запроса управляет [сессия](../../shared/component/status/src/commonMain/kotlin/com/sedsoftware/tackle/main/domain/StatusSession.kt). При замене строки или уходе из ветки операция продолжается, команда удаления недоступна на других копиях. Если результат отправки неизвестен, следующее явное подтверждение сначала запрашивает оригинал. Повтор допустим только при совпадении ID и автора. Ответ 404 или 410 на проверку означает отсутствие поста. Автоматического повтора удаления нет.
- [Проверки ленты и ветки](testing-handoff.md#m02-12) используют синтетические данные. [Сравнение 70 пар](candidates/M02.12/README.md) ожидает визуальной приёмки.
- В Linux прошли `:composeApp:assembleDebug`, `:composeApp:desktopJar`, `detekt` и `desktopTest`. В 30 модулях 1286 тестов без ошибок и пропусков, из них 259 Compose. При запуске `:composeApp:run` под Xvfb Skiko выбрал резервную отрисовку после ошибки инициализации GL. Открылся экран ввода адреса сервера, окно штатно закрылось.
- В отдельной рабочей копии Paparazzi повторно проверил 322 снимка кандидатов и 264 снимка обычного набора. Из прежних 153 пар изменились 56, остальные 97 совпали побайтово. В набор кандидатов перенесены пять исторических пар и добавлены три новые. Все 438 исходных PNG сохранены.

<a id="m03-1"></a>

## M03.1 · Ветка

- [D08.2 B](thread-focus.html#B) и [D06.10 A + B](post-counts.html). У выбранного поста заголовок для диктора, текст 18/25 sp, метаданные под текстом и точные положительные числа. У остальных текст 16/22 sp. Заголовок «Ответы» входит в строку первого доступного ответа. Индексы списка совпадают с индексами Decompose.
- На ревью обнаружена потеря места чтения после удаления общего предшественника в другой ветке. До исправления при возврате пост 50 исчезал из видимой области. Теперь список сохраняет ID и смещение первого видимого поста. Если этот пост удалён, приоритет получает следующий сосед, затем предыдущий. Первый переход к выбранному посту не повторяется при изменении контекста.
- [Сравнение пяти пар](candidates/M03.1/README.md) охватывает ThreadPosts, PostCounts и три новые сцены. Остальные 159 пар совпали побайтово. Сохранены все 438 исторических PNG.
- В Linux успешны Android Debug, Desktop JAR, Detekt и 514 тестов Desktop в четырёх модулях. Из них 269 Compose, в том числе десять сценариев ThreadFocusTest. В отдельной рабочей копии Paparazzi подтвердил 328 снимков кандидатов и 264 обычных снимка. При запуске `:composeApp:run` в Xvfb Skiko перешёл на резервную отрисовку после ошибки инициализации GL. Открылся экран входа, окно штатно закрылось.

<a id="m03-2"></a>

## M03.2 · Цитаты

- База патча — `157f87c031af3be2c13944937dae38080da307c9`. В [D08.3 B](quotes-screen.html#B) отзыв доступен владельцу оригинала, включая публикации с недоступной сменой правил. Читатель открывает ветку цитирующей публикации. При возврате список восстанавливает ID и смещение.
- [Координатор](../../shared/component/quotes/src/commonMain/kotlin/com/sedsoftware/tackle/quotes/domain/QuotesSession.kt) разделяет состояние операции между копиями в пределах входа в аккаунт. [Менеджер](../../shared/component/quotes/src/commonMain/kotlin/com/sedsoftware/tackle/quotes/domain/QuotesManager.kt) проверяет автора оригинала и адрес цитирующего автора перед записью. При потере ответа сначала доступно только чтение. Если цитата ещё разрешена, повтор требует отдельного нажатия.
- После независимого ревью учтены новые ограничения фильтров и предупреждения на повторных строках. При несовпадении автора или цели повтор блокируется. При ошибке обновления счётчика после подтверждённого отзыва сохраняется результат записи, сообщение передаётся в Root, прежний счётчик уменьшается до значения не ниже нуля.
- Lazyweb недоступен. Использованы утверждённый макет и меню D05.4.
- После ревью Root передаёт блокировку автора, изменения фильтров и постов в список цитат. Устаревшие страницы отбрасываются после смены настроек безопасности. Предупреждение сохраняется при повторном получении старой версии. После отзыва фокус получает следующая запись, предыдущая или кнопка возврата. После отказа фокус переходит к повтору.
- На Linux прошли Android Debug, Desktop JAR, Detekt и 365 тестов Desktop. Из них 21 в Quotes, 118 в Root, 22 в Profile, 172 в Network и 32 в Compose по маскам `*Quote*` и `*PostCommands*`. Decompose в компонентных тестах выводит предупреждения о потоке Test worker. В 10 тестах QuotesNavigationTest использованы RootContent и подмена API. Реальных отзывов нет. В Xvfb через `:composeApp:run` открыто и закрыто окно входа 800×600. Skiko выбрал резервный рендерер после ошибки создания GL-контекста.
- [Сравнение 15 пар](candidates/M03.2/README.md) включает семь перенесённых и восемь новых сцен. Приёмка на устройствах, диктор, проверка с сервером и визуальная приёмка открыты.

<a id="m03-3"></a>

## M03.3 · История правок

- База патча — `d15a39e3d2be205dccaaeaf4e8331384ceb4c142`. [D08.4 B](history.html#B) реализован в шторке чтения. Компонент по-прежнему разворачивает ответ сервера один раз. Совпадение или обратный ход местного времени не меняет порядок версий.
- Разрешение на просмотр хранится в памяти шторки по позиции в текущем ответе. При замене данных или выходе оно сбрасывается. Фокус запоминается для конкретной кнопки, включая копию поста в ленте. Если инициатор исчез, одноимённая кнопка другой копии не получает фокус автоматически.
- При смене экрана, обновлении или удалении исходного поста история закрывается. Удаление репоста не удаляет оригинал. Компонент очищает данные при уничтожении, проверяет сеанс при загрузке и возврате ответа. Прямой Back сначала закрывает историю.
- На Linux прошли Android Debug, Desktop JAR, Detekt и 287 тестов Desktop (123 Root, 115 Status, 49 Compose). Проверены совпадающие метки времени, раскрытие и повторное скрытие, замена данных, прокрутка, узкая шторка в двух языках и темах. На каждом из 20 кадров после скрытия и закрытия проверены два дерева семантики и отсутствие новых обращений к компоненту превью. Сетевой трафик здесь не измерялся. В Xvfb через `:composeApp:run` открыто и закрыто окно входа. После ошибки создания GL-контекста Skiko использовал резервный рендерер. В отдельном ComposeWindow с подменой API проверены мышь и клавиатура.
- [Сравнение девяти пар](candidates/M03.3/README.md). Приёмка на устройствах, диктор, реальный сервер и визуальная приёмка открыты.

<a id="m03-4"></a>

## M03.4 · Реакции и подписки

- База — `827717bf66d85389289e3df18d7ff34d2f8280ce`. По [D08.5 B](reaction-accounts.html#B) четыре списка получили строки от 56 dp с аватаром 36 dp. Длинное имя сокращается, адрес с доменом переносится целиком. При пустом адресе изображения показывается инициал, в том числе символ вне основной многоязычной плоскости Unicode.
- После ревью воспроизведены и исправлены сдвиг на 17 px при возврате к первой строке и перехват фокуса исчезнувшей строкой при повторном появлении. До восстановления фокуса временно отключена автоматическая прокрутка к выбранной строке. По завершении загрузки без искомого ID цель сбрасывается. Пустые ID исключены.
- На Linux прошли Android Debug, Desktop JAR, Detekt и 153 теста Desktop (127 Root, 26 Compose). В том числе четыре теста ReactionsComponentTest и семь ReactionsNavigationTest. Проверены четыре маршрута, точные границы частично видимых строк после возврата кнопкой профиля, перенос адреса при 320 dp и 160%, запоздалая страница и повтор с тем же курсором. API подменён. Через `:composeApp:run` в Xvfb открыто и закрыто окно входа 800×600. Skiko использовал резервный рендерер после ошибки создания GL-контекста.
- [Десять пар для сравнения](candidates/M03.4/README.md). Нативная проверка, диктор, реальный сервер и визуальная приёмка открыты.

<a id="m03-5"></a>
## M03.5 · Просмотр фото

- База — `efebb6bb76212c536545560c15634b5645d4cc83`. По [D08.6 B](image-viewer.html#B) фото вписывается в тёмное окно, панели переключаются нажатием. Номер виден только в серии. ALT открывает описание текущего кадра.
- Выбор места сохранения живёт до закрытия просмотрщика независимо от панели управления. Ошибка диалога освобождает резерв для повтора. При возврате фокус запрашивает исходная плитка фото или GIF.
- На Linux прошли Android Debug, Desktop JAR, Detekt и 315 тестов Desktop (128 Root, 115 Status, 13 ViewMedia и 59 Compose). В Skiko при навигации Decompose предупреждает о потоке Test worker. Проверка в ComposeWindow выполнялась отдельно. С подменой диалога и API проверены скрытие панели, свайп при выборе файла, точные имена, URL, байты JPEG и PNG, прогресс и завершение отдельных файлов. Проверены отмена, ошибка, повтор и запоздавший результат.
- [Десять пар для сравнения](candidates/M03.5/README.md). Нативная проверка, диктор и визуальная приёмка открыты. Видео и оформление шторки ALT остаются в M03.6 и M03.7.

<a id="m03-6"></a>
## M03.6 · Просмотр видео

- База — `e30a2641a2aae51dd4bf873f8366cfeb7ff38cee`. [D08.7 A](video-viewer.html#A) и [D08.7.1 A](video-start.html#A). Таймер панели продолжает отсчёт при повторе GIFV. Открытие диалога скачивания отменяет отложенное нажатие по кадру. В переходе учитываются пост и вложение.
- На Linux проверены запуск из синтетического поста, движение кадра, тишина при открытии и возврате, сигнал 880 Гц после включения звука, пауза, перемотка и циклы GIFV. Файлы сверены отдельно с подменой диалога. [Методика, измерения и открытый прогон на трёх хостах](testing-handoff.md#m03-6).
- Прошли Android Debug, Desktop JAR, Detekt и 323 теста Desktop (129 Root, 115 Status, 14 ViewMedia, 65 Compose). В Skiko Decompose предупреждает о потоке Test worker. В отдельном ComposeWindow навигация выполнялась через AWT. Проверены короткие циклы, отмена нажатия при выборе файла и возврат фокуса к GIF и конкретному посту при совпадающих ID вложений. Paparazzi проверил 430 кандидатов и 222 обычных снимка. Все 438 исходных PNG сохранены. [Девять пар для сверки](candidates/M03.6/README.md). Системный диалог, нативная доступность, Windows и визуальная приёмка остаются открыты.

<a id="m03-7"></a>
### M03.7 · Описания вложений

- Шторка C сохраняет номера из исходной мозаики 1/3/5 или только 5. У одиночного вложения и текущего кадра номер отсутствует. Заголовок остаётся на месте при прокрутке текста. Для чтения описаний раскрывать скрытые фото не требуется.
- Переход в просмотрщик привязан к посту, его версии и сеансу. Замена или удаление источника закрывает просмотрщик и описание. При восстановлении маршрута приложение не возвращает сохранённые вложения и шторку без актуального источника.
- Пройдены Detekt, Android Debug, Desktop JAR и 501 уникальный тест Desktop в двух наборах (444 и 61 с четырьмя пересечениями). После подключения уведомлений отдельно проверены замена строки и отказ устаревшему обработчику. В отдельном ComposeWindow проверены клики, клавиатура и HTTP-запросы к локальному серверу. Paparazzi проверил 438 кандидатов и 222 обычных снимка. Все 438 исторических PNG сохранены. [Семь пар снимков](candidates/M03.7/README.md) · [Охват и открытые проверки](testing-handoff.md#m03-7). Далее M04.1.

<a id="m04-1"></a>
### M04.1 · Автор и лимит поста

- Всплывающая карточка показывает полный адрес из профиля или публичный домен сервера из кэша. В тесте для API на `social.example.org:8443` показан адрес на `example.org`. Escape возвращает фокус автору.
- Редактор сохраняет исходный текст и выделение. При неизвестном лимите нет ложной ошибки, публикация недоступна. При появлении и изменении записи в кэше счётчик обновляется. При остатке от min(50, ⌈лимит / 10⌉) до нуля включительно он предупреждает, при отрицательном показывает, сколько убрать. В хранилище повторно проверяются черновик и отправляемый текст вместе с предупреждением.
- Оба запроса публикации используют закреплённый за редактором сеанс. Тесты с локальным HTTP-сервером прерывают отправку при смене сеанса до ввода-вывода. При записи ALT и фокуса вложения закрытие окна не предлагает потерять черновик. Проверены отложенные успех и ошибка дочернего компонента.
- Пройдены Detekt, Android Debug, Desktop JAR и 666 тестов Desktop. Редактор и его дочерние компоненты — 251, вход — 66, Root — 133, Compose — 39, сеть — 173, база — 4. Paparazzi сверил 476 кадров кандидатов и 198 обычных. Все 438 исходных PNG сохранены. [Сравнение сцен](candidates/M04.1/README.md) и [проверки на устройствах](testing-handoff.md#m04-1) остаются открытыми.

<a id="m04-2"></a>
### M04.2 · Аудитория, ответ и цитата

- D08.9.2 B и D08.9.3 A/B. В ответе виден адрес автора. У цитаты есть отдельная плашка, при необходимости с указанием на ручное согласование. Для публичных и тихих постов правила цитирования доступны при поддержке API версии 7. Для личного сообщения редактор предупреждает о приватности и проверяет адресата в отправляемом тексте.
- Удаление оригинала, запрет или ограничение доступа к нему отменяют отложенное открытие редактора цитаты. В открытом редакторе исчезает адрес источника, текст и выделение сохраняются. При восстановлении навигации редактор не получает прежний адрес и идентификатор отозванной цитаты. Запрещены обычная и отложенная отправка, включая ранее сформированный запрос до начала передачи. Проверены также события с другими идентификаторами.
- На Linux пройдены Detekt, сборки Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и 800 тестов Desktop в 13 модулях. Локальный HTTP-сервер получил исходный ID цитаты, аудиторию и правило в обоих вариантах запроса. Paparazzi сверил 494 кадра кандидатов и 198 обычных. Сохранены все 438 исходных PNG. [Сравнение](candidates/M04.2/README.md) и [проверки на устройствах](testing-handoff.md#m04-2).

<a id="m04-3"></a>
### M04.3 · Предупреждение и опрос

- D08.9.4 B. Под пустым полем есть подсказка. Крестик очищает текст. Отключение заполненного предупреждения требует подтверждения. Отключённое предупреждение не влияет на лимит и собственную настройку чувствительности медиа.
- D08.9.5 B. Редактор хранит ответы и настройки отключённого опроса. При изменении допустимых сроков он сохраняет подходящий срок или выбирает первый доступный. Если сроков нет, публикация с опросом заблокирована. Смена серверного значения сама по себе не делает нетронутый отключённый опрос изменённым.
- Переход с четырёх вариантов на три проверен через тестовый поток конфигурации. Четыре ответа сохранились, отложенное нажатие добавления не сработало, оба способа отправки дали ноль вызовов API. После удаления четвёртого варианта двойное нажатие создало один запрос по расписанию. В отдельном тесте проверены запросы без опроса и предупреждения на локальном HTTP-сервере.
- Пройдены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и 828 тестов в 13 модулях. Paparazzi сверил 510 кадров кандидатов и 198 обычных. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.3/README.md) и [приёмка](testing-handoff.md#m04-3).

<a id="m04-4"></a>

### M04.4 · Вложения и детали

- Фотографии показаны в две колонки, аудио и видео отдельными строками. Повтор загрузки и удаление привязаны к локальному файлу. У каждой попытки свой прогресс. Для выбора точки используется размер декодированного кадра. Без кадра остаётся доступным описание.
- При тестовой смене лимита с четырёх до двух результат открытого выбора не добавил четвёртый файл. Три загруженных сохранились. Немедленная и отложенная отправка заблокированы до удаления лишнего. При двух файлах отправляются их точные идентификаторы. Добавление вновь доступно при одном.
- Пройдены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и 877 тестов в 13 модулях. Paparazzi сверил 542 кадра кандидатов и 190 обычных. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.4/README.md) и [приёмка](testing-handoff.md#m04-4).

<a id="m04-5"></a>

### M04.5 · Эмодзи сервера и подсказки

- Поиск панели охватывает все категории. Вставка учитывает лимит редактора и сохраняет текст, выделение и курсор при превышении. Подсказка заменяет слово целиком, включая диакритические знаки, и сохраняет окружающие пробелы и пунктуацию.
- Пока IME составляет текст, подсказки скрыты. Запрос по коду наблюдает за активным кэшем, поэтому результат появляется и исчезает без повторного нажатия клавиши. Проверены смена аккаунта и отклонение устаревшего выбора.
- Пройдены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и 894 тестов в 14 модулях, включая StringExtTest. Paparazzi сверил 560 кадров кандидатов и 186 обычных. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.5/README.md) и [приёмка](testing-handoff.md#m04-5).

<a id="m04-6"></a>

### M04.6 · Язык публикации

- Меню C показывает до трёх последних языков аккаунта, шторка B ищет по названию и коду. Старый выбор доступен без перезаписи настроек. Первое явное изменение сохраняет список кодов за одну операцию.
- Редактор определяет код до загрузки названий. Приоритет имеет сохранённый выбор, затем предпочтение аккаунта, затем системный язык. Для неизвестного кода показывается сам код.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и 907 тестов в 14 модулях. Paparazzi сверил 568 кадров кандидатов и 186 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.6/README.md) и [приёмка](testing-handoff.md#m04-6).

<a id="m04-7"></a>

### M04.7 · Планирование публикации

- В шторке B календарь и поле времени независимы. Применение сохраняет момент в черновике, сброс возвращает обычную отправку. При выборе и отправке проверяется запас в пять минут. Пропущенный или неоднозначный местный час требует другого времени.
- Действие отправки связано с показанным выбором. После замены или сброса времени устаревшее действие игнорируется. После ошибки повтор с теми же параметрами использует прежний ключ идемпотентности, изменение времени даёт новый ключ.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и 909 тестов в 14 модулях. Paparazzi сверил 576 кадров кандидатов и 186 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.7/README.md) и [приёмка](testing-handoff.md#m04-7).

<a id="m04-8"></a>

### M04.8 · Правка опубликованного поста

- Вложения и варианты опроса раскрываются для просмотра. Чувствительность меняется независимо от предупреждения. При выходе с правками редактор запрашивает подтверждение. При ошибке сохраняются текст и позиция курсора.
- Редактор проверяет владельца, сеанс, исходную версию и срок опроса. Если сохранение завершилось между экземплярами экрана, результат остаётся в хранилище до однократной передачи активному экрану. Проверено на модели жизненного цикла с общим InstanceKeeper.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и 940 тестов в 14 модулях. Paparazzi сверил 602 кадра кандидатов и 172 обычных кадра. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.8/README.md) и [приёмка](testing-handoff.md#m04-8).

<a id="m04-9"></a>
### M04.9 · Очередь отложенных публикаций

- Записи сгруппированы по местной дате и отсортированы по моменту публикации, включая повторяющееся время при переводе часов. Возврат из деталей восстанавливает фокус и положение строки по ID без повторного запроса первой страницы.
- Тесты с подменой API проверяют переход из редактора, объединение страниц, повтор чтения по прежнему курсору, задержанные ответы и смену сеанса. До подтверждения нового времени устаревшая страница не отменяет перенос. Сверка после удаления другой записи сохраняет ещё не появившуюся на серверной странице публикацию.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и 964 тестов в 15 модулях. Paparazzi сверил 618 кадров кандидатов и 164 обычных кадра. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.9/README.md) и [приёмка](testing-handoff.md#m04-9).

<a id="m04-10"></a>
### M04.10 · Запланированный пост

- Экран использует выбор даты и времени из M04.7. После ошибки переноса повтор открывает выбранные поля и требует нового подтверждения. Автоматической повторной отправки нет.
- Для отмены публикации требуется отдельное подтверждение. Пока выполняется запрос, выход и повторная запись заблокированы. Устаревшие подтверждения и попытки раскрыть скрытое содержимое после смены сеанса отклоняются.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, сборка и запуск Desktop, 974 тестов в 15 модулях. Paparazzi сверил 642 кадра кандидатов и 150 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M04.10/README.md) и [приёмка](testing-handoff.md#m04-10).

<a id="m05-1"></a>
### M05.1 · Обзор и люди

- На вкладке «Люди» сначала открываются рекомендации. Списки рекомендаций и каталога сохраняют позиции отдельно. Если пользователь уходит во время подгрузки, остаются уже полученные строки и курсор. Запоздалый ответ отменённого запроса не заменяет данные.
- Сортировка и область поиска применяются вместе. Сброс меняет черновик. Счётчик показывает число отличий от исходных параметров. Enter на кнопке очистки не отправляет запрос поиска.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, сборка и запуск Desktop, 1008 тестов в 16 модулях с учётом актуальных результатов Gradle. Paparazzi сверил 666 кадров кандидатов и 150 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M05.1/README.md) и [приёмка](testing-handoff.md#m05-1).

<a id="m05-2"></a>
### M05.2 · Результаты поиска

- Поиск объединён с шапкой при вводе. На вкладке «Все» видны до двух совпадений каждой непустой группы и все доступные коллекции. Ссылка на полную группу появляется с третьим видимым совпадением.
- После возврата из профиля или обсуждения сохраняются запрос, фильтр, ID и смещение верхней строки. Если окно стало ниже и выбранная строка больше не видна, поздняя прокрутка к ней не перехватывает фокус.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, сборка и запуск Desktop, 1071 тестов в 18 модулях с учётом актуальных результатов Gradle. Paparazzi сверил 674 кадра кандидатов и 150 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M05.2/README.md) и [приёмка](testing-handoff.md#m05-2).

<a id="m05-3"></a>
### M05.3 · Теги

- В популярных тегах недельный график читается от раннего дня к последнему. В подписках видны итоги за тот же период. Семь нулей дают нулевую сумму и ровную линию. При пропуске, повторе дня или неверном числе скрываются только показатели затронутого тега.
- Компактная шапка учитывает полное название, итог и более широкую из двух подписей кнопки. Подписка меняется после подтверждения. Ответ без истории не сбрасывает недельную статистику.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск приложения, 1142 тестов в 19 модулях. Paparazzi сверил 692 кадров кандидатов и 148 обычных кадров. Сохранены 438 исходных PNG. [Сравнение](candidates/M05.3/README.md) и [приёмка](testing-handoff.md#m05-3).

<a id="m05-4"></a>
### M05.4 · Популярные ссылки и посты

- В карточке можно открыть исходный сайт или посмотреть посты со ссылкой. После 501 лента недоступна до конца сеанса обзора. При 403/404 закрыта только конкретная лента. Временная ошибка допускает явный повтор с сохранением позиции и курсора.
- Ограничения репоста распространяются на оригинал и его копии. При возврате сохраняется видимая строка со смещением. Если источник исчез, фокус переходит на ближайшую видимую строку.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск приложения, 1159 тестов в 19 модулях. Paparazzi сверил 708 кадров кандидатов и 148 обычных кадров. Проверены SHA-256 всех 438 исходных PNG. [Сравнение](candidates/M05.4/README.md) и [приёмка](testing-handoff.md#m05-4).

<a id="m05-5"></a>
### M05.5 · Каталог и состав коллекций

- «Мои» и «Со мной» доступны в собственном профиле. Владелец переключается между просмотром и управлением без сброса позиции. До явного раскрытия деликатной коллекции скрыты описание, участники и добавление. Изменение описания также требует раскрытия. Редактор и добавление аккаунта относятся к M05.6 и M05.7.
- При замене сервера, токена или аккаунта наблюдатель настроек очищает содержимое и открытый запрос подтверждения. Во время записи заблокированы переходы к профилям. После выхода из коллекции фокус возвращается на видимую строку или кнопку возврата.
- Пройдены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1179 тестов в 19 модулях. Paparazzi сверил 740 кадров кандидатов и 138 обычных кадров. Сверены SHA-256 всех 438 исходных PNG. [Сравнение](candidates/M05.5/README.md) и [приёмка](testing-handoff.md#m05-5).

<a id="m05-6"></a>
### M05.6 · Редактор коллекции

- Новая коллекция доступна по ссылке. Название и описание сохраняют ввод сверх 40 и 100 кодовых точек Unicode. Пока есть ошибка, запись недоступна. Изменение видимости и предупреждение независимы. Для правки скрытой коллекции владелец сначала явно раскрывает описание.
- Возврат и закрытие окна Desktop защищают несохранённые изменения. Во время записи выход заблокирован. После потери ответа на создание проверка списка только читает данные. Совпадение имени не подтверждает создание. После успешной записи повтор загрузки не повторяет запись.
- Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1194 тестов в 19 модулях. Paparazzi сверил 760 кадров кандидатов и 138 обычных кадров. Сверены SHA-256 всех 438 исходных PNG. [Сравнение](candidates/M05.6/README.md) и [приёмка](testing-handoff.md#m05-6).

<a id="m05-7"></a>
### M05.7 · Добавление аккаунта в коллекцию

- Поиск по адресу открывается из управления коллекцией. На Desktop используется диалог, на мобильных платформах — шторка. Для деликатной коллекции нужно явное раскрытие. Разрешение аккаунта определяет доступную команду. Статус добавления или запроса берётся из ответа сервера.
- После потери ответа повторная отправка требует проверки состава. В рамках текущей сессии это правило действует после закрытия каталога и при возврате из второй копии коллекции через профиль. Если сервер скрыл идентификатор принятого или ожидающего участника, отсутствие аккаунта не подтверждено. Локальная блокировка не освобождает место на сервере.
- Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1211 тестов в 19 модулях. Paparazzi сверил 776 кадров кандидатов и 138 обычных кадров. Проверены SHA-256 всех 438 исходных PNG. [Сравнение](candidates/M05.7/README.md) и [приёмка](testing-handoff.md#m05-7).

<a id="m05-8"></a>
### M05.8 · Списки и лента списка

- Каталог C сохраняет позицию при переключении «Управлять» и «Готово». После возврата из ленты фокус получает открытая строка или соседняя при удалении. После возврата из обсуждения лента восстанавливает позицию по ID поста. Переход из профиля по названию списка не меняет членство.
- Заголовок B показывает подпись «Список», когда обе строки вместе занимают не более 48 dp и название помещается в одну строку. В варианте A тип ленты остаётся в описании для диктора. Длинное название можно прокрутить.
- Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1235 тестов в 19 модулях, включая 24 новых. Paparazzi сверил 804 кадра кандидатов и 132 обычных кадра. Проверены SHA-256 всех 438 исходных PNG. [Сравнение](candidates/M05.8/README.md) и [приёмка](testing-handoff.md#m05-8).

<a id="m05-9"></a>
### M05.9 · Редактор списка и участники

- Редактор B учитывает поддержку настроек сервером. Закрытие окна защищает черновик и не прерывает запись. При потере ответа на создание «Проверить» только читает каталог. Ни отсутствие строки, ни совпадение названия не устанавливает результат POST.
- Для удаления списка после отказа требуется новое подтверждение. Исключение участника меняет только состав списка. После ошибки обновления главной ленты повторяется чтение без повторной правки.
- Проверены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1259 тестов в 19 модулях, включая 24 новых. Paparazzi — 854 кадра кандидатов и 128 обычных. Сохранены 438 исходных PNG. [Сравнение](candidates/M05.9/README.md). Приёмка на устройствах открыта.

<a id="m05-10"></a>
### M05.10 · Членство в списках

- Строка меняет участие, стрелка открывает ленту без записи. До подтверждения сохраняется прежняя отметка. После потери ответа сначала проверяется состав списков аккаунта. При сбое проверки вложенного окна прежние окна для того же аккаунта перечитывают данные до следующей записи.
- Подтверждённая отписка в другом экземпляре профиля блокирует добавление и старый повтор, но позволяет исключить аккаунт из списка. В M06.4 повторно проверены заявка и подтверждённая подписка в закрытом и открытом удалённом профиле.
- Проверены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск, 1276 тестов в 19 модулях, включая 17 новых. Paparazzi — 874 кадра кандидатов и 126 обычных. Сохранены 438 исходных PNG. [Сравнение](candidates/M05.10/README.md). Приёмка на устройствах открыта.

<a id="m06-1"></a>
### M06.1 · Вкладка профиля

Вариант B [D08.29](profile-tab.html#B). Свой аккаунт, разделы и поиск по адресу открываются из сгруппированного меню. Поддержка коллекций проверяется при возобновлении вкладки. Ошибка ручного одобрения сохраняет подтверждённое значение. Поиск и изменение настройки учитывают смену сеанса. После подтверждения выхода локальная сессия завершается даже при ошибке отзыва токена.

Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Прошли 1 309 тестов в 20 модулях, включая [10 сценариев Root](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileTabNavigationTest.kt). Paparazzi проверил 886 кандидатов и 126 обычных снимков. [Сравнение 14 пар](candidates/M06.1/README.md). Все 438 исходных PNG совпали с контрольными суммами Git LFS.

<a id="m06-2"></a>
### M06.2 · Публичный профиль

[D08.30 B](profile-header.html#B) и [D08.38 B](profile-moved.html#B). Шапка скрывает отсутствующую или не загрузившуюся обложку. Переход к новому автору требует отдельного нажатия и точного совпадения ID назначения с ответом. Для [D08.39](profile-states.html) первый запрос и полный сбой используют B, частичные ошибки — локальный повтор C. Повтор связан с посещением экрана и конкретной попыткой загрузки блока.

Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. В 20 модулях проверено 1 318 тестов, включая [8 сценариев публичного профиля](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/PublicProfileNavigationTest.kt). В первом прогоне один тест искал «Списки» вне меню. После исправления шага повторно прошли все 16 сценариев профиля и ленты списка. Paparazzi проверил 924 кандидата и 108 обычных снимков. [Сравнение 19 пар](candidates/M06.2/README.md). SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-3"></a>
### M06.3 · Разделы публичного профиля

[D08.37 B → C](profile-sections.html#B). Разделы создаются при первом открытии и хранят свои страницы, ошибку, курсор и позицию. При нехватке места вместо трёх вкладок доступно меню всех четырёх лент. Первая вкладка помнит режим ответов, счётчик постов всегда выбирает режим без ответов. Ответы самому себе, возвращённые сервером при `exclude_replies=true`, остаются в списке. Подтверждённое закрепление и снятие закрепления меняют состав открытой ленты владельца.

В 20 модулях прошли все 1328 тестов выбранного набора, включая [8 сценариев разделов профиля](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileSectionsNavigationTest.kt). Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 950 кандидатов и 108 обычных снимков. [Сравнение 13 новых и 13 обновлённых пар](candidates/M06.3/README.md). SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-4"></a>
### M06.4 · Подписка и языки постов

[D08.31 B](profile-follow.html#B) и [D08.32 B](profile-follow-settings.html#B). Профиль различает заявку и подтверждённую подписку по ответу сервера. Перед отзывом заявки или отпиской нужно подтвердить адрес. Выбор языков меняет черновик настроек. Только сохранение отправляет оба переключателя и коды языков. При потере ответа сначала проверяется состояние на сервере.

В 20 модулях прошли все 1349 тестов выбранного набора. Повторены сценарии M05.10 с закрытым и открытым удалённым профилями, включая выход до получения ответа об отписке. Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 986 кандидатов и 108 обычных снимков. [Сравнение 18 новых и пяти обновлённых пар](candidates/M06.4/README.md). SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-5"></a>
### M06.5 · Личная заметка и удаление подписчика

[D08.33 B](profile-note.html#B) и [D08.34 B](profile-remove-follower.html#B). Личную заметку можно добавить без подписки. Под счётчиками показываем только вход в сохранённую заметку. Удаление подписчика требует отдельного подтверждения с адресом. При взаимной подписке собственная подписка остаётся. При смене сеанса закрываем форму и очищаем личный текст.

В 20 модулях прошли все 1362 тестов выбранного набора, включая [11 сценариев профиля](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileDetailsNavigationTest.kt). Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 006 кандидатов и 108 обычных снимков. [Сравнение 10 новых и 18 обновлённых пар](candidates/M06.5/README.md). SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-6"></a>
### M06.6 · Знакомые подписчики и теги профиля

В публичном профиле знакомые подписчики идут в порядке сервера. Счётчик исключает дубли, сам открытый профиль, некорректные ID и подтверждённые блокировки текущего сеанса. Теги ведут к публикациям конкретного автора. Когда первый тег не помещается вместе с кнопкой остатка, доступен весь список с общим числом тегов.

В 20 модулях прошли все 1378 тестов выбранного набора. [Проверки Root и расчёта ширины](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileLinksNavigationTest.kt) охватывают смену сеанса, возврат к частично видимой строке и обновление имени. Проверены Detekt, Android Debug с тестовым ретранслятором и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 016 кандидатов и 108 обычных снимков. [Сравнение пяти новых и пяти изменённых пар](candidates/M06.6/README.md). SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-7"></a>
### M06.7 · Редактор профиля

Закрытие, сохранение и сообщение об ошибке находятся над прокручиваемой формой. После отказа правки доступны, изменение черновика снимает старое действие повтора. После подтверждённой записи до получения данных с сервера доступно только чтение. При потере ответа сначала сверяем профиль. Сохранение аватара в кэш учитывает смену сеанса.

В 20 модулях прошли все 1387 тестов выбранного набора, включая [пять сценариев редактора с Root](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileEditorNavigationTest.kt). Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 028 кандидатов и 108 обычных снимков. [Сравнение шести новых пар с предыдущими сценами](candidates/M06.7/README.md). Обновлено прежних пар — 6. SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-8"></a>
### M06.8 · Снимки и дополнительные поля профиля

У аватара круглый предпросмотр, у обложки пропорции 3:1. До подтверждения редактор не отправляет файл. Если после успешной записи не удалось загрузить профиль, повторяем только чтение. В форме раскрыта максимум одна пара. При снижении лимита доступны все прежние строки. Отмена удаления возвращает значения на прежнее место и фокус на название.

В 20 модулях прошли 1402 тестов выбранного набора, включая [18 сценариев с Root](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileEditorNavigationTest.kt). Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 046 кандидатов и 108 обычных снимков. [Сравнение](candidates/M06.8/README.md) включает девять новых пар и одиннадцать обновлённых. SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-9"></a>
### M06.9 · Рекомендовать мой профиль

При известном значении доступен переключатель. Если значение не получено, пользователь может оставить настройку без изменений. При неизвестной или отсутствующей поддержке сервером настройка заблокирована, другие поля доступны. Включение после перехода сервера с API 9 на 10 требует повторного сохранения после пояснения о коллекциях. Это правило действует и при повторе после отказа.

В 20 модулях прошли 1411 тестов выбранного набора, включая [восемь сценариев с Root](../../shared/compose/src/desktopTest/kotlin/com/sedsoftware/tackle/compose/ProfileDiscoveryNavigationTest.kt). Проверены Detekt, Android Debug с тестовым адресом ретранслятора и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 058 кандидатов и 108 обычных снимков. [Сравнение](candidates/M06.9/README.md) включает шесть новых пар и семь обновлённых. SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-10"></a>
### M06.10 · Рекомендации и теги профиля

Ввод раскрывается в списке. Аккаунт определяется по ID, тег добавляется по имени без # и удаляется по ID записи в профиле. После потери ответа повтор сначала проверяет состояние чтением. Для новой записи требуется отдельное действие. Отмена старого диалога и правки закрытой формы не затрагивают следующую операцию.

На тестовых данных прошли 1429 тестов в 20 модулях, Detekt, Android Debug с адресом relay и без него, Desktop JAR и запуск в Linux. Paparazzi проверил 1 104 кандидата и 86 обычных снимков. [Сравнение](candidates/M06.10/README.md) включает 23 пары, из них 12 при 160% на русском и английском. Все 529 прежних пар совпали побайтово. SHA-256 всех 438 исходных PNG совпали с Git LFS.

<a id="m06-11"></a>
### M06.11 · Фильтры контента и правила

Каталог сохраняет порядок сервера, разделы и срок действия. Повтор открытия запрашивает тот же ID. Детали проверяют ID ответа и показывают фактические числа правил. Если есть только посты, первой открывается вкладка постов. Возврат восстанавливает положение каталога и фокус. Закрытие экрана и смена сеанса очищают данные. Редактор остаётся в M06.12.

Desktop — 1839 тестов в 30 модулях. Прошли Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск в Linux. В Paparazzi сверены 1 132 кандидата и 82 обычных снимка. Сохранены 552 прежние пары и 438 исходных PNG. [14 пар для сравнения](candidates/M06.11/README.md) и [план проверки](testing-handoff.md#m06-11).

<a id="m06-12"></a>
### M06.12 · Редакторы фильтра и правила

По [D08.49 B](filter-editor.html#B) выбор срока меняет черновик только после «Готово». Для временного фильтра KEEP сохраняет исходный срок. По [D08.50 B](filter-rule-editor.html#B) правило открывается поверх своей вкладки. После сохранения фокус возвращается к записи по её ID. При потере ответа «Проверить» запрашивает состояние сервера и не повторяет запись.

При расхождении с ответом сервера обновляем срок независимо от названия. Повторная правка названия сохраняет полученную дату. Несохранённые правки защищены при закрытии окна и переходе из уведомления.

Прошли 1856 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 162 кандидата и 76 обычных снимков. Побайтово совпали 566 прежних пар кандидатов и 438 исходных PNG. [15 пар снимков](candidates/M06.12/README.md) · [проверки и ограничения](testing-handoff.md#m06-12).

<a id="m06-13"></a>

### M06.13 · Модерация

В профиле доступны три режима заглушения. При неизвестном состоянии можно повторить чтение или перейти к жалобе. Блокировки аккаунта и публичного домена подтверждаются отдельно. При нехватке ширины меню заменяет вкладки с сохранением раздела. После потери ответа на блокировку повторное открытие проверяет результат в том же сеансе. Неполная страница или неверное продолжение не подтверждают снятие ограничения.

Прошли 1880 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 206 кандидатов и 72 обычных снимка. Побайтовая сверка подтвердила сохранность всех прежних пар кандидатов (581) и 438 исходных PNG. [22 пары снимков](candidates/M06.13/README.md) · [проверки и ограничения](testing-handoff.md#m06-13).

<a id="m06-14"></a>

### M06.14 · Жалоба и выбор постов

В жалобе из профиля посты необязательны. При переходе из репоста выбран оригинал, даже если его ещё нет на первой странице. Раскрытие текста не меняет выбор. При повторной загрузке пост сохраняет место и отметку, а новое предупреждение заменяет текст. Для другой причины нужно непустое пояснение. Изменения защищены при возврате и закрытии окна. Подтверждение и отправка относятся к M06.15.

Прошли 1891 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 238 кандидатов и 70 обычных снимков. Побайтовая сверка подтвердила сохранность 603 прежних пар кандидатов и 438 исходных PNG. [16 пар снимков](candidates/M06.14/README.md) · [проверки и ограничения](testing-handoff.md#m06-14).

<a id="m06-15"></a>

### M06.15 · Подтверждение жалобы

Диалог показывает полный адрес, причину, число уникальных постов и получателя. Начальный фокус на отмене. Отмена сохраняет черновик и позицию. Без подтверждённого ID жалобы форма остаётся открытой, для новой попытки требуется отдельное подтверждение. После подтверждённой отправки при сбое загрузки ограничений можно повторить только чтение.

Прошли 1900 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 260 кандидатов и 70 обычных снимков. Сохранены 619 прежних пар кандидатов и 438 исходных PNG без изменения байтов. [11 пар снимков](candidates/M06.15/README.md) · [проверки и ограничения](testing-handoff.md#m06-15).

<a id="m06-16"></a>

### M06.16 · Настройки

В группе аккаунта можно обновить настройки и выбрать, применять ли их при чтении и создании постов. Очистка временных копий изображений распространяется на все аккаунты устройства. Перед каждой попыткой приложение запрашивает подтверждение. Загрузка настроек и очистка показывают ход, ошибки и повтор независимо друг от друга.

Прошли 1908 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 290 кандидатов и 62 обычных снимка. Сохранены 630 прежних пар кандидатов и 438 исходных PNG без изменения байтов. [15 пар снимков](candidates/M06.16/README.md) · [проверки и ограничения](testing-handoff.md#m06-16).

<a id="m07-1"></a>

### M07.1 · Вкладка уведомлений

По [D08.57 B](notifications-tab.html#B) фильтр типа и обе очереди доступны над лентой. При возврате восстанавливаются фильтр, позиция и фокус. Счётчик непрочитанных общий для типов и исключает заявки на подписку. Команда «Прочитать все» относится к общей ленте. Очистка требует подтверждения для всех типов даже при активном фильтре.

Прошли 1922 тестов Desktop в 30 модулях, Detekt, Android Debug с relay и без него, сборка Desktop JAR и запуск Linux. Paparazzi проверил 1 314 кандидатов и 62 обычных снимка. Сохранены 645 прежних пар и 438 исходных PNG. [Сравнение снимков](candidates/M07.1/README.md) · [проверки и ограничения](testing-handoff.md#m07-1).

<a id="m07-2"></a>

### M07.2 · Строки и группы уведомлений

В [варианте B](notification-rows.html#B) заголовок раскрывает время UTC и доступных участников. Число событий приходит с сервера. Пост раскрывается отдельно и сохраняет ограничения видимости. Возврат из профиля или ветки восстанавливает фильтр, позицию и фокус. Удаление через меню требует подтверждения для одного события или группы.

Тесты Desktop в 30 модулях прошли без ошибок и пропусков (1936). Проверены Detekt, Android Debug с relay и без него, Desktop JAR и запуск Linux. Paparazzi проверил 1 338 кандидатов и 62 обычных снимка. Сохранены 657 прежних пар и 438 исходных PNG. [Сравнение снимков](candidates/M07.2/README.md) · [проверки и ограничения](testing-handoff.md#m07-2).

<a id="m07-3"></a>

### M07.3 · Решения по запросам уведомлений

В [варианте B](notification-requests.html#B) одиночное принятие выполняется сразу. Для одиночного отклонения показаны адрес и ID запроса. Оба групповых решения требуют подтверждения с числом запросов и их ID. При потере ответа повторная проверка только читает очередь. Если принятый запрос исчез, приложение проверяет перенос уведомлений и обновляет ленту. Подтверждение успеха без ответа о записи не показывается.

Тесты Desktop в 30 модулях прошли без ошибок и пропусков (1956). Проверены Detekt, Android Debug с relay и без него, Desktop JAR и запуск Linux. Paparazzi проверил 1 370 кандидатов и 62 обычных снимка. Сохранены 669 прежних пар и 438 исходных PNG. [Сравнение снимков](candidates/M07.3/README.md) · [проверки и ограничения](testing-handoff.md#m07-3).

<a id="m07-4"></a>

### M07.4 · Правила уведомлений

В [варианте B](notification-policy.html#B) выбор меняет одну строку черновика. Отмена возвращает фокус к этой строке. При выходе и обновлении с правками запрашиваем подтверждение. Сохраняем пять значений одним PATCH v2. Ответ сервера становится основой дальнейших правок. Если ответ потерян, сначала сверяем правила через GET.

После проверки ответа PATCH сохраняется нормализованный сервером набор. При неполном ответе или ошибке связи черновик доступен для чтения до сверки. Неудачная сверка не вызывает повторный PATCH. Закрытие окна и переход из push учитывают черновик и незавершённую запись в том числе на скрытой вкладке.

В 30 модулях прошли 1970 тестов Desktop без ошибок и пропусков. Проверены Detekt, Android Debug с relay и без него, Desktop JAR и запуск Linux. Paparazzi проверил 1 410 кандидатов и 62 обычных снимка. Сохранены 685 прежних пар и 438 исходных PNG. [Сравнение снимков](candidates/M07.4/README.md) · [проверки и ограничения](testing-handoff.md#m07-4). Заявки на подписку относятся к M07.5.

<a id="m07-5"></a>

### M07.5 · Заявки на подписку

В [варианте B](follow-requests.html#B) из «Уведомлений» и «Профиля» открывается общая очередь. У каждой вкладки свой возврат. После просмотра профиля M06 восстанавливаются источник, позиция частично видимой строки и фокус. История уведомлений использует ID аккаунта и проверяет статус заявки через отношения.

Принятие выполняется сразу. Для отклонения нужно подтвердить адрес. При потере ответа, несовпадении данных или 404 доступна отдельная проверка. Новое решение возможно только после подтверждения активной заявки и явного действия. Автоматической взаимной подписки и записи маркера нет.

Проверено на фиктивных данных. В 30 модулях прошли 1991 тестов Desktop, Detekt, обе сборки Android Debug с relay и без него, Desktop JAR и запуск Linux. Paparazzi проверил 1 462 снимка кандидатов и 62 обычных. Добавлено 26 пар и отдельно обновлены три пары. Сохранены 438 исходных PNG и предыдущие кандидаты. [Сравнение](candidates/M07.5/README.md) · [проверки и ограничения](testing-handoff.md#m07-5). Push Android остаётся в M07.6.

<a id="m07-6"></a>

### M07.6 · Push на Android

Вариант B D08.62. Запрос разрешения отделён от регистрации. Источник и типы сохраняются вместе. Если подписка изменилась на сервере, черновик остаётся на экране до нового решения. Отключение с подтверждением доступно и после ошибки чтения.

Проверены 2002 тестов Desktop, Detekt, обе сборки Android Debug, Desktop JAR и запуск Linux. Для 35 тестов Android использован временный транспорт в памяти. Paparazzi проверил 1 556 снимков кандидатов и 52 обычных. Сохранены 438 исходных PNG и прежние кандидаты. [Сравнение](candidates/M07.6/README.md) · [условия проверки и ограничения](testing-handoff.md#m07-6).

<a id="m07-7"></a>

### M07.7 · Входящие

[Вариант B D08.63](inbox.html#B). Строка открывает ветку последнего поста. Отметка о прочтении и удаление беседы из списка вынесены в меню. Входящие сохраняют позицию и возвращают фокус при возврате из ветки. При ошибке дозагрузки остаются беседы и курсор. Истёкший сеанс закрывает доступ к данным и действиям.

В 30 модулях прошли 2024 тестов Desktop. Проверены Detekt, обе сборки Android Debug, Desktop JAR и запуск Linux. Штатные 35 тестов Android прошли с зависимостью Ktor из Maven Central. Paparazzi проверил 1 606 снимков кандидатов и 42 обычных. Сохранены 438 исходных PNG и все прежние кандидаты. [Сравнение](candidates/M07.7/README.md) · [проверки и ограничения](testing-handoff.md#m07-7). Редактор личного сообщения остаётся в M07.8.

<a id="m07-8"></a>

### M07.8 · Личное сообщение

Из пустых Входящих открывается редактор с фиксированной личной аудиторией. Сводка уникальных адресатов раскрывается отдельно от предупреждения об отсутствии сквозного шифрования. При отсутствии адресата или неоднозначном упоминании отправка недоступна даже с вложением. Выход с изменениями требует подтверждения.

В 30 модулях прошли 2037 тестов Desktop. Проверены Detekt, обе сборки Android Debug, Desktop JAR и запуск Linux, штатные тесты Android. Paparazzi проверил 1 634 снимка кандидатов и 42 обычных. Сохранены 438 исходных PNG и все прежние файлы кандидатов. [Сравнение](candidates/M07.8/README.md) · [проверки и ограничения](testing-handoff.md#m07-8).

<a id="m08-1"></a>

### M08.1 · Вход и справка о сервере

Вариант B для [входа](sign-in.html#B) и [справки](server-help.html#B). На низком экране или с открытой клавиатурой «Искра» уменьшается с 96 до 48 dp. Справка сохраняет приглашение. Выбор mastodon.social подставляет адрес и запускает только проверку сервера.

В 30 модулях прошли 2045 тестов Desktop, на Android — 35 штатных тестов. Проверены Detekt, обе сборки Android Debug, Desktop JAR и запуск Linux. Paparazzi проверил 1 672 снимка кандидатов и 26 обычных. Сохранены 438 исходных PNG и все прежние файлы кандидатов. [Сравнение](candidates/M08.1/README.md) · [проверки и ограничения](testing-handoff.md#m08-1).

<a id="m08-2"></a>

### M08.2 · Вход и регистрация в браузере

[Вариант B](browser-auth.html#B). Под шапкой Tackle вместо формы появляются заголовок, домен, инструкция и кнопка возврата. После возврата с регистрации пользователь сам выбирает вход или новую попытку. При регистрации без OAuth форма остаётся доступной. Ошибки открытия показываются локально, без адреса запроса. Код приглашения нужен только для регистрации.

Для обработки ответа сверяются исходный адрес возврата и состояние конкретного запроса. Секрет клиента передаётся при обмене кода на токен. После успешной проверки аккаунта Root заменяет Auth на Main. Запуск и выход остаются в M08.3.

При пересоздании Root результат проверки хранится до получения активным экраном. Повторный ответ не открывает Main второй раз. Неподходящий ответ одноразового системного окна завершает попытку с возможностью повторить вход вручную.

В 30 модулях прошли 2 053 теста Desktop и отдельно 35 штатных тестов Android. Проверены Detekt, обе сборки Android Debug, Desktop JAR и запуск Linux. Paparazzi проверил 1 690 снимков кандидатов и 22 обычных снимка. Все 438 исходных PNG и прежние кандидаты сохранены. [Сравнение](candidates/M08.2/README.md) · [Условия и границы проверок](testing-handoff.md#m08-2).

<a id="m08-3"></a>
### M08.3 · Запуск и выход

При запуске приложение проверяет сохранённый аккаунт без искусственной задержки. После сбоя доступен повтор. Пока проверка идёт, второй запрос заблокирован. При истечении сессии приложение очищает локальные данные входа и открывает авторизацию. Вернуться к прежнему экрану кнопкой «Назад» нельзя.

При явном выходе локальный сеанс завершается до ответа сервера. Если сервер не подтвердил отзыв токена, на экране входа появляется предупреждение. Оно относится только к этому выходу.

[Сравнение](candidates/M08.3/README.md) · [Условия и границы проверок](testing-handoff.md#m08-3)

<a id="m08-4"></a>
### M08.4 · Обзор сервера

Из меню главной открывается вкладка «Обзор». Видны первые три правила с пояснениями. Остальные раскрываются на месте. Для каждого документа отдельно доступны текст, ссылка с доменом или пояснение об отсутствии документа. Повтор загрузки одного раздела сохраняет остальные. При смене вкладки сохраняются её позиция прокрутки и раскрытые разделы.

Обновлена общая шапка с вкладками. Работа над самими объявлениями остаётся в M08.5.

[Сравнение](candidates/M08.4/README.md) · [Условия и границы проверок](testing-handoff.md#m08-4)

<a id="m08-5"></a>
### M08.5 · Объявления сервера

«Обзор» и «Объявления» сохраняют независимые позиции прокрутки. Прочтение отмечается только по кнопке. У реакции видны серверный счётчик и собственный выбор. Если реакции отключены, видны только данные сервера и пояснение.

При потере ответа сначала доступна проверка состояния. Повтор загрузки после подтверждённой записи выполняет только GET. Если сервер временно отдаёт прежнее состояние, приложение сохраняет подтверждённые действия до согласования с ответом и не вычисляет счётчики за сервер.

[Сравнение](candidates/M08.5/README.md) · [Условия и границы проверок](testing-handoff.md#m08-5)

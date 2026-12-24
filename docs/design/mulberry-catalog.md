# M01 · Каталог «Шелковица»

[Пакет дизайна](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/) · [План](migration-core.md#m01) · [Атлас A2](atlas-resources.md) · [Исходный интерфейс](catalog.html)

## Применение после M08

[Индекс сравнений](review.html) · [Передача M09.3](m09-3.md) · [Инвентаризация M09.2](m09-2.md) · [Пример в product-designer](../../.agents/skills/product-designer/SKILL.md) · [Сверка маршрутов](m09-1.md) · [Кандидаты по итерациям](candidates/)

| Задача | Действующий пример |
|---|---|
| Шапка с возвратом и фокусом | [QuotesContent](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/quotes/QuotesContent.kt) передаёт AtlasIcon.EDITOR_BACK в TackleScreenTemplate внутри MulberryTheme |
| Повтор чтения страницы | [StatusListContent](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/statuslist/StatusListContent.kt) передаёт идентификатор отказа из модели в onRetryRead |
| Активные действия | [StatusActionsRow](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/StatusActionsRow.kt) и [PostMenu](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/PostMenu.kt) используют PostToggle. В [сцене CandidateAtlasActions](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryMenuPreviews.kt) показаны обе команды закладки |
| Узкая и широкая навигация | [AdaptiveNavigation](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/custom/navigation/AdaptiveNavigation.kt) выбирает панель, обе используют значки AtlasTab |

## Сцены в двух темах

Названия в таблице идут после `CatalogMulberry`. [ScreenTest](../../shared/compose/src/androidUnitTest/kotlin/com/sedsoftware/tackle/compose/ScreenTest.kt) создаёт пару light и dark для каждой функции. У M01.1–M01.6 есть 18 текущих пар и одна историческая пара палитры до Inter. Пропусков темы в этих семействах нет. Кандидаты ждут приёмки. Для повторной записи используйте [режим кандидатов](testing-handoff.md), сохраняя исходные эталоны.

| ID | Сцена | Образец и исходник | Светлая | Тёмная |
|---|---|---|---|---|
| M01.1 | — | [Палитра до Inter](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryPreview.kt) | [PNG](candidates/M01.1/CatalogMulberry-light.png) | [PNG](candidates/M01.1/CatalogMulberry-dark.png) |
| M01.2 | — | [Палитра с Inter](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryPreview.kt) | [PNG](candidates/M01.2/CatalogMulberry-light.png) | [PNG](candidates/M01.2/CatalogMulberry-dark.png) |
| M01.2 | Type | [Шаблон, геометрия и шрифты · 360 dp](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryTypographyPreviews.kt) | [PNG](candidates/M01.2/CatalogMulberryType-light.png) | [PNG](candidates/M01.2/CatalogMulberryType-dark.png) |
| M01.2 | Type130 | [320 dp · 130%](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryTypographyPreviews.kt) | [PNG](candidates/M01.2/CatalogMulberryType130-light.png) | [PNG](candidates/M01.2/CatalogMulberryType130-dark.png) |
| M01.2 | Type160 | [320 dp · 160%](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryTypographyPreviews.kt) | [PNG](candidates/M01.2/CatalogMulberryType160-light.png) | [PNG](candidates/M01.2/CatalogMulberryType160-dark.png) |
| M01.3 | Icons | [A2, вкладки, действия и «Искра»](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryIconsPreview.kt) | [PNG](candidates/M01.3/CatalogMulberryIcons-light.png) | [PNG](candidates/M01.3/CatalogMulberryIcons-dark.png) |
| M01.4 | Buttons | [Compact и Regular, отключение и загрузка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) | [PNG](candidates/M01.4/CatalogMulberryButtons-light.png) | [PNG](candidates/M01.4/CatalogMulberryButtons-dark.png) |
| M01.4 | Fields | [Ввод, поиск, «О себе», ошибка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) | [PNG](candidates/M01.4/CatalogMulberryFields-light.png) | [PNG](candidates/M01.4/CatalogMulberryFields-dark.png) |
| M01.4 | Choices | [Переключатель, флажок и радиокнопка](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) | [PNG](candidates/M01.4/CatalogMulberryChoices-light.png) | [PNG](candidates/M01.4/CatalogMulberryChoices-dark.png) |
| M01.4 | Controls160 | [Длинные подписи · 160%](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) | [PNG](candidates/M01.4/CatalogMulberryControls160-light.png) | [PNG](candidates/M01.4/CatalogMulberryControls160-dark.png) |
| M01.4 | Focus | [Клавиатурный фокус · 160%](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryControlPreviews.kt) | [PNG](candidates/M01.4/CatalogMulberryFocus-light.png) | [PNG](candidates/M01.4/CatalogMulberryFocus-dark.png) |
| M01.5 | Dropdown | [Меню Desktop A](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryMenuPreviews.kt) | [PNG](candidates/M01.5/CatalogMulberryDropdown-light.png) | [PNG](candidates/M01.5/CatalogMulberryDropdown-dark.png) |
| M01.5 | Sheet160 | [Мобильная шторка C · 160%](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryMenuPreviews.kt) | [PNG](candidates/M01.5/CatalogMulberrySheet160-light.png) | [PNG](candidates/M01.5/CatalogMulberrySheet160-dark.png) |
| M01.5 | Messages | [Уведомления B и C с действием и без него](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryMenuPreviews.kt) | [PNG](candidates/M01.5/CatalogMulberryMessages-light.png) | [PNG](candidates/M01.5/CatalogMulberryMessages-dark.png) |

<a id="m01-6"></a>

## M01.6 · Состояния списка

[Решение D05.7](README.md#d05-7) · [Макет](feed-states.html) · [Компоненты](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/state/) · [Превью](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryStatePreviews.kt) · [Пример подключения](../../.agents/skills/product-designer/SKILL.md#подключение-m01)

Пять новых пар записаны при ширине 320 dp. В интерактивном превью повтор меняет соответствующую ошибку на загрузку без таймера и сети.

| Сцена | Что проверить | Светлая | Тёмная |
|---|---|---|---|
| Loading | B · три скелетона, одна доступная подпись загрузки | [PNG](candidates/M01.6/CatalogMulberryLoading-light.png) | [PNG](candidates/M01.6/CatalogMulberryLoading-dark.png) |
| Empty | B · тематическая «Искра», пояснение, поиск людей только для ленты подписок | [PNG](candidates/M01.6/CatalogMulberryEmpty-light.png) | [PNG](candidates/M01.6/CatalogMulberryEmpty-dark.png) |
| Failure160 | B · причина и повтор при первом отказе, крупный текст | [PNG](candidates/M01.6/CatalogMulberryFailure160-light.png) | [PNG](candidates/M01.6/CatalogMulberryFailure160-dark.png) |
| Sections | C · неподвижная полоса, пустая секция без действия, ошибка с повтором | [PNG](candidates/M01.6/CatalogMulberrySections-light.png) | [PNG](candidates/M01.6/CatalogMulberrySections-dark.png) |
| Page160 | C · сохранённый пост и перенос повтора под причину при крупном тексте | [PNG](candidates/M01.6/CatalogMulberryPage160-light.png) | [PNG](candidates/M01.6/CatalogMulberryPage160-dark.png) |

## Выбор компонента

- Оберните переносимую область в [MulberryTheme](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/theme/MulberryTheme.kt) внутри TackleTheme. [TackleScreenLayout](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/layout/TackleScreenLayout.kt) оставляет шапку за пределами тела. Состояние Screen занимает ограниченную по высоте область тела и само прокручивает длинный текст. Embedded вставляется в прокручиваемое содержимое.
- Передайте MulberryLoading локализованную подпись. Для загрузки и обеих кнопок повтора пустые и пробельные подписи вызывают IllegalArgumentException. Для встроенной полосы передайте настройку reduceMotion. Скелетоны всегда статичны. Для успешной пустой выдачи используйте MulberryEmpty с необязательным AtlasIcon и MessageAction. Подпись действия должна быть непустой.
- Для первого отказа или отказа секции передайте MulberryFailure причину и повтор чтения. Для сбоя следующей страницы добавьте MulberryPageFailure в конец списка. Не скрывайте посты при обновлении. При изменении причины отказа единственная область liveRegion обновляет текст причины. Заголовок остаётся заголовком.
- Владельцы экранов отвечают за сетевые запросы, маршруты и локализацию. Для приёмки M02.3 проверить повтор чтения, переход к поиску и сохранение позиции. Проверки системного движения, фокуса и диктора на устройствах остаются открытыми.

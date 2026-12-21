# Проверка Tackle DESIGN.3 на Windows · M01.1–M01.6

Ты отвечаешь за проверку палитры, Inter, общей компоновки, атласа A2, форм, меню, сообщений и состояний ленты в рабочей копии djkovrik/Tackle на Windows. Общайся на русском. Изучи AGENTS.md, .agents/skills/project-architect/SKILL.md, product-designer и visual-testing. Только главный архитектор запускает Gradle. Не публикуй изменений и не проводи приёмку других этапов.

1. Проверь git status, текущую ветку, git worktree list и историю. Сохрани локальные изменения пользователя. Получи origin/feature/redesign обычным fetch. Найди согласованный коммит M01.6 по docs/design/implementation-progress.md и истории. Если его ещё нет, сообщи об этом. Не подменяй его исходной ревизией или другой веткой.
2. Для проверки создай изолированное дерево через git worktree add --detach с новым свободным путём и проверенным SHA. В нём выполни git lfs pull и git lfs fsck, проверь JDK 21, toolchain 17 и Android SDK 35. Для старых эталонов используй SHA 5f1033b770cf5ea5ecf65107a53af26bcd719994. Сверь D01.1–D05.7 в docs/design/README.md, строки M01.1–M01.6 в migration-core.md и testing-handoff.md.
3. В PowerShell из корня изолированной копии выполни команды по очереди. Проверь окно Tackle, читаемость исходного экрана и смену системной темы. Восстанови исходную настройку Windows, закрой приложение. Новые цвета подключаются выборочно.

```powershell
.\gradlew.bat :composeApp:compileKotlinDesktop :shared:compose:compileDebugKotlinAndroid
.\gradlew.bat :shared:compose:desktopTest --tests "*Mulberry*Test*" :shared:compose:testDebugUnitTest --tests "*Mulberry*Test*"
.\gradlew.bat :composeApp:run
```

4. В том же изолированном дереве запиши и проверь только кандидатов. Затем сравни старые сцены с эталонами.

```powershell
.\gradlew.bat :shared:compose:recordPaparazziDebug "-Papp.cash.paparazzi.tackleCandidates=true" --tests "*CatalogMulberry*"
.\gradlew.bat :shared:compose:verifyPaparazziDebug "-Papp.cash.paparazzi.tackleCandidates=true" --tests "*CatalogMulberry*"
.\gradlew.bat :shared:compose:verifyPaparazziDebug --tests "*CatalogButtons*" --tests "*CatalogFields*" --tests "*CatalogProgress-*" --tests "*CatalogPickers-*" --tests "*HomeTimeline-*" --tests "*Preferences-*" --tests "*AttachmentDetails-*" --tests "*ReaderMenu-*" --tests "*AuthorMenu-*" --tests "*SnackbarOffline-*" --tests "*SnackbarScheduleError-*"
.\gradlew.bat :shared:compose:verifyPaparazziDebug --tests "*ExploreLoading-*" --tests "*ListTimelineEmpty-*" --tests "*AlertsError-*" --tests "*InboxPageError-*"
git status --short
git diff --stat
```

Сверь отсутствие изменений исходных пар. Сохрани 36 снимков `*CatalogMulberry*` из shared/compose/src/test/snapshots/images отдельно от принятых эталонов. Сопоставь их с кандидатами Linux в docs/design/candidates/M01.2, docs/design/candidates/M01.3, docs/design/candidates/M01.4, docs/design/candidates/M01.5 и docs/design/candidates/M01.6. Для просмотра всех пар используй docs/design/mulberry-catalog.md. Для сравнения с прежней типографикой используй пару CatalogMulberry из docs/design/candidates/M01.1.

5. Открой обе темы. Сверь хэштег, текст, обе кнопки, нейтральную цитату с цветной линией, значки и подписи предупреждения и ошибки. Проверь три пары CatalogMulberryType при 100%, 130% и 160%, перенос времени, кириллицу, эмодзи, 雨 и доступность последней кнопки. В приложении пока открывается прежний экран входа. Paparazzi воспроизводит Android, поэтому отдельно укажи, удалось ли проверить подстановку шрифтов в Desktop. Для CatalogMulberryIcons проверь обе темы, единый контур «Главной», фоновую подложку, три пары действий и прозрачность «Искры» по docs/design/atlas-resources.md. Укажи отдельно, удалось ли проверить перенос фокуса стрелками, Home и End, диктор, прокрутку при 200 dp и смену выбора при отключённых анимациях. Сверь кнопки Compact и Regular, ошибку адреса, очистку поиска и три вида выбора. Проверь переносы при 160% на 320 dp. В CatalogMulberryFocus сравни обе кнопки и проверь контрастный зазор 2 dp вокруг заливки первой. Воспроизведи сценарии MulberryControlsTest, отдельно укажи доступность при работе с клавиатурой и диктором. Проверь CatalogMulberryDropdown, CatalogMulberrySheet160 и CatalogMulberryMessages. Запусти MulberryMenuTest. Отдельно отметь фокус после выбора и Escape, доступность повтора только с обработчиком. Проверь локализованное состояние кнопки и имя панели. Фокус клавиатуры и фокус диктора фиксируй отдельно. Статичные сцены показывают содержимое. Системные окна, привязку к экрану и позицию сообщения над навигацией проверяй после миграции в M02. Проверь Loading, Empty, Failure160, Sections и Page160. Сверь обновление причины ошибки при неизменном заголовке, длинные строки RU и EN, доступность повтора на узком экране, переносы и сохранение записи над ошибкой страницы. Укажи отдельно результаты MulberryStateTest и проверки настоящей ленты после M02.3. Дай ссылки на файлы, результаты команд, SHA, версии Windows и JDK, список расхождений и непроверенных сценариев. Системные панели Android и iOS проверяются отдельно. Не отмечай их пройденными по результатам Windows.

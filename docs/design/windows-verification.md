# Проверка Tackle DESIGN.3 на Windows · M01.1 и M01.2

Ты отвечаешь за проверку палитры, Inter и общей компоновки в рабочей копии djkovrik/Tackle на Windows. Общайся на русском. Изучи AGENTS.md, .agents/skills/project-architect/SKILL.md, product-designer и visual-testing. Только главный архитектор запускает Gradle. Не публикуй изменений и не проводи приёмку других этапов.

1. Проверь git status, текущую ветку, git worktree list и историю. Сохрани локальные изменения пользователя. Получи origin/feature/redesign обычным fetch. Найди согласованный коммит M01.2 по docs/design/implementation-progress.md и истории. Если его ещё нет, сообщи об этом. Не подменяй его исходной ревизией или другой веткой.
2. Для проверки создай изолированное дерево через git worktree add --detach с новым свободным путём и проверенным SHA. В нём выполни git lfs pull и git lfs fsck, проверь JDK 21, toolchain 17 и Android SDK 35. Для старых эталонов используй SHA 5f1033b770cf5ea5ecf65107a53af26bcd719994. Сверь D01.1–D03.2 в docs/design/README.md, строки M01.1 и M01.2 в migration-core.md и testing-handoff.md.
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
.\gradlew.bat :shared:compose:verifyPaparazziDebug --tests "*CatalogButtons*" --tests "*CatalogFields*" --tests "*HomeTimeline-*" --tests "*Preferences-*" --tests "*AttachmentDetails-*"
git status --short
git diff --stat
```

Сверь отсутствие изменений исходных пар. Сохрани восемь снимков *CatalogMulberry* из shared/compose/src/test/snapshots/images отдельно от принятых эталонов. Сопоставь их с кандидатами Linux в docs/design/candidates/M01.2. Для сравнения с прежней типографикой используй пару CatalogMulberry из docs/design/candidates/M01.1.

5. Открой обе темы. Сверь хэштег, текст, обе кнопки, нейтральную цитату с цветной линией, значки и подписи предупреждения и ошибки. Проверь три пары CatalogMulberryType при 100%, 130% и 160%, перенос времени, кириллицу, эмодзи, 雨 и доступность последней кнопки. В приложении пока открывается прежний экран входа. Paparazzi воспроизводит Android, поэтому отдельно укажи, удалось ли проверить подстановку шрифтов в Desktop. Дай ссылки на файлы, результаты команд, SHA, версии Windows и JDK, список расхождений и непроверенных сценариев. Системные панели Android и iOS проверяются отдельно. Не отмечай их пройденными по результатам Windows.

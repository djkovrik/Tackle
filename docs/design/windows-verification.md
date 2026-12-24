# Задание агенту Windows · Tackle DESIGN.3, M01–M09

Сергей поручает тебе самостоятельную проверку Windows. Отвечай по-русски. Роль — project-architect, только ты запускаешь Gradle. Прочти AGENTS.md, .agents/skills/{project-architect,product-designer,visual-testing}/SKILL.md, docs/mvp-roadmap.md и документы docs/design — README, decisions, migration, migration-core, migration-features, implementation-progress, testing-handoff, m09-1, m09-2, m09-3, review-matrix и [исходный протокол Windows](baseline/windows/README.md#recheck). Проверь каждую применимую строку 82 ID. Ни Linux/Xvfb, ни CI, ни прежние прогоны не заменяют этот отчёт. Не меняй продукт, эталоны или историю Git, не публикуй результаты наружу. Отдай воспроизводимые дефекты оркестратору.

## Изоляция и точная версия

Работай в одноразовой Windows VM со снимком либо в выделенной тестовой учётной записи без пользовательских данных. Для MSI с системной установкой нужна изолированная VM. Проверь доступ к указанной копии, не меняй её владельца или разрешения. У Desktop [Preferences.userRoot()](../../shared/settings/src/desktopMain/kotlin/com/sedsoftware/tackle/settings/SharedSettingsFactory.kt) общий для профиля, включая данные входа. Отдельная папка, worktree и -Duser.home не изолируют реестр HKCU. Разделяй профили Windows или возвращай чистый снимок между сценариями. Не экспортируй и не очищай чужие Preferences. Используй отдельные файлы, каталог загрузок, браузер и буфер. Не запрашивай и не выводи секреты, токены, URL с кодами, содержимое настроек, реальные адреса, личные файлы или полные логи. Для реального входа запроси согласие и передай ввод Сергею. Перед записями согласуй точные действия, аудиторию и уборку, включая автоматическую загрузку при выборе файла, отметки чтения, OAuth, push и удаление. До согласования используй стенд и тестовые данные.

Проверяемый коммит кода — [4bb8ed09](https://github.com/djkovrik/Tackle/commit/4bb8ed0977e4d0849690ad25feed177ce6c0034e). Коммит документации может быть новее. Используй PowerShell 7.4 или новее. Проверяй код завершения каждой внешней команды, при ошибке не засчитывай зависимые шаги. Не используй force, reset, clean, stash, checkout поверх рабочей копии, merge, rebase, push. При несовпадении pin останови запуск приложения и сообщи факты.

~~~powershell
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true  # PowerShell 7.4+
$pin = '4bb8ed0977e4d0849690ad25feed177ce6c0034e'
if ($pin -cnotmatch '^[0-9a-f]{40}$') { throw 'Нет точного SHA' }
Set-Location 'D:\Sources\Android\Tackle'
git status --short --branch
git worktree list
git log -3 --oneline
if ((git remote get-url origin) -notmatch '^(https://|git@|ssh://git@)github\.com[:/]djkovrik/Tackle(\.git)?$') { throw 'Проверить origin' }
git fetch origin feature/redesign
if ($LASTEXITCODE) { throw 'fetch' }
git merge-base --is-ancestor $pin FETCH_HEAD
if ($LASTEXITCODE) { throw 'pin вне feature/redesign' }
git merge-base --is-ancestor 16b0d8299fd60cd3e526593f3766cfe9c8ea2986 $pin
if ($LASTEXITCODE) { throw 'неверная база' }
git show -s --format='%H %s' $pin
$tree = "D:\Sources\Android\Tackle-check-$($pin.Substring(0,10))"
if (Test-Path $tree) { throw 'Выбери новый свободный путь' }
git worktree add --detach $tree $pin
if ($LASTEXITCODE) { throw 'worktree' }
Set-Location $tree
if ((git rev-parse HEAD) -cne $pin) { throw 'HEAD' }
git lfs version
git lfs pull origin
git lfs fsck
if (git status --porcelain) { throw 'Новое дерево не чистое' }
git lfs ls-files --size | Measure-Object
git status --short
java -version
.\gradlew.bat --version
.\gradlew.bat -q javaToolchains
py -3 tools/check_design3.py
~~~

Сохрани список dirty путей исходного дерева без содержимого. Убедись, что новое дерево чисто. Проверь JDK 21 в JAVA_HOME и у wrapper, toolchain 17, Android SDK 35, Git LFS, Python 3, WiX для jpackage, разрядность Windows/JDK, доступный аудиовыход. Не копируй local.properties, подписи и секреты из рабочего проекта. Если Python недоступен, проверь Git LFS, имена и хэши отдельно. Недоступные части перечисли, продолжи независимые проверки.

## Сборки и два обязательных запуска Windows

До первого запуска выдели отдельный профиль браузера и пустой пользовательский раздел Java Preferences в изолированном HKCU. Убедись, что в профиле VM нет старого сеанса. Одного worktree недостаточно. AuthStore проверяет сохранённый сеанс при старте, а TackleDatabase.db создаётся в java.io.tmpdir. Не копируй, не читай и не удаляй чужие Preferences или базу. Задай новый приватный каталог внутри тестового профиля, проверь его ACL. Повтори для независимых запусков, если они не должны делить данные.

~~~powershell
$private = Join-Path $env:LOCALAPPDATA ("Tackle-check-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $private | Out-Null
Get-Acl $private | Format-List Owner,Access
$env:TEMP = $private
$env:TMP = $private
$env:JAVA_TOOL_OPTIONS = '-Djava.io.tmpdir="' + $private + '"'
~~~

Проверь эффективные java.io.tmpdir и user.home у JVM приложения в каждом варианте, включая образ и установленный MSI. Например, из второго окна PowerShell выполни `jcmd <PID> VM.system_properties | Select-String '^(java.io.tmpdir|user.home)='` для PID проверяемого приложения. При недоступности jcmd проверь пути файлов и обращения к HKCU через Process Monitor с фильтром по процессу. Для MSI запускай установленный exe из настроенной оболочки. У ярлыка Пуска среда может отличаться. Не продолжай без подтверждения изоляции. Не изменяй глобальную среду Windows.


~~~powershell
.\gradlew.bat assembleDebug
.\gradlew.bat "-Ptackle.pushRelay=https://2.27.127.117:19443" :composeApp:assembleDebug
.\gradlew.bat "-Ptackle.pushRelay=" :composeApp:assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat :composeApp:compileKotlinDesktop :composeApp:desktopJar desktopTest
.\gradlew.bat detekt
.\gradlew.bat koverXmlReport
.\gradlew.bat -q printLineCoverage
.\gradlew.bat :composeApp:dependencies --configuration desktopRuntimeClasspath | Select-String 'org.openjfx'
.\gradlew.bat :composeApp:run
~~~

Сохрани каждый APK до перезаписи в отдельном каталоге прогона, проверь PUSH_RELAY в generated BuildConfig. Адрес только для тестовой сборки. Не вызывай сервис без согласования. Зафиксируй JDK процесса, версии JavaFX base/graphics/media/swing 21.0.13 и фактические классификаторы win для x64, отсутствие mac-aarch64. Проверь реальные JAR и нативные библиотеки. Пройди сценарии ниже в полном JDK, выйди штатно. Затем отдельно собери образ.

~~~powershell
.\gradlew.bat :composeApp:createDistributable
$dist = 'composeApp\build\compose\binaries\main'
$runtime = Join-Path $dist 'app\com.sedsoftware.tackle\runtime'
Get-Content "$runtime\release" | Select-String '^MODULES='
& "$env:JAVA_HOME\bin\jimage.exe" list "$runtime\lib\modules" | Select-String '^Module: (jdk.accessibility|jdk.httpserver|jdk.unsupported|jdk.unsupported.desktop|java.desktop|java.sql)$'
.\gradlew.bat :composeApp:runDistributable
.\gradlew.bat :composeApp:packageMsi
Get-ChildItem "$dist\msi" -Filter *.msi | Get-FileHash -Algorithm SHA256
~~~

Если путь отличается, найди runtime и MSI в выводе задач именно этого прогона. Проверь все шесть модулей по MODULES или jimage. Проверь запуск, JAB, медиа и штатный выход из образа. После разрешения на установку в VM установи проверенный MSI интерактивно, запусти установленный exe из меню «Пуск» без подмены runtime. Сверь путь загруженной jvm.dll, release установленного runtime, состав app, запуск повторно и выход. Повтори весь набор ниже отдельно на установленной копии. Результаты full JDK, runDistributable и installed MSI записывай раздельно. Успех Gradle не доказывает работоспособность окна. Проверь APK обоих вариантов, desktopJar, JAR зависимостей образа и установки, MSI после установки по [M09.2](testing-handoff.md#m09-2), включая 51 A2 WebP, 12 TTF, оба OFL, NOTICE зависимостей и provenance Open Sans 3.003, Inter 2016/2020 и атласа. Совпадение байтов не подтверждает права.

## Ручной проход

1. Проверь Java Access Bridge и NVDA с Speech Viewer на известном доступном приложении Java Swing, затем Tackle. [Инструкция JetBrains](https://kotlinlang.org/docs/multiplatform/compose-desktop-accessibility.html#enabling-accessibility-on-windows). Только в выделенной среде при необходимости запомни состояние, выполни `& "$env:JAVA_HOME\bin\jabswitch.exe" /enable`, перезапусти процессы и повтори контроль. Если контроль не работает, отдели проблему среды. Для каждого запуска запиши имена, роли, состояния, порядок чтения и клавиатурный фокус отдельно. Проверь заголовки, выбранную вкладку, ошибки, повтор, счётчики, отсутствие дублей, Tab/Shift+Tab, стрелки, Home/End, Enter, Escape, меню, Back, восстановление инициатора и ближайший пост при исчезновении строки.
2. Светлая и тёмная, RU/EN, длинные строки, кириллица и emoji. Меняй Windows Text size отдельно от Display scale, записывай фактические density, fontScale и доступную ширину Compose в dp без рамки. На 320 dp и 100/130/160% проверь прокрутку, фокус, последнюю команду и цели ≥48 dp. На 599/600/839/840 dp проверь низ → 72 dp → 72 dp → 208 dp, при нехватке места для надписей возврат к 72 dp с подсказками. Сохрани вкладку, позицию, ввод при resize и смене монитора. Если ОС не даёт требуемый размер или масштаб, не засчитывай имитацию за нативную проверку.
3. Выполни [всю M09.1](m09-1.md), D08.71 во всех входах, свой/чужой/продвижение, права оригинала и stale команды. D08.72 — крестик и Alt+F4 в чистом окне и для каждой строки dirty/pending. Включи редакторы поста, ответа, цитаты, DIRECT, правки, вложений, даты и очереди, каталога, коллекции и участника, списков, профиля, подписки, заметки, тегов, рекомендаций, фильтра, жалобы, политики уведомлений. Проверь скрытую вкладку, несколько одинаковых и разных форм, локальное подтверждение, смену сеанса или ревизии. Один диалог без текста черновика, Stay/«Остаться» в фокусе, Enter/Escape сохраняют ввод, курсор и выделение. Отдельный отказ без записи. При pending, включая удаление, очистку кеша, запросы, входящие и объявления, два закрытия и успех/отказ не вызывают отложенный выход. Требуется новый запрос. Push применим на Android.
4. Возьми существующие разрешённые обычные URL MP3, MP4 и GIFV, H.264/AAC по применимости. Не генерируй музыку или аудио. Сергей ранее подтвердил четыре обычных MP3. Повтори на текущих сборках. Скролл без автозапуска звука, Play, реальный звук, пауза, seek, resume, конец, повтор, ошибка и retry, быстрая смена A→B→A, уход и освобождение. Видео проверь с первого кадра без звука, включение звука для MP4, GIFV без аудио, возврат к источнику. Сохраняем JavaFX. Медленный/оборванный поток, неизвестная длина и связанные seek — отдельная [RELEASE.2](testing-handoff.md#desktop-audio-release), не блокируют редизайн. В редакторе и профиле проверь отмену выбора, один/несколько файлов, ALT, фокус, удаление первой/последней миниатюры. В просмотрщике проверь отмену сохранения и Save в новый файл, размер и открытие, отказ доступа и повтор.

## Android Paparazzi на Windows

В чистом временном дереве до promotion. Сохраняй отчёт и XML после каждой задачи отдельно. При расхождении продолжи независимые шаги. Не записывай обычные эталоны.

~~~powershell
.\gradlew.bat :shared:compose:verifyPaparazziDebug
.\gradlew.bat :shared:compose:recordPaparazziDebug "-Papp.cash.paparazzi.tackleCandidates=true"
.\gradlew.bat :shared:compose:verifyPaparazziDebug "-Papp.cash.paparazzi.tackleCandidates=true"
py -3 tools/check_design3.py --renders
git diff --exit-code -- shared/compose/src/test/snapshots/images docs/design/candidates
git status --short --untracked-files=no
~~~

[Индекс](review.html) — 879 пар кандидатов, из них 217 с оригиналом, 662 без. Только migrated получает дополнительный префикс Candidate. Обычные CatalogFields и CatalogPickers дают 4 проверки. После записи ожидай 438 исходных + 1758 временных = 2196 PNG в images, отдельно 2570 архивных PNG в docs/design/candidates. Сравни Windows с последними сохранёнными версиями, отличи метаданные PNG от пикселей, проверь shared/compose/build/paparazzi/failures. Запись и verify на одной машине показывают повторяемость. Решение по снимкам принимает Сергей отдельно.

Дай таблицу «ID · SHA · ОС/JDK/архитектура · запуск · настройки · шаги · ожидаемо · факт · PASS/FAIL/BLOCKED/N/A · безопасное доказательство · повтор». Укажи команды, версии, хэши, ошибки, ограничения и отдельный вердикт MSI. Восстанови настройки тестовой среды и исходное состояние JAB либо верни снимок VM. Не трогай основную копию и чужие профили.

# DESIGN.1 · iOS

21 декабря 2026 · [Матрица хостов](../../host-baseline.md) · macOS 15.7.7, Intel · Xcode 26.1.1 (17B100) · iPhone 17 Simulator, iOS 26.1, светлая тема, ru-RU.

<a id="build"></a>

После DESIGN.1 управление изменилось. См. [историю и повторную проверку плеера](playback.md). Ниже сохранены результаты до исправления.

## Сборка исходной ревизии

На `927064861f252db18e305ce7be3af79420c3c89e` ожидали получить Tackle.app для симулятора. Из корня репозитория запустили сборку Debug с JDK 21.0.10. Фаза Compile Kotlin Framework вызывает `./gradlew :composeApp:embedAndSignAppleFrameworkForXcode` (Gradle 8.11.1).

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17,OS=26.1' \
  -derivedDataPath /private/tmp/TackleDESIGN1 CODE_SIGNING_ALLOWED=NO build
```

Сборка остановилась до запуска приложения. Из журнала удалены локальные пути.

```text
> Task :shared:component:editor:child:attachments:compileKotlinIosX64 FAILED
warning: KLIB resolver: Skipping '…/filekit-core-iosx64/0.10.0/…/filekit-core-iosX64Main.klib'. Incompatible ABI version. The current default is '1.201.0', found '2.2.0'. The library was produced by '2.2.0' compiler.
```

Архив FileKit присутствует. Kotlin/Native 2.1.0 не читает его ABI. В манифестах `kotlinx-io-core` и `kotlinx-io-bytestring` 0.8.0 для iosX64 также указан ABI 2.2.0. В `44a8527` уже были закреплены Kotlin 2.1.0 и FileKit 0.10.0. Коммит `8158f88` добавил в каталог версий JavaFX для Desktop и сохранил на [iOS](https://github.com/djkovrik/Tackle/blob/0d2b3a5/shared/compose/src/iosMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AttachmentPlayer.kt) mediaplayer-kmp 2.0.9. Ошибка в модуле вложений редактора не проверяет работу плеера.

## Восстановление сборки

В отдельной копии `9270648` воспроизвели цепочку ошибок и проверили исправления с тем же Xcode. Изменения собраны в `b41a32040bec6c5d06dcfaa24da371b945cecfb1`.

- Kotlin 2.2.21 [поддерживает Xcode 26](https://kotlinlang.org/docs/whatsnew2220.html) и прочитал FileKit. При конфигурации проекта плагин complete-kotlin 1.1.0 упал в `TargetsHandler.kt:46` при приведении null к Named. Убрали плагин, заменили устаревший блок kotlinOptions на compilerOptions с прежней целью JVM 11. Для тестов подключили [Mokkery 2.10.2](https://github.com/lupuuss/Mokkery/releases/tag/v2.10.2).
- Для UIKit в PlatformToolsFactory указали тип пустого словаря параметров открытия ссылки и импортировали popoverPresentationController. Ошибки компиляции iosX64 устранены.
- При компоновке Kotlin/Native сообщил `Allocation of Obj-C class … PresentationContext … should have been lowered`. В IosAuthFlowFactory оставили один экземпляр провайдера окна авторизации в поле фабрики, заменив Kotlin object на класс с базовым NSObject. Разбор ответа OAuth не меняли.
- Пробная сборка Debug для iPhone 17 завершилась успешно. В рабочей ветке прошли все 47 тестов `./gradlew :shared:component:editor:child:attachments:testDebugUnitTest`. Это проверка тестового плагина и логики вложений. Системный выбор файлов требует отдельной проверки в симуляторе.

Сборка из рабочей ветки также завершилась с `BUILD SUCCEEDED`. Установка и запуск на загруженном iPhone 17:

```sh
xcrun simctl install "iPhone 17" /private/tmp/TackleDESIGN1/Build/Products/Debug-iphonesimulator/Tackle.app
xcrun simctl launch "iPhone 17" com.sedsoftware.tackle.Tackle -AppleLanguages '(ru)' -AppleLocale ru_RU
```

Портретный экран 1206 × 2622 px (402 × 874 pt, 3×). После ручного входа на mastodon.social открылась домашняя лента. Снимки получены через `simctl io screenshot`, промежуточные кадры — из `simctl io recordVideo`. В ленте и редакторе оставлены фрагменты без данных аккаунта.

<a id="gif"></a>

## GIFV · b41a320

Ожидали открыть ролик из ленты, увидеть движение и проверить повтор. На [превью](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifPreview.png) видны кнопка запуска, GIF и ALT. Открыли дважды в одном процессе с возвратом крестиком. На повторном открытии после [чёрного прямоугольника](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifLoading.png) появились [первый наблюдаемый кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifStart.png) и [следующий кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifPlay.png) с изменившимися звёздами и положением кота. Дополнительного нажатия не потребовалось.

Циклического повтора не наблюдали. При первом просмотре три снимка через 3 с попарно совпали целиком. При втором на отметках 5,623 и 29,985 с записи осталась та же [конечная поза](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifEnd.png). После нажатия на область плеера панель не появилась. Доступны закрытие и скачивание, под кадром видно Test gif. Скачивание не запускали. Результат относится к тестовому GIFV.

## Падение при создании поста · b41a320

Ожидали пустой редактор. Дважды после нажатия «Новый пост» приложение завершилось с SIGABRT. Второй раз сразу после перезапуска, без открытия медиа. Сессия сохранилась. Сокращённый стек второго запуска:

```text
kotlin.native.internal.FileFailedToInitializeException
  com.sedsoftware.tackle.compose.ui.editor.EditorContent
Caused by: kotlin.text.PatternSyntaxException: No such character class
  kotlin.text.regex.AbstractCharClass.Companion.getPredefinedClass
```

Проверка на Kotlin/Native 2.2.21 исключила первоначальную гипотезу о классе букв. Разбор `\p{L}` прошёл, а `\p{N}` вызвал то же исключение, что и при инициализации editorTags. В Lexer.kt односимвольное имя N превращается в IsN, которого нет в таблице AbstractCharClass.kt. Этот шаблон присутствовал в редакторе до `8158f88`.

В подсветке и проверке адресата заменили только числовой класс на Nd, Nl и No. На Native распознаны 3, Ⅳ и ². В проверке адресата перенесли исключение символов перед @ в отрицательную ретроспективную проверку. Контрольный пример на Native подтвердил, что адрес почты и ссылка на профиль больше не принимаются за получателя, а упоминания с кириллическим и японским доменами распознаются.

## Повторная проверка · 0d2b3a5

Дальнейшие сценарии выполнены на `0d2b3a5845c3ad3468a285aadb42b9653381387e`. С теми же параметрами Xcode собрал Debug. Прошли Detekt, 37 тестов utils и 113 тестов editor (`./gradlew :shared:utils:testDebugUnitTest :shared:component:editor:testDebugUnitTest detekt`). После установки поверх предыдущей версии приложение задержалось на «Пожалуйста, подождите…» более двух минут. В журнале были сетевые таймауты. После перезапуска открылась лента без повторной авторизации. Причину задержки не установили. Повторить при проверке запуска по D08.68.

<a id="picker"></a>

### Системный выбор

Ожидали открыть редактор, отменить выбор без изменений и добавить один или несколько локальных файлов. «Новый пост» открылся без падения. Скрепка вызвала [«Недавние»](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/picker.png). Крестик вернул в [пустой редактор](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/empty.png). В «Обзор» → «На iPhone» → [Tackle DESIGN.1](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/files.png) лежат копии [single-sample.png](../../single-sample.png) и [video-sample.png](../../video-sample.png) под именами a.png и b.png. Сначала [выбрали один](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/selectOne.png), нажали «Открыть» и удалили его после загрузки. Затем [отметили оба](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/selectTwo.png) и подтвердили одним нажатием. Возврат запускает загрузку на сервер. Публикаций не отправляли.

<a id="thumbs"></a>

### Миниатюры, ALT и удаление

[Одна карточка](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/single.png) занимает всю строку. После загрузки видны галочка, карандаш и корзина. Для пары ожидали те же действия на обеих карточках. [Во время загрузки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/loading.png) обе миниатюры видны рядом, под каждой есть прогресс и корзина. [После загрузки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/ready.png) видны галочки и карандаши, обе корзины обрезаны. Повторился [дефект Pixel 6a](../android/README.md#thumbs) на ширине 402 pt. Привязка к [M04.4](../../migration-features.md).

Карандаш открыл [детали](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/details.png). Видны стрелка возврата, неактивная галочка, ALT, инструкция и маркер фокуса. При [вводе lighthouse](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/altInput.png) поле и активная галочка остаются видимыми, экранная клавиатура закрывает нижнюю часть снимка и маркер. Вернулись стрелкой без сохранения ALT. Обе карточки остались. После поворота часть карточек оказалась ниже видимой области, прокрутку в альбомной ориентации подтвердить не удалось.

В портрете дерево доступности сохранило два действия «Удалить». Через второе убрали правую картинку. Оставшаяся растянулась на всю строку, как при [одиночном выборе](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/single.png). Последнюю удалили видимой корзиной и закрыли пустой редактор. Удаление из редактора не подтверждает удаление файлов на сервере.

<a id="video"></a>

### MP4

[Центральная кнопка ▶ в домашней ленте](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/homeVideo.png) открыла MP4 напрямую. Крестик вернул к той же записи с MP3 ниже. В отдельном прогоне нажали на кадр с парком за пределами кнопки. Открылось обсуждение. На [превью](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/mp4Preview.png) видны кнопка воспроизведения, 05 и ALT. Нажатие кнопки открыло просмотрщик. Ожидали загрузку, первый кадр и возврат к посту. После [чёрного кадра](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/parkLoading.png) без дополнительного нажатия появились [парк](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/parkStart.png) и [следующие кадры](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/parkPlay.png). Внизу видна подпись Test video, сверху закрытие и скачивание. Шкалы, паузы и управления звуком не видно.

При двух открытиях из обсуждения в одном процессе зафиксирован сигнал системного аудиовыхода во время проигрывания. Перед запуском была тишина. Громкость не меняли, физическую слышимость не измеряли. Нажатие на [последний кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/parkEnd.png) не запустило ролик заново, снимки до и после совпали. После закрытия и повторного открытия ролик запустился вновь. Касание кадра не вывело панель и не прервало звук. Крестик вернул к посту, стрелка из обсуждения — в ленту. Управление и старт без звука проверить в [M01b](../../migration-core.md) и M03.6.

<a id="audio"></a>

### MP3 · нет управления

Ожидали аудиовложение без автозапуска и возможность запустить его вручную. При прокрутке к MP3 приложение продолжило работать. Под текстом поста и над строкой действий видна [пустая рамка](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/audio.png). На исходном экране границы занимают x = 48…1157 и y = 547…942 px, то есть 1110 × 396 px (370 × 132 pt), по 16 pt с каждой стороны. [Контейнер](../../../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/ui/status/content/media/StatusAttachmentAudio.kt) добавляет 8 dp сверху.

Нет кнопок, времени, шкалы и регулятора звука. В дереве доступности есть действия поста, команды плеера отсутствуют. Касание центра открыло [обсуждение с той же рамкой](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/audioThread.png). Повторное касание там не показало управление. После обоих касаний на проверенных интервалах системного выхода сигнала не было. Кнопку запуска найти не удалось, поэтому воспроизведение, пауза, продолжение и поведение играющей дорожки за экраном недоступны для проверки. После ручной прокрутки за пределы экрана, обновления ленты и [возврата к посту](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/audioReturn.png) рамка осталась пустой.

В [iOS-реализации](https://github.com/djkovrik/Tackle/blob/0d2b3a5/shared/compose/src/iosMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AttachmentPlayer.kt) для аудио переданы `showControls=false` и `autoPlay=false`. В [исходниках 2.0.9](https://repo.maven.apache.org/maven2/io/github/khubaibkhan4/mediaplayer-kmp-iosx64/2.0.9/mediaplayer-kmp-iosx64-2.0.9-sources.jar) в `iosMain/YouTubePlayer.ios.kt`, строки 124–170, первый флаг скрывает панель AVPlayerViewController, второй вызывает pause при обновлении UIKitView. Собственных кнопок нет. Те же флаги и высота были в `44a8527`. Признаков их изменения в `8158f88` нет. Прогон до разделения плееров на iOS не проводился.

**Дефект для M01a и M02.11.** Проверить реальный запуск, паузу, продолжение, время, перемотку, уход за экран и освобождение плеера через доступное управление. В DESIGN.1 поведение не меняли.

<a id="youtube"></a>

### YouTube

В ленте видны [адрес и верх карточки YouTube](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/youtube.png) с заголовком, автором и обложкой. У видимой части нет плашек длительности и ALT, которые есть у [видеовложения](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/mp4Preview.png). Внешнюю ссылку не открывали. Карточка относится к D06.9.

### Границы проверки

После обновления Kotlin и Mokkery прошли `:composeApp:compileDebugKotlinAndroid` и `:composeApp:compileKotlinDesktop` на Mac. Ручные проверки Android и Windows взяты из предыдущих отчётов. Физический iPhone, другие версии iOS и сборки для arm64 не проверялись. Результаты относятся к исходному интерфейсу до M01.1. Проверки нового управления в M01a и M01b остаются открытыми.

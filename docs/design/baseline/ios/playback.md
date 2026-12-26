# Воспроизведение на iOS перед M01.1

21 декабря 2026 · [Исходная проверка DESIGN.1](README.md) · ветка `feature/redesign`, исходная ревизия `a0f7c7b`, исправление `0745372`.

## Когда пропало управление

В истории основной ветки изменения объединены в `a25df4b`. Для проверки промежуточных состояний использовали `git fetch --no-tags origin refs/pull/50/head` и историю [PR Tackle #50](https://github.com/djkovrik/Tackle/pull/50) до объединения.

| Дата и коммит | Что изменилось |
|---|---|
| 06.07.2025 · [e0f1277](https://github.com/djkovrik/Tackle/commit/e0f12775812443084d69b389c076b2621a0400d9) | Первый вызов MediaPlayer для аудио уже передаёт `showControls=false` и `autoPlay=false`. Подключена 2.0.9. Более раннего варианта с кнопками для MP3 в этой истории нет. |
| 09.07.2025 · [182ba52](https://github.com/djkovrik/Tackle/commit/182ba52349c2603f67eaa7d643561f9f43312757) | Видеопросмотрщик запрашивает штатные кнопки и ручной старт. |
| 13.07.2025 · [1d67241](https://github.com/djkovrik/Tackle/commit/1d67241fd6736608e327901fd0ca8a5f43706183) | Вместе с переходом между превью и просмотрщиком включён автозапуск и явно выключены кнопки. Причина выбора флагов не указана. |
| 20.12.2026 · `8158f88` | Разделение по платформам сохранило оба набора флагов iOS и 2.0.9. |

Это сравнение кода. Июльские сборки на устройстве не запускали. Признаков, что переход на Xcode 26.1.1 или Kotlin 2.2.21 скрыл кнопки, нет.

## Что показали исходники и GitHub

- В [PR #82](https://github.com/KhubaibKhan4/MediaPlayer-KMP/pull/82/files) библиотеки константу `showsPlaybackControls = true` заменили значением параметра для обоих плееров. Это вошло в [2.0.6](https://github.com/KhubaibKhan4/MediaPlayer-KMP/releases/tag/v2.0.6) до подключения 2.0.9 в Tackle. На Android аудиоветвь рисует свои кнопки независимо от этого флага.
- В [исходниках iOS 2.0.9](https://repo.maven.apache.org/maven2/io/github/khubaibkhan4/mediaplayer-kmp-iosx64/2.0.9/mediaplayer-kmp-iosx64-2.0.9-sources.jar) в `iosMain/YouTubePlayer.ios.kt` обновление UIKitView каждый раз вызывает play или pause. Это создаёт риск сброса ручной паузы или запуска. У аудио нет привязки размеров вложенного представления к контейнеру. Отдельное влияние размеров не установлено. [#74](https://github.com/KhubaibKhan4/MediaPlayer-KMP/issues/74) описывает чёрный кадр со звуком, [#46](https://github.com/KhubaibKhan4/MediaPlayer-KMP/issues/46) касается изменения API размеров UIKitView. Ни один отчёт не доказывает причину исчезновения кнопок в Tackle.
- GIFV приходит как видео. В 2.0.9 и в вызове Tackle нет обработки конца для повтора. В ответ на [#130](https://github.com/KhubaibKhan4/MediaPlayer-KMP/issues/130) в [2.2.0](https://github.com/KhubaibKhan4/MediaPlayer-KMP/blob/v2.2.0/mediaplayer-kmp/src/iosMain/kotlin/io/github/khubaibkhan4/mediaplayer/YouTubePlayer.ios.kt) добавлено событие Ended. Эта версия всё ещё учитывает showControls и сама не включает цикл.
- В Compose Multiplatform [#3458](https://github.com/JetBrains/compose-multiplatform/issues/3458) касается пересоздания UIKitView при прокрутке, [#3698](https://github.com/JetBrains/compose-multiplatform/issues/3698) — ухода композиции при полноэкранном режиме. Оба относятся к более ранним версиям Compose. Их симптомы отличаются от отсутствия управления уже при первом показе.

## Исправление

Для видео в [iOS AttachmentPlayer](../../../../shared/compose/src/iosMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AttachmentPlayer.kt) AVPlayerViewController встроен через UIKitViewController. Тип вложения определяет поведение независимо от расширения URL. MP4 использует системную панель. Для MP3 [AudioPlayer](../../../../shared/compose/src/iosMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AudioPlayer.kt) создаёт AVPlayer при первом нажатии и отображает управление по образцу Desktop. Автозапуск выполняется один раз для видео. Только GIFV подписывается на окончание собственного AVPlayerItem и возвращается к началу. При выходе из композиции снимается подписка и освобождается текущий элемент. Android сохраняет mediaplayer-kmp 2.0.9, Desktop сохраняет JavaFX. Общий интерфейс и редактор не менялись.

## Проверка исправления

iPhone 17 Simulator, iOS 26.1, Xcode 26.1.1, Intel, JDK 21.0.10. [Сборка Debug и запуск](README.md#build) поверх установленной версии с сохранением сессии. Русский язык, светлая тема, портрет 402 × 874 pt. Снимки сделаны через `xcrun simctl io`. Область ленты с данными аккаунта исключена.

### GIFV

Ожидали повтор до выхода из просмотрщика. При одном открытии без дальнейших нажатий кадры продолжали меняться. Время сохранения трёх поздних снимков по часам Mac — [14:22:41](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/gif1.png), [14:22:44](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/gif2.png), [14:22:49](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/gif4.png). Видно изменение положения звёзд и хвоста. Первый снимок этого же открытия был сделан в 14:22:24. До исправления [последний кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/gifEnd.png) сохранялся с 5,623 по 29,985 секунды. Крестик вернул в ленту. Бесшовность стыка не измеряли.

### MP4

Ожидали автоматический старт, доступную паузу и повтор. Из ленты открыли парк, панель появляется при касании кадра. На [паузе](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/mp4Paused.png) видны позиция 0:01, остаток −0:04, шкала, перемотка ±10 с, управление звуком, AirPlay, переход в полный экран и скорость. После продолжения и повторного запуска менялся кадр, при повторе зафиксирован сигнал системного аудиовыхода. Крестик вернул в ленту. При повторной проверке после открытия частично видимой карточки она оказалась по центру ленты. Подпись Test video расположена ниже панели. Для высоких роликов включён существующий отступ под подпись и индикатор загрузки. Вертикальный MP4 с длинным описанием, AirPlay и полный экран отдельно не проверяли.

При одновременной работе Detekt и Simulator переход из ленты занял больше минуты, в журнале CoreAudio были сообщения `skipping cycle`. После окончания анализа просмотрщик открылся без перезапуска приложения. Точная причина задержки не установлена.

### MP3 · проверка системной панели

В промежуточной сборке AVPlayerViewController с включёнными кнопками [обрезал панель](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/mp3Clipped.png) при появлении во время прокрутки. В рамке 370 × 132 pt оставалась половина кнопки запуска без шкалы. После возврата из MP4 тот же плеер [поместился в рамку](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/mp3Ready.png), при запуске был сигнал на системном выходе, шкала [дошла до конца](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/mp3End.png). После ухода за экран и возврата обрезка повторилась. Измерений внутренней раскладки AVKit нет. Это отдельная проблема от исходного запрета показывать кнопки.

По согласованию для MP3 взяли поведение [существующего плеера Desktop](../../../../shared/compose/src/desktopMain/kotlin/com/sedsoftware/tackle/compose/ui/media/AttachmentPlayer.kt). Системную панель для аудио больше не встраиваем. Ползунок и расширенное управление остаются в плане M01a и M02.11.

### MP3 · компактное управление

В первой сборке с компактными кнопками при прокрутке к MP3 приложение завершилось с SIGABRT. В журнале компоновки Kotlin/Native были два сообщения `Expression can not be evaluated: No function found for symbol … AttachmentPlayer` на строках с `return@key`. Отчёт о падении подтвердил необработанное исключение Kotlin в корутине, но не содержит текст исходного исключения. Связь с сообщениями компоновщика вероятна, точно не установлена. Выбор аудио или видео перенесён в обычное условие без раннего выхода из key. После пересборки оба сообщения исчезли.

После пересборки прокрутка к MP3, уход за экран и возврат до запуска прошли без падения. В рамке целиком видна [кнопка запуска](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/compactStart.png). Звук появился после нажатия, на [паузе в 06 / 12](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/ios/playback/compactPause.png) сигнал прекратился. После продолжения позиция изменилась с 06 на 09 и 11, затем в 12 / 12 снова появилась кнопка запуска. Повтор с начала дал 01 / 12, 04 / 12 и звук. Показания считаны через доступность Simulator, сигнал проверен на системном выходе Mac. Записи звука в отчёте нет.

### Границы проверки

GIFV проверен до замены аудиопанели, MP3 и MP4 проверены после неё. На установленной сборке Xcode не было двух последних правок по Detekt — значений Modifier по умолчанию у внутренних функций и использования mutableFloatStateOf. После них отдельно проверены компиляция iosX64 и Detekt. Не проверялись прокрутка во время звучания, сетевые ошибки, физическое устройство, arm64 и тёмная тема. Утверждённые [M01a и M01b](../../migration-core.md) остаются открытыми.

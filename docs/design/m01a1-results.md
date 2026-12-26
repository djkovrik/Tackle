# M01a.1 · технический протокол

**Наблюдения M01a.1 завершены.** Основа [584b5cb](https://github.com/djkovrik/Tackle/commit/584b5cb9d38cba7f87c876f007021addbba9cca6), 21 декабря 2026 по часам хоста. Исходный патч 24 414 байт, SHA-256 `27000a08ff2c255574e58ee758d79b5e19ec23d3cfe030728795caa0c5472782`. В ходе ревью добавлены контрольный URL, второй тон, маршруты Feed и Viewer и проверки HTTP. [Команды для повторения](m01a1-probe.md) · [D09](migration-core.md#m01a) · [D06.8](README.md#audio-compat).

## Итог по D09

[Сверка по критериям](https://github.com/djkovrik/Tackle/blob/651db769329e74096de86d72fafeff45282a6a2f/docs/design/probes/M01a.1/AUDIT.md) · [Команды, ревизии и журналы](https://github.com/djkovrik/Tackle/blob/651db769329e74096de86d72fafeff45282a6a2f/docs/design/probes/M01a.1/actions/README.md). Проверены исходные плееры на четырёх адресах одного MP3. Прокрутка ленты с MP3 и открытие MP4 и GIFV не завершили процесс. Автозапуск MP3 не наблюдался. Рамка сохранила высоту 132 dp, с отступом около 140 dp. Продуктовое видео не меняли.

| Хост | Управление и ограничения |
|---|---|
| [Android API 35](https://github.com/djkovrik/Tackle/actions/runs/50874072648/job/157028237672) | При обоих showControls обычный MP3 и адрес с hint=audio показали аудиопанель, адрес без расширения и запрос v=1&case=q открыли PlayerView. При false первое касание центра вернуло кнопки, второе запустило, [третье дало паузу](https://github.com/djkovrik/Tackle/actions/runs/50879470795/job/157047005205). |
| Desktop Linux и [Windows Server 2022](https://github.com/djkovrik/Tackle/actions/runs/50867211465/job/157004330763) | Одна кнопка Tackle на всех адресах. В Linux проверены указатель и тон на частном выходе. В Windows проверен обработчик, позиция росла и удерживалась на паузе. Указатель на исходной карточке Windows и звук не проверены. WASAPI вернул COMError. [Исходный H.264/AAC](https://github.com/djkovrik/Tackle/actions/runs/50873000604/job/157024472593) дал MEDIA_UNSUPPORTED в обоих маршрутах. Копия без звука запустилась, причина ошибки не установлена. |
| [iOS Simulator 26.2, XCTest](https://github.com/djkovrik/Tackle/actions/runs/50910234795/job/157152760734) | На всех адресах Play и Pause исходной кнопки Tackle сработали, позиция удерживалась по девять отсчётов. При выключенной и включённой панели AVKit кнопки отсутствовали, касания края и центра рамки не запустили плеер. Compose сообщил нулевые границы вложенного представления. Попадание в нативный контрол не подтверждено. |

## Стенд

Брались отдельные временные копии. Сборка Gradle 8.11.1 в режиме offline. Без авторизации и внешних медиа. Локальный сервер на 127.0.0.1:18158 выдавал одни и те же байты MP3 для всех четырёх адресов с Content-Type audio/mpeg. Тесты сервера проверили HEAD, одиночный диапазон 206, запредельный диапазон 416 с длиной, пропуск нескольких диапазонов и чужих единиц, запрет неизвестных путей и URL. Прямой GET /tone с bytes=0-1 вернул 206 и два байта. Эти диагностические запросы завершены до замеров.

| FFmpeg 7.1.5 | Байт | SHA-256 |
|---|---:|---|
| tone.mp3 · 440 Гц | 193140 | `2777dd7d74d50406c5519c1bee4656de08799493ac90f32c58da916a0d5d0779` |
| clip.mp4 · H.264, AAC 880 Гц | 155961 | `b5fa6ad6793ed5ca8d8f4defd0e9074008e29b7c9d45a479dc598d2129660b06` |
| silent.mp4 · H.264, GIFV | 118816 | `c17faad97427a33eaa2e4e309800bdb475beeca40c89ed4b15222a677be07bf0` |

## Desktop Linux

Debian 13 x86_64, Xvfb 1366 × 900, окно 800 × 600, плотность 1. Temurin 21.0.13.1+2. Задача `./gradlew --offline :composeApp:run --console=plain` вывела четыре JAR JavaFX 21.0.13-linux (base, graphics, media, swing). Skiko перешёл на резервный рендер после ошибки GL.

При первой проверке на системной libavcodec 61 и без рабочего аудиовыхода процесс 21058 показал ошибку для MP4, GIFV и первого MP3 после Play. Запросы были, процесс не упал. JavaFX содержит модули ffmpeg до ABI 60. Причина ошибки отдельно не изолирована. Для второго запуска в окружении процесса через LD_LIBRARY_PATH подключены совместимые библиотеки Debian 12 libavcodec59, libavformat59, libavutil57, libswresample4 (FFmpeg 5.1.9) и зависимости. Движок и кодеки файлов сохранены. ALSA default в частном ALSA_CONFIG_PATH направлен через плагин pulse в отдельный сервер PulseAudio 17.0 с module-null-sink m01a1, 44100 Гц. Сервер PulseAudio доступен через закрытый каталог с локальным сокетом. Параметр JVM `-Djfxmedia.loglevel=DEBUG` включён для диагностики.

Ожидание для AUDIO во всех строках одинаково. До Play нет звука или запуска, после Play одна кнопка Tackle меняет состояние и отображается позиция. В этом варианте нет отдельной штатной панели или переключателя showControls. На том же PID 22214 прокручен StatusListContent с синтетическими статусами до и после видео. Показались карточки с Play без запросов MP3. Пустые адреса аватаров дали локальные предупреждения Sketch. Навигация и подгрузка авторизованной ленты не проверялись.

Снимки [ленты](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/feedstart.png) и [возврата](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/againmore.png). Все четыре отдельные карточки также появились при прокрутке меню и не запросили файл.

В первый холодный вход в прямой clip.mp4 до возврата через 3 с оставался индикатор загрузки. Повторное открытие дало кадры 0,917 и 3,000 с и тон 880 Гц. В VideoViewerContent для clip.mp4 появились кадры 0,583 и 2,833 с и тон 880 Гц. GIFV открылся без звука. Приложение отвечало на Back. Воспроизведение по нажатию для видео остаётся предметом M01b.

При первом замере клик в x=346 прошёл мимо паузы. Ниже повтор с проверенной координатой x=374, y=168. На каждом адресе до Play прошло более 10 с с касанием поверхности вне кнопки после первых 5 с. Сохранялась одна кнопка Play, без сигнала и запросов. После Play для каждого адреса зарегистрированы HEAD и два GET с ответом 200. Запросов Range от JavaFX в этой серии нет. На всех 32 снимках четырёх карточек координаты рамки по вертикали 104–235 включительно. Размер рамки 132 dp, наружный размер 768 × 140 dp по onSizeChanged. Изменения высоты и второй панели нет. Целевые 56 dp здесь не реализованы.

| URL | Play и пауза UTC | Первый HEAD UTC | Сигнал 440 Гц от начала записи, с | Пауза спустя 2 с |
|---|---|---|---|---|
| /tone.mp3 | 17:50:07.428 / 17:50:10.905 | 17:50:07.628 | 11,7–15,2 | 03 / 12 |
| /tone | 17:50:25.957 / 17:50:29.148 | 17:50:26.071 | 30,2–33,4 | 03 / 12 |
| /tone.mp3?v=1&case=q | 17:50:43.893 / 17:50:47.284 | 17:50:43.996 | 48,1–51,5 | 03 / 12 |
| /tone.mp3?hint=audio | 17:51:02.041 / 17:51:05.265 | 17:51:02.146 | 66,2–69,5 | 03 / 12 |

Запись с 17:49:55.858 UTC через `parec -d m01a1.monitor --raw --format=s16le --channels=1 --rate=44100 --latency-msec=50`. Для каждого блока из 4410 отсчётов бралась амплитуда 2 × abs(rfft) / 4410. Порог 100, максимум 1945 на 440 Гц и менее 15 на 880 Гц. Между интервалами и после паузы тон пропадал. Потоки подтверждены pactl list short sink-inputs. Физического выхода /dev/snd нет, слышимость не проверена.


[Прямой MP4 +1 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/direct1.png) · [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/direct3.png) · [GIFV](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/gifv3.png) · [Viewer +1 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/viewer1.png) · [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/viewer3.png) · [Viewer GIFV](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/silent3.png)

[Действия и потоки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/actions.txt) · [HTTP](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/requests.txt). Номера 0–3 соответствуют порядку URL в таблице.

| № | Перед Play | После Play | Пауза +2 с |
|---|---|---|---|
| 0 | [+5 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio0wait.png) | [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio03.png) | [+2 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio0P2.png) |
| 1 | [+5 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio1wait.png) | [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio13.png) | [+2 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio1P2.png) |
| 2 | [+5 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio2wait.png) | [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio23.png) | [+2 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio2P2.png) |
| 3 | [+5 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio3wait.png) | [+3 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio33.png) | [+2 с](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/linux/audio3P2.png) |

## Первый локальный прогон на Linux

Ниже сохранены ограничения первоначального окружения до проверок в GitHub Actions. Результаты последующих запусков приведены в начале протокола.

Для каждого варианта обязательны те же четыре URL из таблицы выше. Отдельно записать состояние в начале, после ожидания, касания поверхности вне Play, ещё одного ожидания, Play, паузы и повторного показа.

| Хост и вариант | Ожидаемая проверка | Результат |
|---|---|---|
| Windows · desktop | JavaFX win, повторить MP3, MP4 и GIFV после 8158f88, измерить счётчик и звук | Не проверено. Протокол Linux не заменяет Windows. |
| iOS · ios | AVPlayer по нажатию, своя кнопка, нет обрезанной второй панели | Не проверено |
| iOS · ios-on | AVPlayerViewController, showsPlaybackControls=true, проверить обрезку в 132 dp | Не проверено |
| iOS · ios-off | Та же рамка без штатной панели, отметить наличие способа запустить звук | Не проверено |

Все три копии iOS подготовлены скриптом. Xcode, Simulator и устройство не запускались. Для сравнения использовать [исходный iOS](baseline/ios/README.md#audio) и [повтор с AVKit](baseline/ios/playback.md).

### Android

Gradle собрал оба отдельных APK через `./gradlew --offline :composeApp:assembleDebug`, SDK 35. Библиотека mediaplayer-kmp 2.0.9. Гипотеза по исходникам YouTubePlayer.android.kt (504–562, 592–615) для проверки в обоих вариантах приведена ниже. На входе везде тип AUDIO, autoPlay=false.

| URL | Предполагаемое ветвление |
|---|---|
| /tone.mp3 | Аудиопанель, возможна и при showControls=false |
| /tone | Видеоповерхность, проверять повторное появление контроллера |
| /tone.mp3?v=1&case=q | Видеоповерхность, проверять повторное появление контроллера |
| /tone.mp3?hint=audio | Аудиопанель, контроль по ключевому слову |

На Linux нет /dev/kvm, emulator -accel-check вернул 3. Выполнена ограниченная по времени попытка запуска на отдельном AOSP Android 11 API 30 x86_64, RSR1.210722.013.A2/10067904, экран 480 × 800 при 200 dpi, Android Emulator 37.3.10, ADB 37.0.3. На устройстве нет аккаунтов. Команда запуска после создания отдельного AVD указана ниже.

```sh
ANDROID_I_WANT_MY_TCG=yes timeout 480 emulator -avd probe -port 5582 -no-snapshot -no-boot-anim -no-window -no-audio -accel off -gpu swiftshader_indirect -no-metrics -dns-server 127.0.0.1
```

- Вариант android, showControls=false. Эмулятор сообщил о загрузке через 325625 мс. На проверенном emulator-5582 (AVD probe) выполнены adb push APK, pm install -r и проверка пакета. Отключены Wi-Fi и передача данных, установлен отдельный adb reverse --no-rebind только для 18158. Запуск через am start -W -S и повтор после ожидания дали Error type 3. По dumpsys package зарегистрирована ProbeActivity, installed=true, notLaunched=true. Во время этих попыток профиль эмулятора находился в состоянии RUNNING_LOCKED. Проброс удалён через adb reverse --remove tcp:18158, список пробросов пуст. Позднее при RUNNING_UNLOCKED команда am start без -W запустила процесс PID 2638. Получить рабочий экран в пределах 480 с не удалось, таймер остановил эмулятор с кодом 124. Зафиксированы зависания [System UI](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/android/system-ui.png) и [системного процесса](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes/M01a.1/android/system.png). Это не установленное падение приложения. Ни один URL, состояние контроллера, высота или звук на Android не подтверждены. Нужен ускоренный эмулятор или отдельное устройство.
- Вариант android-on, showControls=true. Сборка прошла. Все четыре URL, Feed и Viewer не проверены на устройстве.
- На следующем хосте перед установкой убедиться, что эмулятор отзывчив и dumpsys user показывает RUNNING_UNLOCKED. Сравнить с исходными [347 px на Pixel 6a](baseline/android/README.md#audio) с учётом плотности. Программный хост без вывода звука не подходит для проверки слышимости.

## Зависимости

На момент M01a.1 выбор аудиоадаптеров оставался открытым. Продолжение —
[реализация M01a.2](implementation-progress.md#m01a-2), [проверки устройств
и отдельный пункт Desktop](testing-handoff.md#desktop-audio-release).

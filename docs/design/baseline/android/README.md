# DESIGN.1 · Android

20 декабря 2026 · Google Pixel 6a · Android 17 · 1080 × 2400 px, 420 dpi (около 411 dp по ширине) · светлая тема, русский язык. [Матрица](../../host-baseline.md)

Ревизия рабочей копии `44a8527`. Проверено через ADB на уже установленном Tackle 1.0 (код 1, обновлён 18 декабря). SHA установленного APK не подтверждён. Для сохранения тестовой сессии приложение не переустанавливали. Снимки показывают фрагменты реального интерфейса без шапок аккаунта и списка личных файлов. Громкость устройства не меняли.

<a id="audio"></a>

## MP3

В ленте видны полоса, обе отметки времени, управление воспроизведением и звук. Высота рамки около 347 px, соответствует 132 dp в StatusAttachmentAudio. Изначально [00:00 из 00:12](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/lower.png), автозапуска не было. После нажатия [00:01 и кнопка паузы](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/audioPlay.png). После второго нажатия [пауза](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/audioPause.png), спустя ещё 1,25 с [позиция прежняя](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/audioStill.png). Во время воспроизведения Android показал активную дорожку процесса Tackle с `mutedState:none`. Физическую слышимость не измеряли. Проверка одного файла не закрывает M01a.

<a id="video"></a>

## MP4, GIF и YouTube

- MP4 открылся с автозапуском. [Первый наблюдаемый кадр](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/mp4start.png) на 00:00, [воспроизведение](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/mp4play.png) на 00:02 из 00:06. Видны пауза, −5/+15 секунд, шкала, настройки, кнопки выхода и скачивания. Внизу ALT. Во время старта Android показал для процесса Tackle активную аудиодорожку без системного заглушения. Это не подтверждает фактическую громкость выходного сигнала. [Нажатие скрывает панель](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/mp4tap.png). Системный возврат [вернул к посту](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/mp4back.png).
- Вложение с подписью GIF открылось в [видеоплеере](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/gif1.png). На [00:01](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/gif2.png) проигрывание закончилось, появилась кнопка запуска. Это согласуется с маршрутом GIFV. Тип из API не снимали, результат не распространяется на все GIF.
- [YouTube](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/yt.png) отображается как ссылка с карточкой и изображением. Внешний переход не выполнялся. Воспроизведение MP4 проверялось отдельно.

<a id="picker"></a>

## Системный выбор

Новая публикация → скрепка → системный выбор → Назад. [Редактор остался пустым](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/cancel.png). При повторном открытии через поиск [найдены две иллюстрации](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/files.png) из каталога Tackle, [выбраны обе](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/sel.png). Возврат в редактор сразу начинает загрузку на сервер. Публикация не отправлялась.

<a id="thumbs"></a>

## Миниатюры и удаление

В [процессе загрузки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/upload.png) видны обе миниатюры и обе корзины. [После загрузки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/loaded.png) появляются галочки и правка. Из первой карточки открылись [ALT и выбор фокуса](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/detailReady.png). После [возврата](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/detailBack.png) обе карточки сохранились.

**Дефект для M04.4.** В портретной ориентации после завершения загрузки двух изображений обе корзины пропадают из видимой части карточек. В [альбомной ориентации после прокрутки](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/wide2.png) видны и карандаш, и корзина. После удаления второй картинки [оставшаяся занимает всю строку](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/one.png), в [портретной ориентации](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/portraitOne.png) корзина снова доступна. Последнее вложение [убрано](https://github.com/djkovrik/Tackle/blob/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline/android/removed.png). Проверить в M04.4, что у каждой из двух загруженных миниатюр удаление доступно без поворота и не перекрывает подпись.

Автоповорот восстановлен. Локальные тестовые копии удалены после сверки SHA-256. Удаление файлов из редактора не доказывает удаления незакреплённых загрузок на сервере.

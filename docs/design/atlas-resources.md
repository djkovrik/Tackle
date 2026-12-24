# M01.3 · Ресурсы A2

[Атлас](atlas.html) · [D04.1](README.md#d04-1) · [D04.2](README.md#d04-2) · [D04.3](README.md#d04-3) · [Реализация](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/designsystem/icon/) · [Образец](../../shared/compose/src/commonMain/kotlin/com/sedsoftware/tackle/compose/preview/MulberryIconsPreview.kt)

## Подключение

Внутри MulberryTheme использовать AtlasGlyph. По умолчанию значок занимает 24 dp, для верхней панели передать Modifier.size(22.dp). Доступное имя задаёт родитель с действием или подписью. В RTL AtlasGlyph отражает EDITOR_BACK и MATERIAL_KEYBOARD_ARROW_RIGHT. Остальные значки сохраняют ориентацию. Прежние ресурсы сохранены для каталога и превью. Карта потребителей и исключений приведена в [M09.2](m09-2.md). Поле resource у AtlasIcon совместимо с DrawableResource. В мигрирующих экранах использовать родительское действие с доступным именем и зоной от 48 × 48 dp. Прежнюю цель 44 dp в них не переносить.

- AtlasTabs сохраняет 24 dp и один контур «Главной» с арочным проёмом в обоих состояниях. Фон выбранной вкладки 44 × 36 dp с радиусом 12 dp, #FBE5F1 и #4D243E. Одна подложка смещается к последнему выбору за 190 мс по кривой (0,2 · 0 · 0,1 · 1). Для отключённых анимаций передать reduceMotion. Минимальная ширина ряда из пяти целей — 240 dp. При меньшей ширине доступна горизонтальная прокрутка. Стрелки циклически переносят фокус и выбор, Home и End выбирают первую и последнюю вкладки как в [макете](selection.html). В M02 проверить нативную настройку движения, маршруты, адаптивные панели и счётчики.
- PostToggleIcon сохраняет 20 dp и зону от 48 × 48 dp. Продвижение добавляет галочку в стрелки, звезда и закладка получают заливку. Состояние и имя обратного действия доступны диктору. Вкладки и действия используют существующие строки на английском и русском.
- В M08.1 используется SparkIllustration, 96 dp без тонирования и озвучивания. Проверить с клавиатурой и длинным текстом. Прежний auth_logo.webp нужен [исходному каталогу](foundations.html). emoji_sample.webp, emoji_sample2.webp и preview_sample.webp — отдельные тестовые изображения.

## Источники и экспорт

Для [проверки SHA-256](atlas-resources.sha256) выполнить из корня репозитория `sha256sum -c docs/design/atlas-resources.sha256`. При интеграции заново выполнен экспорт для каждой из 59 строк и иллюстрации. Все файлы и альфа-каналы совпали с результатом экспорта.

Для экспорта M01.3 зафиксирована база Tackle 1d1170178b4a3e73ca83275cda9064739af31caf. [Лицензия проекта](../../LICENSE) сама по себе не устанавливает происхождение каждого файла. [Открытые вопросы приёмки](testing-handoff.md#m09-2). Сопоставлены 50 имён из [drawable](../../shared/compose/src/commonMain/composeResources/drawable/) и семь замен Material из [инвентаризации](foundations.html#icons). Два дополнительных SVG находятся в active. У активной закладки собственная строка в основной группе. У восьми повторов совпадают байты SVG, ещё у одной пары часов различается только запись чисел и разделителей. Итого 50 разных масок и одна иллюстрация.

В таблице справа указан идентификатор Res.drawable и основа имени файла WebP. Для каждой строки взять байты SVG и выполнить `cairosvg.svg2png(bytestring=data, output_width=96, output_height=96)` с CairoSVG 2.8.2 и Cairo 1.18.4. Сетка 24 × 24, штрих 1,5, окончания и соединения круглые. Открыть результат в Pillow 13.0.0 через Image.open(BytesIO(png)). Для [«Искры»](illustrations/a2.png) с SHA-256 `c88845bee27d0b5c9898870ccd4a83ed2c1ff46f84b6263cc0075040da54302b` использовать `Image.open(path).resize((384, 384), Image.Resampling.LANCZOS)`. Сохранить в a2_spark.webp. В обоих случаях использовать `image.save(path, lossless=True, method=6)` с libwebp 1.6.0. При повторном открытии сверить альфа-канал побайтно.

| Прежний ресурс | Исходник | Новый ресурс |
| --- | --- | --- |
| `attachment_cancel.webp` | [icons/attachment_cancel.svg](icons/attachment_cancel.svg) | `a2_attachment_cancel` |
| `attachment_done.webp` | [icons/attachment_done.svg](icons/attachment_done.svg) | `a2_attachment_done` |
| `attachment_download.webp` | [icons/attachment_download.svg](icons/attachment_download.svg) | `a2_attachment_download` |
| `attachment_download_alt.webp` | [icons/attachment_download_alt.svg](icons/attachment_download_alt.svg) | `a2_attachment_download_alt` |
| `auth_retry.webp` | [icons/auth_retry.svg](icons/auth_retry.svg) | `a2_auth_retry` |
| `editor_add.webp` | [icons/editor_add.svg](icons/editor_add.svg) | `a2_editor_add` |
| `editor_alert.webp` | [icons/editor_alert.svg](icons/editor_alert.svg) | `a2_editor_alert` |
| `editor_attachment.webp` | [icons/editor_attachment.svg](icons/editor_attachment.svg) | `a2_editor_attachment` |
| `editor_attachment_broken.webp` | [icons/editor_attachment_broken.svg](icons/editor_attachment_broken.svg) | `a2_editor_attachment_broken` |
| `editor_back.webp` | [icons/editor_back.svg](icons/editor_back.svg) | `a2_editor_back` |
| `editor_chart.webp` | [icons/editor_chart.svg](icons/editor_chart.svg) | `a2_editor_chart` |
| `editor_close.webp` | [icons/editor_close.svg](icons/editor_close.svg) | `a2_attachment_cancel` |
| `editor_delete.webp` | [icons/editor_delete.svg](icons/editor_delete.svg) | `a2_editor_delete` |
| `editor_done.png` | [icons/editor_done.svg](icons/editor_done.svg) | `a2_attachment_done` |
| `editor_edit.webp` | [icons/editor_edit.svg](icons/editor_edit.svg) | `a2_editor_edit` |
| `editor_emoji.webp` | [icons/editor_emoji.svg](icons/editor_emoji.svg) | `a2_editor_emoji` |
| `editor_file_audio.webp` | [icons/editor_file_audio.svg](icons/editor_file_audio.svg) | `a2_editor_file_audio` |
| `editor_file_image.webp` | [icons/editor_file_image.svg](icons/editor_file_image.svg) | `a2_editor_file_image` |
| `editor_file_unknown.webp` | [icons/editor_file_unknown.svg](icons/editor_file_unknown.svg) | `a2_editor_file_unknown` |
| `editor_file_video.webp` | [icons/editor_file_video.svg](icons/editor_file_video.svg) | `a2_editor_file_video` |
| `editor_language.webp` | [icons/editor_language.svg](icons/editor_language.svg) | `a2_editor_language` |
| `editor_retry.webp` | [icons/editor_retry.svg](icons/editor_retry.svg) | `a2_auth_retry` |
| `editor_scheduled.webp` | [icons/editor_scheduled.svg](icons/editor_scheduled.svg) | `a2_editor_scheduled` |
| `editor_send.webp` | [icons/editor_send.svg](icons/editor_send.svg) | `a2_editor_send` |
| `home_inbox.xml` | [icons/home_inbox.svg](icons/home_inbox.svg) | `a2_home_inbox` |
| `home_lists.xml` | [icons/home_lists.svg](icons/home_lists.svg) | `a2_home_lists` |
| `home_new_post.webp` | [icons/home_new_post.svg](icons/home_new_post.svg) | `a2_editor_edit` |
| `home_scheduled_posts.webp` | [icons/home_scheduled_posts.svg](icons/home_scheduled_posts.svg) | `a2_editor_scheduled` |
| `Icons.Default.Check` | [icons/material_check.svg](icons/material_check.svg) | `a2_attachment_done` |
| `Icons.Default.Close` | [icons/material_close.svg](icons/material_close.svg) | `a2_attachment_cancel` |
| `Icons.Default.ExpandLess` | [icons/material_expand_less.svg](icons/material_expand_less.svg) | `a2_material_expand_less` |
| `Icons.Default.ExpandMore` | [icons/material_expand_more.svg](icons/material_expand_more.svg) | `a2_material_expand_more` |
| `Icons.AutoMirrored.Filled.KeyboardArrowRight` | [icons/material_keyboard_arrow_right.svg](icons/material_keyboard_arrow_right.svg) | `a2_material_keyboard_arrow_right` |
| `Icons.Default.OpenInNew` | [icons/material_open_in_new.svg](icons/material_open_in_new.svg) | `a2_material_open_in_new` |
| `Icons.Default.Search` | [icons/material_search.svg](icons/material_search.svg) | `a2_material_search` |
| `scheduled_open.xml` | [icons/scheduled_open.svg](icons/scheduled_open.svg) | `a2_material_keyboard_arrow_right` |
| `scheduled_refresh.xml` | [icons/scheduled_refresh.svg](icons/scheduled_refresh.svg) | `a2_scheduled_refresh` |
| `status_app_info.webp` | [icons/status_app_info.svg](icons/status_app_info.svg) | `a2_status_app_info` |
| `status_bookmark.webp` | [icons/status_bookmark.svg](icons/status_bookmark.svg) | `a2_status_bookmark` |
| `status_bookmarked.webp` | [icons/status_bookmarked.svg](icons/status_bookmarked.svg) | `a2_status_bookmarked` |
| `status_favorite.webp` | [icons/status_favorite.svg](icons/status_favorite.svg) | `a2_status_favorite` |
| `status_more.webp` | [icons/status_more.svg](icons/status_more.svg) | `a2_status_more` |
| `status_muted.webp` | [icons/status_muted.svg](icons/status_muted.svg) | `a2_status_muted` |
| `status_pinned.webp` | [icons/status_pinned.svg](icons/status_pinned.svg) | `a2_status_pinned` |
| `status_play.webp` | [icons/status_play.svg](icons/status_play.svg) | `a2_status_play` |
| `status_reblog.webp` | [icons/status_reblog.svg](icons/status_reblog.svg) | `a2_status_reblog` |
| `status_reply.webp` | [icons/status_reply.svg](icons/status_reply.svg) | `a2_status_reply` |
| `status_share.webp` | [icons/status_share.svg](icons/status_share.svg) | `a2_status_share` |
| `tab_explore.webp` | [icons/tab_explore.svg](icons/tab_explore.svg) | `a2_material_search` |
| `tab_home.webp` | [icons/tab_home.svg](icons/tab_home.svg) | `a2_tab_home` |
| `tab_notifications.webp` | [icons/tab_notifications.svg](icons/tab_notifications.svg) | `a2_tab_notifications` |
| `tab_profile.webp` | [icons/tab_profile.svg](icons/tab_profile.svg) | `a2_tab_profile` |
| `tab_publications.webp` | [icons/tab_publications.svg](icons/tab_publications.svg) | `a2_tab_publications` |
| `visibility_direct.webp` | [icons/visibility_direct.svg](icons/visibility_direct.svg) | `a2_visibility_direct` |
| `visibility_private.webp` | [icons/visibility_private.svg](icons/visibility_private.svg) | `a2_visibility_private` |
| `visibility_public.webp` | [icons/visibility_public.svg](icons/visibility_public.svg) | `a2_visibility_public` |
| `visibility_unlisted.webp` | [icons/visibility_unlisted.svg](icons/visibility_unlisted.svg) | `a2_visibility_unlisted` |
| `status_favorite.webp` | [active/status_favorite.svg](active/status_favorite.svg) | `a2_status_favorite_active` |
| `status_reblog.webp` | [active/status_reblog.svg](active/status_reblog.svg) | `a2_status_reblog_active` |

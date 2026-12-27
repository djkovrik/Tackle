# Документация Tackle

- [Дорожная карта и журнал](mvp-roadmap.md) · [Исходное состояние](mvp-baseline.md) · [API](mvp-api.md) · [GitHub](mvp-github.md) · [Порядок работы](../AGENTS.md)
- [Спецификация дизайна](design/README.md) · [Миграция](design/migration.md) · [Матрица](design/review-matrix.md) · [Сравнение](design/review.html) · [Эталоны](design/promotion.md)
- [Приёмка Android и федерации](design/acceptance-2026-12-25.md) · [Локальный стенд](local-mastodon-tailscale.md) · [Push](android-push.md) · [Отчёты о сбоях Android](android-crashlytics.md) · [Передача M09.3](design/m09-3.md)

## Архив первичных материалов

Снимки устройств и диагностические выводы доступны по неизменной ревизии `09c74028`. Ссылки в самих отчётах ведут к каждому файлу в GitHub. Для сравнения без сети можно извлечь обе папки командой `git archive -o evidence.zip 09c74028 docs/design/baseline docs/design/probes` из полного клона.

| Этап | Архив | Выводы |
|---|---|---|
| DESIGN.1 | [62 PNG и runtime.txt](https://github.com/djkovrik/Tackle/tree/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/baseline) | [Android](design/baseline/android/README.md), [iOS](design/baseline/ios/README.md), [Windows](design/baseline/windows/README.md) |
| M01a.1–2, M01b.1–2 | [110 PNG и 9 журналов](https://github.com/djkovrik/Tackle/tree/09c74028bfb749a8c4f5bbcc86a047f6a60eb20d/docs/design/probes) | [M01a](design/m01a1-results.md), [M01b](design/m01b1-probe.md), [M01b.2](design/probes/M01b.2/README.md) |

В рабочем дереве остались спецификации, ресурсы, лицензии и воспроизводимые сравнения. Для автономного каталога и проверки контрольных сумм нужны все 438 исходных снимков и 2836 файлов из истории кандидатов, включая заменённые версии. Для их получения выполните `git lfs pull`.

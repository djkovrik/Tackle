# M02.2 · Меню Главной и создание поста

[Решение D07.1](../../README.md#d07-1) · [Макет B](../../home-overflow.html#B) · [До изменения](../M02.1/README.md)

Приёмка открыта. Записаны 16 снимков. Для светлой и тёмной тем в режиме кандидатов Paparazzi (`-Papp.cash.paparazzi.tackleCandidates=true`, фильтр `*Home*`) проверить восемь сцен.

- `CandidateHomeTimeline`, `CandidateHomePositionRetry`, `HomeIconRail`, `HomeLabelledRail`, `HomeRailLargeText` — одна кнопка меню, видимый карандаш, заголовок и вкладки без обрезки.
- `HomeOverflowZero`, `HomeOverflow99`, `HomeOverflow100` — открытая панель при ширине 320 dp и масштабе 100, 130, 160 % соответственно. У первой сцены меток нет, у второй обе показывают 99, у третьей обе показывают 99+ и передают диктору 100. В приложении итог неизвестен, обе метки скрыты.

Кандидаты PNG сохранены через Git LFS. Для сравнения показана предыдущая итерация M02.1. В именах файлов для просмотра снят тестовый префикс `Candidate`. Исходные пары в каталоге эталонов сохраняются до приёмки.

| Сцена | M02.1 | M02.2 |
|---|---|---|
| HomeTimeline | [Светлая](../M02.1/HomeTimeline-light.png) · [Тёмная](../M02.1/HomeTimeline-dark.png) | [Светлая](HomeTimeline-light.png) · [Тёмная](HomeTimeline-dark.png) |
| HomePositionRetry | [Светлая](../M02.1/HomePositionRetry-light.png) · [Тёмная](../M02.1/HomePositionRetry-dark.png) | [Светлая](HomePositionRetry-light.png) · [Тёмная](HomePositionRetry-dark.png) |
| HomeIconRail | [Светлая](../M02.1/HomeIconRail-light.png) · [Тёмная](../M02.1/HomeIconRail-dark.png) | [Светлая](HomeIconRail-light.png) · [Тёмная](HomeIconRail-dark.png) |
| HomeLabelledRail | [Светлая](../M02.1/HomeLabelledRail-light.png) · [Тёмная](../M02.1/HomeLabelledRail-dark.png) | [Светлая](HomeLabelledRail-light.png) · [Тёмная](HomeLabelledRail-dark.png) |
| HomeRailLargeText | [Светлая](../M02.1/HomeRailLargeText-light.png) · [Тёмная](../M02.1/HomeRailLargeText-dark.png) | [Светлая](HomeRailLargeText-light.png) · [Тёмная](HomeRailLargeText-dark.png) |
| HomeOverflowZero | — | [Светлая](HomeOverflowZero-light.png) · [Тёмная](HomeOverflowZero-dark.png) |
| HomeOverflow99 | — | [Светлая](HomeOverflow99-light.png) · [Тёмная](HomeOverflow99-dark.png) |
| HomeOverflow100 | — | [Светлая](HomeOverflow100-light.png) · [Тёмная](HomeOverflow100-dark.png) |

[Сценарии на устройствах](../../testing-handoff.md#m02-2) · [Результаты технической проверки](../../implementation-progress.md#m02-2)

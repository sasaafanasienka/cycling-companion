---
name: Velocompanion Companion
description: "Экран на руле: тёмная кабина, кислотный акцент, одна огромная скорость, одна центральная сцена и карта, прибитая к 30% высоты."
version: 1.0.0
status: final
created: 2026-12-11
updated: 2026-12-11
sources:
  - ../ux-brief-companion-screen.md
  - ../../../_bmad-output/prd-velocompanion/prd-velocompanion.md
  - ../../../_bmad-output/arch-velocompanion/arch-velocompanion.md
  - ../../../_bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - ../../../_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - ../../../_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
colors:
  background: '#0B0F0C'
  surface: '#121814'
  surface-sunken: '#080B09'
  surface-over-map: '#121613'
  hairline: '#2A342C'
  accent: '#C6FF00'
  accent-pressed: '#A8D900'
  accent-muted: '#7C9A12'
  on-accent: '#0B0F0C'
  text: '#F2F5EE'
  text-secondary: '#A7B3A6'
  text-tertiary: '#6F7B70'
  stale: '#E8C766'
  danger: '#FF8A80'
  success: '#66E39A'
  map-bg-dark: '#0E1410'
  map-bg-light: '#E9EEE6'
  map-route-dark: '#C6FF00'
  map-route-light: '#2B4A00'
  map-label-dark: '#D5DED2'
  map-label-light: '#1C241B'
  map-puck-dark: '#F2F5EE'
  map-puck-light: '#0B0F0C'
  scrim: '#000000'
typography:
  speed-primary:
    fontFamily: "'sans-serif-condensed'"
    fontSize: '148sp'
    fontWeight: 800
    lineHeight: '140sp'
    letterSpacing: '-4sp'
  speed-compact:
    fontFamily: "'sans-serif-condensed'"
    fontSize: '60sp'
    fontWeight: 800
    lineHeight: '60sp'
    letterSpacing: '-1.5sp'
  speed-unit:
    fontFamily: "'sans-serif-condensed'"
    fontSize: '20sp'
    fontWeight: 600
    lineHeight: '20sp'
    letterSpacing: '2sp'
  speed-unit-compact:
    fontFamily: "'sans-serif-condensed'"
    fontSize: '14sp'
    fontWeight: 600
    lineHeight: '14sp'
    letterSpacing: '1.5sp'
  metric-value:
    fontFamily: "'sans-serif-condensed'"
    fontSize: '26sp'
    fontWeight: 700
    lineHeight: '30sp'
    letterSpacing: '-0.5sp'
  metric-label:
    fontFamily: "'sans-serif'"
    fontSize: '12sp'
    fontWeight: 600
    lineHeight: '16sp'
    letterSpacing: '1sp'
  card-sender:
    fontFamily: "'sans-serif'"
    fontSize: '30sp'
    fontWeight: 700
    lineHeight: '38sp'
    letterSpacing: '-0.4sp'
  card-text:
    fontFamily: "'sans-serif'"
    fontSize: '28sp'
    fontWeight: 500
    lineHeight: '38sp'
    letterSpacing: '0sp'
  card-meta:
    fontFamily: "'sans-serif'"
    fontSize: '16sp'
    fontWeight: 600
    lineHeight: '20sp'
    letterSpacing: '0.6sp'
  track-title:
    fontFamily: "'sans-serif'"
    fontSize: '28sp'
    fontWeight: 700
    lineHeight: '32sp'
    letterSpacing: '-0.4sp'
  track-artist:
    fontFamily: "'sans-serif'"
    fontSize: '20sp'
    fontWeight: 500
    lineHeight: '26sp'
    letterSpacing: '0sp'
  track-player:
    fontFamily: "'sans-serif'"
    fontSize: '14sp'
    fontWeight: 600
    lineHeight: '18sp'
    letterSpacing: '0.6sp'
  strip-title:
    fontFamily: "'sans-serif'"
    fontSize: '20sp'
    fontWeight: 700
    lineHeight: '24sp'
    letterSpacing: '-0.2sp'
  strip-artist:
    fontFamily: "'sans-serif'"
    fontSize: '14sp'
    fontWeight: 500
    lineHeight: '18sp'
    letterSpacing: '0sp'
  caller:
    fontFamily: "'sans-serif'"
    fontSize: '32sp'
    fontWeight: 700
    lineHeight: '38sp'
    letterSpacing: '-0.5sp'
  status:
    fontFamily: "'sans-serif'"
    fontSize: '14sp'
    fontWeight: 600
    lineHeight: '18sp'
    letterSpacing: '0.4sp'
  nav-attribution:
    fontFamily: "'sans-serif'"
    fontSize: '11sp'
    fontWeight: 500
    lineHeight: '14sp'
    letterSpacing: '0.2sp'
rounded:
  sm: '8dp'
  md: '16dp'
  lg: '24dp'
  xl: '28dp'
  full: '9999dp'
spacing:
  '1': '4dp'
  '2': '8dp'
  '3': '12dp'
  '4': '16dp'
  '5': '20dp'
  '6': '24dp'
  '8': '32dp'
  '10': '40dp'
  '14': '56dp'
  '18': '72dp'
  screen-edge: '16dp'
  card-pad: '20dp'
  band-gap: '12dp'
  nav-fade: '48dp'
opacity:
  card-scrim: 0.92
  card-scrim-hc: 0.98
  nav-fade-top: 1.0
  nav-fade-end: 0.0
  pressed: 0.12
  stale-wash: 0.10
  map-chrome-idle: 0.72
layout:
  reference-viewport: '360dp x 780dp'
  nav-height: '30%'
  nav-height-at-reference: '234dp'
  nav-fade-height: '48dp'
  status-rail-height: '32dp'
  status-rail-expanded: '72dp'
  speed-band-expanded: '260dp'
  speed-band-compact: '92dp'
  card-max-width: '328dp'
  card-max-height: '360dp'
  card-center-offset: '48dp'
  card-overlap-max: '64dp'
  media-strip-height: '56dp'
  media-strip-gap: '12dp'
  media-strip-radius: '16dp'
  nav-visible-min-at-max-overlap: '170dp'
  puck-zone-radius: '56dp'
motion:
  card-enter: '180ms'
  card-exit: '180ms'
  stage-swap: '120ms'
  map-tone-swap: '240ms'
  press: '90ms'
  media-full-dwell: '8000ms'
  media-collapse: '180ms'
  missed-call-dwell: '8000ms'
components:
  status-rail:
    height: '{layout.status-rail-height}'
    background: 'transparent'
    text: '{typography.status}'
    color: '{colors.text-secondary}'
    gap: '{spacing.2}'
    touch-target: '44dp'
  speed-block:
    value-color: '{colors.text}'
    value-size-expanded: '{typography.speed-primary.fontSize}'
    value-size-compact: '{typography.speed-compact.fontSize}'
    unit-color: '{colors.accent}'
    unit-size: '{typography.speed-unit.fontSize}'
    unit-gap: '{spacing.2}'
    weight: 800
  metrics-row:
    height: '84dp'
    columns: 3
    value: '{typography.metric-value}'
    label: '{typography.metric-label}'
    label-color: '{colors.text-secondary}'
    divider: '1dp {colors.hairline}'
  notification-card:
    width: '{layout.card-max-width}'
    radius: '{rounded.xl}'
    background: '{colors.surface-over-map}'
    background-alpha: '{opacity.card-scrim}'
    padding: '{spacing.card-pad}'
    min-height: '148dp'
    max-height: '{layout.card-max-height}'
    icon: '36dp'
    sender: '{typography.card-sender}'
    text: '{typography.card-text}'
    text-lines: 4
    border: '1dp {colors.hairline}'
  media-card:
    width: '{layout.card-max-width}'
    radius: '{rounded.xl}'
    height: '196dp'
    background: '{colors.surface-over-map}'
    background-alpha: '{opacity.card-scrim}'
    padding: '{spacing.card-pad}'
    title: '{typography.track-title}'
    artist: '{typography.track-artist}'
    player: '{typography.track-player}'
    button: '64dp'
    button-radius: '{rounded.md}'
    button-gap: '{spacing.3}'
  media-strip:
    width: '{layout.card-max-width}'
    height: '{layout.media-strip-height}'
    radius: '{layout.media-strip-radius}'
    gap-to-map: '{layout.media-strip-gap}'
    background: '{colors.surface-over-map}'
    background-alpha: '{opacity.card-scrim}'
    padding-inline: '{spacing.3}'
    title: '{typography.strip-title}'
    artist: '{typography.strip-artist}'
    button: '48dp'
    button-radius: '{rounded.md}'
  missed-chip:
    visual: '28dp'
    target: '44dp'
    radius: '{rounded.full}'
    border: '2dp {colors.danger}'
    fill: '{colors.danger} @ {opacity.pressed}'
    glyph: '{typography.status}'
  call-card:
    width: '{layout.card-max-width}'
    radius: '{rounded.xl}'
    height: '196dp'
    background: '{colors.surface-over-map}'
    border: '2dp {colors.danger}'
    caller: '{typography.caller}'
  nav-band:
    height: '{layout.nav-height}'
    fade-height: '{layout.nav-fade-height}'
    fade-from: '{colors.background}'
    puck: '18dp'
    puck-ring: '3dp'
    attribution: '{typography.nav-attribution}'
    attribution-inset: '{spacing.2}'
    radius: '0'
  stale-mark:
    color: '{colors.stale}'
    rule: '2dp'
    wash: '{opacity.stale-wash}'
  settings-sheet:
    background: '{colors.surface}'
    radius-top: '{rounded.lg}'
    row-height: '56dp'
    scrim: '{colors.scrim} @ 0.55'
---

## Brand & Style

Companion — это прибор на руле, а не приложение в руке. У него нет меню, ленты и карточек «на всякий случай»: есть цифра, карта и один слот в середине, куда по очереди заходит то, что требует внимания. Всё остальное уходит в тонкую строку статуса.

Тёмная кабина держит взгляд на цифре: почти чёрный фон с зелёным подтоном, одна яркая кислота, ни одного второго акцента. Кислота — это сигнал, а не украшение: единица скорости, активная кнопка, линия маршрута, точка «идёт». Большие площади акцента не заливаются, кроме одной заливной кнопки действия в настройках.

Две жёсткие рамки диктуют форму. Солнце: контраст всех значений поездки ≥ 7:1, минимум тонких линий, никакой полупрозрачности под текстом. Перчатки: цели ≥ 48dp, никаких двойных тапов и мелких иконок, свайп всегда необязателен — карточка сама уступает место следующей.

## Colors

Палитра ролевая, не декоративная. Тема всегда тёмная; светлой темы нет. Светлой бывает только карта — это отдельная настройка райдера, а не следование системе.

| Роль | Токен | HEX | Контраст на `background` | Где живёт | Где не живёт |
|---|---|---|---|---|---|
| Фон | `{colors.background}` | `#0B0F0C` | — | Всё поле экрана, подложка растворов | Под текстом карточек |
| Поверхность | `{colors.surface}` | `#121814` | 16.35:1 (текст) | Настройки, шторка, строки | Крупные поля на экране поездки |
| Поверхность над картой | `{colors.surface-over-map}` | `#121613` | 16.59:1 (текст) | Центральная карточка над полосой карты | Полоса карты, статус-строка |
| Акцент | `{colors.accent}` | `#C6FF00` | 16.28:1 | Единица скорости, активные кнопки, линия маршрута | Тело текста, подписи метрик, текст уведомления |
| Акцент на тёмном | `{colors.accent}` | `#C6FF00` | 16.28:1 | Тот же тон, что и акцент: тема всегда тёмная, отдельного «светлого» варианта нет | На светлой карте — только через `map-route-light` |
| Текст на акценте | `{colors.on-accent}` | `#0B0F0C` | 16.28:1 на заливке | Текст и иконки на заливке акцентом | На тёмном фоне |
| Текст | `{colors.text}` | `#F2F5EE` | 17.53:1 | Цифра скорости, заголовки, текст уведомления | — |
| Текст вторичный | `{colors.text-secondary}` | `#A7B3A6` | 8.86:1 | Подписи метрик, исполнитель, статус | Значения, которые должны читаться на солнце первыми |
| Stale | `{colors.stale}` | `#E8C766` | 11.76:1 | Значения старше 3 с, чип «устарело» | Как «предупреждение» о связи |
| Опасность | `{colors.danger}` | `#FF8A80` | 8.46:1 | Рамка звонка, заряд < 15 %, отказ доступа | Заливки, декоративные точки |
| Успех | `{colors.success}` | `#66E39A` | 11.97:1 | «Есть связь», подтверждение команды | Постоянный фон, бейджи |
| Разделитель | `{colors.hairline}` | `#2A342C` | 1.49:1 (декор) | 1dp линии внутри карточек | Границы полос, текст |
| Третичный | `{colors.text-tertiary}` | `#6F7B70` | 4.36:1 | Отключённые кнопки, подсказки | Любое значение поездки |

**Проверка INV-10.** Порог 7:1 считается по WCAG 2.x (относительная яркость sRGB, коэффициент `(L1+0.05)/(L2+0.05)`), а не «на глаз». Все значения поездки проходят порог уже в обычном режиме, поэтому high-contrast mode не «включает» читаемость, а снимает прозрачности и утолщает линии.

| Пара | Значения | Отношение | Порог 7:1 |
|---|---|---|---|
| Текст на фоне | `{colors.text}` / `{colors.background}` | **17.53:1** | проходит, запас 2.5× |
| Акцент на фоне | `{colors.accent}` / `{colors.background}` | **16.28:1** | проходит, запас 2.3× |
| Вторичный текст на фоне | `{colors.text-secondary}` / `{colors.background}` | **8.86:1** | проходит |
| Stale на фоне | `{colors.stale}` / `{colors.background}` | **11.76:1** | проходит |
| Опасность на фоне | `{colors.danger}` / `{colors.background}` | **8.46:1** | проходит |
| Успех на фоне | `{colors.success}` / `{colors.background}` | **11.97:1** | проходит |
| Текст на карточке поверх самой светлой карты | `{colors.text}` на композите `surface-over-map` α 0.92 над `#FFFFFF` | **13.39:1** | проходит |
| Акцент на карточке поверх светлой карты | `{colors.accent}` на том же композите | **12.43:1** | проходит |
| Текст на карте (светлая тональность) | `{colors.map-label-light}` / `{colors.map-bg-light}` | **13.54:1** | проходит |
| Текст на карте (тёмная тональность) | `{colors.map-label-dark}` / `{colors.map-bg-dark}` | **13.50:1** | проходит |

Расчёт композита для карточки: `0.92 × #121613 + 0.08 × #FFFFFF = #252926`; это худший пиксель — под карточкой может оказаться белая подложка карты. Даже там текст держит 13.39:1, поэтому карточке не нужна непрозрачная подложка и не нужен blur (его всё равно нет на minSdk 26).

**Карта и акцент.** На светлой карте кислотный `#C6FF00` почти совпадает по яркости с подложкой (`#E9EEE6`) и исчезает: отношение 1.01:1. Поэтому линия маршрута и точка положения имеют парные токены: `{colors.map-route-dark}` `#C6FF00` на тёмной карте (15.72:1) и `{colors.map-route-light}` `#2B4A00` на светлой (8.57:1). Точка положения — `{colors.map-puck-dark}` `#F2F5EE` на тёмной карте и `{colors.map-puck-light}` `#0B0F0C` на светлой; кольцо 3dp цвета карты, чтобы точка читалась на любом фоне.

**Чего нет.** Нет светлой темы, нет второго акцента, нет градиентов на поверхностях, нет цветовой кодировки приложений-отправителей, нет красной заливки ошибок. Красный — только рамка и текст, никогда заливка.

## Typography

Одна гарнитура для цифр — системная `sans-serif-condensed` (есть на API 26, не добавляет APK), одна для текста — системный `sans-serif`. Цифры всегда табличные (`tnum`): скорость не должна дёргать соседние символы при смене 9→10.

| Роль | Токен | Размер | Вес | Трекинг | Где |
|---|---|---|---|---|---|
| Скорость, ступень A | `{typography.speed-primary}` | 148sp / 140sp | 800 | −4sp | Верх экрана, когда центр свободен |
| Скорость, ступень B | `{typography.speed-compact}` | 60sp / 60sp | 800 | −1.5sp | Верх экрана, когда в центре карточка |
| Единица | `{typography.speed-unit}` | 20sp | 600 | +2sp | «км/ч», всегда акцентом |
| Метрика | `{typography.metric-value}` | 26sp / 30sp | 700 | −0.5sp | Время, дистанция, средняя |
| Подпись метрики | `{typography.metric-label}` | 12sp | 600 | +1sp | «ВРЕМЯ», «ДИСТАНЦИЯ», «СРЕДНЯЯ» |
| Отправитель | `{typography.card-sender}` | 30sp / 38sp | 700 | −0.4sp | Верх карточки уведомления |
| Текст уведомления | `{typography.card-text}` | 28sp / 38sp | 500 | 0 | До 4 строк |
| Мета карточки | `{typography.card-meta}` | 16sp | 600 | +0.6sp | «+2 ЕЩЁ», «УСТАРЕЛО», время |
| Трек | `{typography.track-title}` | 28sp / 32sp | 700 | −0.4sp | Название трека, 1 строка |
| Исполнитель | `{typography.track-artist}` | 20sp / 26sp | 500 | 0 | 1 строка |
| Плеер | `{typography.track-player}` | 14sp | 600 | +0.6sp | Имя приложения |
| Трек в полоске | `{typography.strip-title}` | 20sp / 24sp | 700 | −0.2sp | Одна строка полоски |
| Исполнитель в полоске | `{typography.strip-artist}` | 14sp / 18sp | 500 | 0 | Та же строка, после «·» |
| Звонящий | `{typography.caller}` | 32sp / 38sp | 700 | −0.5sp | Карточка звонка |
| Статус | `{typography.status}` | 14sp | 600 | +0.4sp | Строка статуса |
| Атрибуция карты | `{typography.nav-attribution}` | 11sp | 500 | +0.2sp | Всегда видна |

Правила. На экране поездки одновременно живёт не больше одной display-роли: либо скорость крупная, либо скорость уменьшённая и карточка. Заголовки не переносятся: одна строка с обрезкой по границе слова и «…». Основной текст уведомления — максимум 4 строки при 28sp (152dp), дальше обрезка; это визуальный предел, а не отговорка от лимита кадра. Числа не сокращаются до «24,8к» — единицы пишутся полностью («24,8 км»).

Системный масштаб шрифта поддерживается до 1.3×: карточка растёт в высоту (до `{layout.card-max-height}`), строка метрик переходит с трёх колонок на две, скорость остаётся в sp и ужимается по ширине, но не ниже 60sp. Выше 1.3× скорость фиксируется на 60sp и включается обрезка по ширине — цифра не должна вылезать за поля.

## Layout & Spacing

Эталон — 360dp × 780dp, портрет, телефон на руле (решение A-9). Разметка — три полосы: скорость сверху, центральная сцена в середине, карта снизу, плюс отдельная полоса плеера 56dp над картой, когда карточка свёрнута. Никакой прокрутки, никакого перетаскивания границ.

| Полоса | Высота при 780dp | Что внутри | Поведение |
|---|---|---|---|
| Статус-строка | 32dp | Связь и возраст кадра, заряд `primary` и `companion`, GPS, часы, кнопка плеера, чип пропущенного звонка 28dp (цель 44dp) | Всегда видна, не перекрывается карточкой; при потере связи 72dp |
| Скорость | 260dp (ступень A) / 92dp (ступень B) | Цифра + «км/ч» | Сжимается скачком при появлении полноразмерной карточки; полоска плеера и чип её не сжимают |
| Центральная сцена | остаток (242dp на A, 174dp с полоской, ~410dp на B) | Метрики или полноразмерная карточка; ровно один жилец | Карточка центрируется со смещением 48dp вниз |
| Полоска плеера | 56dp + 12dp над картой | Трек, исполнитель, play/pause 48dp | Живёт вне центральной сцены, только когда сессия активна и карточка свёрнута |
| Карта | 234dp = 30% | Карта, точка, атрибуция; верхние 48dp растворяются | Высота фиксирована, райдер её не тянет |

Ключевые числа. Высота карты — `floor(0.30 × contentHeight)`, то есть 234dp при 780dp; на 640dp это 192dp, на 840dp — 252dp. Ширина карточки — 328dp при экране 360dp (поля 16dp), максимум 344dp на широких экранах; радиус 28dp. Центр карточки — на `48dp` ниже центра экрана: короткая карточка плеера (196dp) останавливается в 10dp над картой, стандартное уведомление (240dp) заходит на неё на 12dp, а длинное или крупно набранное — до 64dp, но не глубже. При максимальном налезании видно 170dp карты (73%), зона точки положения (радиус 56dp вокруг центра на 62% высоты полосы) не перекрывается никогда: её верх на 89dp ниже `navTop`, низ карточки — на 64dp, зазор 25dp.

Полоска плеера. 328×56dp, радиус 16dp, низ на 246dp (12dp над картой), верх на 478dp. Она живёт в собственной полосе, а не в центральной сцене: показывается вместе с метриками, которые при ней поднимаются на 68dp (низ строки метрик — 314dp), и скрывается, как только в центре появляется полноразмерная карточка. Полоска никогда не перекрывает точку положения и атрибуцию. При её появлении высота центральной сцены падает с 242dp до 174dp — этого хватает строке метрик (84dp) и воздуху над ней.

Сетка. Шкала 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 / 56 / 72dp. Поля экрана 16dp, внутренние поля карточки 20dp, зазор между полосами 12dp. Метрики — три равные колонки с 1dp разделителями; на экране уже 340dp остаются две колонки — время и дистанция (R9), а средняя как производная скрывается первой.

Безопасные зоны. Экран рисуется edge-to-edge (target 36 обязывает), но статус-строка начинается ниже системного статус-бара, а карта продолжается под системной навигацией: атрибуция поднимается над жестовой полосой на 8dp. Ни один интерактивный элемент не попадает в системные жесты.

Цели. Минимум 48dp для любого нажатия, 44dp для иконок в статус-строке, 64dp для транспортных кнопок. Между кнопками плеера 12dp — палец в перчатке не должен попадать в соседнюю.

## Elevation & Depth

Глубина строится тоном и прозрачностью, не тенями. Фон `#0B0F0C`, поверхность `#121814` — разница в 2 шага яркости, этого достаточно. Карточка над картой — единственный элемент с тенью: `0 8dp 24dp rgba(0,0,0,0.45)`, потому что под ней может быть светлая карта. Полоса карты не имеет тени и не имеет верхней границы: она растворяется.

Растворение навигации кверху: верхние 48dp полосы карты уходят в `{colors.background}` по линейному альфа-градиенту 1.0 → 0.0. Градиент красится в цвет фона, а не в цвет карты, поэтому переход одинаково работает и на тёмной, и на светлой карте. В high-contrast mode высота раствора падает до 24dp, чтобы карта не теряла четверть полосы.

## Shapes

Радиусы: 8dp — чипы и мелкие кнопки, 16dp — транспортные кнопки и строки, 24dp — верх шторки настроек, 28dp — центральная карточка. Полоса карты — без радиуса, во всю ширину: это не карточка, а нижняя часть экрана. Круглых «пилюль» для поверхностей нет, `full` остаётся только для счётчика «+2» и точки статуса.

## Components

- **Status rail** — 32dp, прозрачный, 14sp вторичным текстом; при потере связи разворачивается до 72dp и несёт одну строку «Связи нет · N с» с кнопкой 48dp «Минимальный + свой GPS» (AD-7). Слева связь: точка 8dp (зелёная — есть кадры, stale-янтарная — нет, красная — связи нет) и возраст кадра «2 с». Справа заряд `P 84` и `C 61` (при < 15% — `danger`), значок GPS (три состояния), кнопка плеера 44dp, чип пропущенного звонка 28dp у часов, часы `14:32`. Чип — единственный элемент строки, который может появиться и исчезнуть; его цель 44dp выходит за высоту строки на 6dp в пустую зону над цифрой. Строка не реагирует на нажатия, кроме кнопки плеера, чипа и часов (часы открывают настройки).
- **Speed block** — цифра `{colors.text}` 148sp с табличными цифрами, справа снизу «км/ч» 20sp акцентом, выключенное по базовой линии. Никакой шкалы, дуги, стрелки или процентов: только число. Ступень B — та же композиция в 60sp, единица 14sp.
- **Metrics row** — три колонки: время (ЧЧ:ММ), дистанция (км с одним знаком), средняя (км/ч). Подписи 12sp вторичным, значения 26sp. Живёт только когда центральная сцена свободна; при карточке скрывается целиком, не сжимается.
- **Notification card** — 328dp шириной, радиус 28dp, фон `surface-over-map` α 0.92, рамка 1dp `hairline`, тень как выше. Сверху: иконка 36dp монохромом, отправитель 30sp одной строкой, справа мета 16sp («+2 ЕЩЁ»). Ниже текст 28sp, до 4 строк. Никаких кнопок: уведомление не отвечается и не снимается с `primary` (A-5, R19); свайп влево убирает только с руля.
- **Media card** — 328×196dp, тот же материал. Полная форма живёт в центре 8 с, затем сворачивается в полоску. Сверху имя плеера 14sp вторичным, трек 28sp одной строкой, исполнитель 20sp одной строкой, снизу ряд из трёх кнопок 64dp: предыдущий, play/pause, следующий. Кнопки — акцентный глиф на поверхности 16dp, нажатие 90ms с заливкой `pressed` 12%. Обложки нет (OQ-7), громкости нет (OQ-7), списка сессий нет (INV-17).
- **Media strip** — 328×56dp, радиус 16dp, тот же материал, что у карточки, но на 12dp выше карты. Слева нота 18dp вторичным, дальше одна строка: трек 20sp жирным, разделитель «·», исполнитель 14sp вторичным; справа кнопка play/pause 48dp с радиусом 16dp. Вся полоска — одна цель: касание разворачивает полную карточку ещё на 8 с; кнопка внутри работает отдельно и размер не меняет.
- **Call card** — 328×196dp, рамка 2dp `danger`, сверху метка «ЗВОНОК» 16sp, имя 32sp, ниже «на основном телефоне» 20sp вторичным. Кнопок ответа и сброса нет: `companion` не управляет телефонией, карточка только сообщает.
- **Missed-call card** — те же 328×196dp и рамка `danger`, метка «ПРОПУЩЕННЫЙ ЗВОНОК». Держится 8 с, затем уходит в чип.
- **Missed chip** — 28dp визуально, цель 44dp, круг с рамкой 2dp `danger`, заливка `danger` 12%, глиф «!» 14sp. Стоит слева от часов. Висит, пока райдер не коснётся (открывает последний пропущенный на 8 с) или пока не начнётся новый звонок.
- **Nav band** — карта 30%, верхние 48dp растворены в фоне, точка положения 18dp с кольцом 3dp, атрибуция 11sp в правом нижнем углу над жестовой полосой. В светлой тональности точка тёмная, линия маршрута `#2B4A00`; в тёмной — светлая точка и кислотная линия.
- **Stale mark** — значение меняет цвет на `{colors.stale}` (включая скорость), под значением метрики 2dp линия того же цвета с шагом 8/4dp (диагональная штриховка 45°), над строкой метрик — чип «УСТАРЕЛО» 16sp. Не только цвет: штриховка и слово держат смысл без цвета.
- **Settings sheet** — снизу, радиус 24dp сверху, фон `surface`, скрим 55% чёрным. Строки 56dp: «Карта: тёмная / светлая», «Высокий контраст», «Фильтр: только звонки» с пояснением «меняется на основном телефоне» (только чтение, без переключателя), «Яркость экрана», «Связь: состояние и возраст кадра».

## Do's and Don'ts

| Do | Don't |
|---|---|
| Одна цифра, один акцент, один слот в центре | Вторая крупная цифра, второй акцент, плавающие бейджи |
| Кислота только на сигнале: единица, активная кнопка, линия маршрута | Заливать акцентом карточки, строки, фон кнопок целиком |
| Карточка налезает на карту не больше 64dp и никогда не закрывает точку | Растягивать карточку на всю ширину экрана или на всю карту |
| Stale = цвет + штриховка + слово | Показывать замороженное значение как живое или прятать его |
| Растворять карту в фоне градиентом | Рисовать жёсткую границу 30% или скругление сверху |
| Держать контраст значений ≥ 7:1 в любом режиме | Экономить яркостью ниже порога ради батареи |
| Скачок между двумя ступенями скорости | Плавно интерполировать размер цифры |
| Свайп как необязательное ускорение | Требовать свайп, чтобы увидеть следующее уведомление |
| Полную карточку плеера держать 8 с, затем сворачивать в полоску 56dp | Оставлять полную карточку в центре всю поездку |
| Пропущенный звонок заканчивать чипом «!» у часов | Давать пропущенному исчезнуть после 8 с без следа |
| Держать паузу в том же размере, меняя только иконку | Прятать плеер от паузы или разворачивать его от паузы |



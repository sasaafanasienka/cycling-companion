---
id: ADR-008
title: "The media remote controls the session that owns the active media notification"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E05]
related: [AD-8, ADR-009, ADR-014]
---

# ADR-008 — The media remote controls the session that owns the active media notification

## Context

OQ-8/INV-17/R28: списка сессий нет и не будет; `companion` дублирует транспортные кнопки той сессии, которой принадлежит активное медиа-уведомление на `primary`. R29: нет сессии — состояние «нет активного плеера». R21/R22: название, исполнитель, имя плеера; нет метаданных — подпись «неизвестный трек». OKR-5: p95 от нажатия до применения ≤ 500 мс. INV-3/R24: на `companion` нет ни аудиопотока, ни аудиофокуса.

Публичный Android даёт два разных механизма: `NotificationListenerService` (доступ к уведомлениям и их extras, включая токен медиасессии) и `MediaSessionManager.getActiveSessions(...)` (список `MediaController`). Второй возвращает именно список, что и есть ловушка INV-17.

## Decision

**Селектор — токен из уведомления.** На `NotificationListenerService.onNotificationPosted(sbn)`:

1. Берём `sbn.notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)` → `MediaSession.Token`.
2. Создаём `MediaController(context, token)`, проверяем `controller.packageName == sbn.packageName`.
3. Подписываемся на `MediaController.Callback` (`onMetadataChanged`, `onPlaybackStateChanged`, `onSessionDestroyed`) и держим контроллер открытым до разрушения сессии.
4. Активным считается последний **медиа**-уведомлением установленный токен; `onNotificationRemoved` для этого уведомления очищает активную сессию.

`MediaSessionManager.getActiveSessions(listenerComponent)` разрешён **только** как резолвер контроллера для того же пакета, когда `EXTRA_MEDIA_SESSION` отсутствует; результат никогда не попадает в UI, не перечисляется и не сохраняется как список. Это единственное место в кодовой базе, где вызывается `getActiveSessions`; вызов находится в `primary/media/SessionBinder.kt`.

**Команды.** `companion` отправляет `media_command[command, commandId]`; `primary` применяет через `controller.transportControls` (`play`, `pause`, `skipToNext`, `skipToPrevious`) и отвечает `ack[ackedSeq, status]`. Повторное нажатие до `ack` не отправляет вторую команду: UI показывает «применяется» и держит кнопку до ответа или 1,5 с.

**Метаданные.** `media_metadata` отправляется на каждое изменение `onMetadataChanged`/`onPlaybackStateChanged` и при подключении. Поля: `state` (playing/paused/none), `player` (имя приложения), `title`, `artist` — каждое обрезано (≤ 48/48/32 байта). Нет метаданных — `state` есть, `title` пустой, `companion` показывает «Неизвестный трек» (R22). `state = none` → «Нет активного плеера», кнопки неактивны (R29).

**Задержка и бюджет OKR-5.** Нажатие → `GATT write` без ожидания ответа (`WRITE_TYPE_NO_RESPONSE` для команды) → binder-вызов `TransportControls` (обычно 5–40 мс) → `ack`. Бюджет: UI 16 мс + очередь CONTROL (немедленно) + интервал соединения 30–50 мс + binder 40 мс + обратный `ack` 50 мс ≈ 100–160 мс, с запасом до 500 мс. Замер — по двум меткам в журнале (`tapAt` на `companion`, `appliedAt` на `primary`) с пересчётом через `time_sync`.

**Доступ и разрешения.** `BIND_NOTIFICATION_LISTENER_SERVICE` в манифесте + включение пользователем в системных настройках (не runtime-разрешение; переход — `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, на части прошивок требуется переход на страницу конкретного приложения). Без доступа `getActiveSessions` бросает `SecurityException`, а токены из уведомлений не приходят вовсе: `primary` не создаёт `MediaBridge`, `companion` показывает карточку «нет доступа к уведомлениям» с кнопкой в настройки. Поездка и остальные функции не деградируют (INV-5).

**Инвариант отсутствия аудио.** В `:companion` нет зависимостей `androidx.media`, `MediaSessionCompat`, `AudioManager.requestAudioFocus`; это проверяется в `check` по графу зависимостей и по grep.

## Alternatives considered

1. **`getActiveSessions` и выбор «того, что играет».** Ровно то, что запрещает INV-17: любой такой выбор — скрытый список с эвристикой. Отвергнуто; fallback ограничен пакетом уведомления.
2. **Свой плеер/`MediaBrowser` на `companion`.** Нарушает R24 и INV-3 и превращает пульт в плеер (контрметрика OKR-7). Отвергнуто.
3. **`AudioManager.dispatchMediaKeyEvent`.** Работает без токена, но бьёт по «текущему» плееру ОС, а не по сессии уведомления (R28), и на Android 13+ ведёт себя непредсказуемо при нескольких плеерах. Отвергнуто.
4. **Опрос `getActiveSessions` раз в секунду.** Тратит батарею и binder-время, дублирует callback-модель. Отвергнуто.
5. **Кэшировать `MediaController` по пакету.** Ошибка при смене сессии внутри приложения (плейлист/новый трек — новая сессия). Кэш — по токену, один. Отвергнуто.

## Consequences

- Одна карточка, один контроллер, ноль UI-списков: INV-17 выполняется структурно.
- Плеер, который не публикует медиа-уведомление, не управляется вовсе — это честное «нет активного плеера», а не баг (F-4).
- Смена трека внутри одного приложения — это либо обновление той же сессии, либо новая сессия с новым уведомлением; оба пути ведут к обновлению метаданных.
- `primary` держит один открытый `MediaController` всё время сессии — незначительный binder-ресурс.

## Verification

- G7: три популярных плеера × 4 команды, p95 ≤ 500 мс по журналу; после паузы в плеере (пользователь выключил музыку) карточка уходит в «нет активного плеера».
- `dumpsys audio` на `companion` не показывает ни одного audio focus request.
- `gradlew.bat :companion:dependencies` не содержит `androidx.media`.
- Тест «нет доступа к уведомлениям»: доступ отозван → карточка деградации, экран поездки жив.
- Тест «плеер без метаданных» → «Неизвестный трек», кнопки работают.

# Velocompanion — схема кадров v1 (superseded)

> **Superseded 2026-12-14.** Сопряжение переехало на системный bond (OQ-14, INV-20): кадры `pair_request`, `pair_reply` и `pair_proof` удалены, схема стала major 2 — см. [`SCHEMA-v2.md`](SCHEMA-v2.md). Этот файл сохраняется только как история и как вход теста реестра до миграции; v1 никогда не выпускался, совместимость с ним не поддерживается.

Канонический реестр контракта `:protocol` (AD-4, AD-5, ADR-003, ADR-004, ADR-005,
ADR-008, ADR-009). Единственный источник номеров типов и раскладок; кодек обязан
совпадать с этим файлом байт в байт, а `:protocol:test` читает реестр и сверяет
его с `FrameType`. Версия схемы — **1.0**, байт провода `0x10`.

## Заголовок (4 байта во всех кадрах)

| Смещение | Поле | Тип | Смысл |
|---|---|---|---|
| 0 | `version` | u8 | старший ниббл — major, младший — minor; v1.0 = `0x10` |
| 1 | `type` | u8 | тип кадра из реестра |
| 2 | `seq` | u8 | счётчик отправителя, инкремент на кадр, переполняется |
| 3 | `flags` | u8 | b0 `FRAGMENT_START`, b1 `FRAGMENT_MORE`, b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED`, b5–b7 зарезервированы: получатель их сохраняет и не придаёт им смысла |

Все многобайтные поля — little-endian. Строки — UTF-8, длины строк — в байтах,
обрезка — по границе символа (code point), а не байта.

`FRAGMENT_START` означает «**этот кадр — фрагмент серии**» и стоит на каждом
фрагменте; `FRAGMENT_MORE` — «дальше есть данные», то есть на всех, кроме
последнего. `TRUNCATED` выставляет отправитель, если хотя бы одно строковое поле
урезано лимитом кадра; `companion` дописывает «…».

## Реестр типов (ровно тринадцать)

| Type | Frame | Направление | Размер | Частота |
|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | ровно 20 | 1 Гц |
| `0x02` | `position` | primary → companion | ровно 20 | 1 Гц |
| `0x03` | `ack` | оба | ровно 7 | на команду |
| `0x04` | `hello` | оба | ровно 19 | подключение, смена версии |
| `0x05` | `time_sync` | companion → primary → companion | ровно 12 | 30 с и при реконнекте |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | на событие |
| `0x11` | `icon` | primary → companion | bulk ровно 40 | раз на пакет |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | на изменение |
| `0x20` | `media_command` | companion → primary | ровно 6 | на нажатие |
| `0x21` | `ride_control` | оба | ровно 5 | на действие |
| `0x30` | `pair_request` | companion → primary | bulk ровно 79 | один раз |
| `0x31` | `pair_reply` | primary → companion | bulk ровно 78 | один раз |
| `0x32` | `pair_proof` | companion → primary | bulk ровно 32 (payload 28) | один раз на сессию, сразу после `hello` |

Bulk-класс: `notification`, `icon`, `media_metadata`, `pair_request`,
`pair_reply`, `pair_proof`. Остальные — фиксированные и малые кадры, они
проходят при любом MTU, включая дефолтный.

Потолок 180 байт — это **полный кадр**, то есть payload ≤ 176. Предел серии —
16 фрагментов (≤ 224 байта payload при MTU 23).

| Кадр | Максимальный payload | Максимальный кадр | Фрагментов при MTU 23 (14 байт данных) |
|---|---|---|---|
| `media_metadata` | 132 | **136** | 10 |
| `notification` | 123 | **127** | 9 |
| `icon` | 36 | **40** | 3 |
| `pair_request` | 75 | **79** | 6 |
| `pair_reply` | 74 | **78** | 6 |
| `pair_proof` | 28 | **32** | 2 |

## Раскладки

### `telemetry` (0x01) — ровно 20 байт, payload 16

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–5 | `speed` | u16 | 0,01 м/с (0…655,35 м/с) |
| 6–9 | `distance` | u32 | метры |
| 10–13 | `elapsed` | u32 | секунды движения (пауза не считается) |
| 14–17 | `sampledAt` | u32 | мс монотонных часов `primary` |
| 18 | `batteryPrimary` | u8 | проценты, 255 = неизвестно |
| 19 | `status` | u8 | b0–b1 `gpsFix` (0 нет, 1 2D, 2 3D), b2 `gpsStale`, b3 `rideRunning`, b4–b7 зарезервированы |

Средняя и максимальная скорость в кадр не входят: средняя = `distance / elapsed`,
максимум = максимум принятых `speed` (AD-7).

### `position` (0x02) — ровно 20 байт, payload 16

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–7 | `lat` | i32 | 1e-7 градуса |
| 8–11 | `lon` | i32 | 1e-7 градуса |
| 12–13 | `speed` | u16 | 0,01 м/с |
| 14 | `accuracy` | u8 | дециметры |
| 15 | `flags` | u8 | b0–b1 `fixQuality` (0 нет, 1 2D, 2 3D), b2 `ownFix`, b3 `gapBefore` |
| 16–19 | `sampledAt` | u32 | мс монотонных часов |

Высота и курс в v1 не передаются: это был бы новый тип, а не выросший кадр.

### `ack` (0x03) — ровно 7 байт, payload 3

`[ackedSeq:u8][status:u8][detail:u8]`; `status` 0 ok, 1 unknown-command,
2 not-ready, 3 rejected-by-state, 4 version-mismatch, 5 proof-rejected, 6 replay,
7 peer-identity-mismatch (чужой `deviceId` или чужой BLE-адрес пира).

### `hello` (0x04) — ровно 19 байт, payload 15, форма заморожена

`[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8][appVersion:u16]`;
`role` 1 primary, 2 companion. Доказательство пары сюда не влезает и живёт
отдельным кадром `pair_proof`.

### `time_sync` (0x05) — ровно 12 байт, payload 8

`[t0:u32][t1:u32]`; `companion` шлёт `t0` = свои часы, `primary` возвращает `t0`
и `t1` = свои.

### `notification` (0x10) — bulk ≤ 180 байт, payload 7…176, максимальная форма 127 (payload 123)

`[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…][textLen:u8][text…]`;
`event` 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call (входящий звонок,
ringing; аддитивное значение решения 2026-12-11, раскладка кадра и major не
меняются — AD-5, ADR-009; читатель, не знающий 5, трактует его как `posted` и
считает `unknown_event` — ADR-005). Отправитель ≤ 20 байт
UTF-8, текст ≤ 96 байт UTF-8; максимальная форма — 7 + 20 + 96 = 123 payload,
127 байт кадра. Обрезка по границе символа выставляет `TRUNCATED`.

### `icon` (0x11) — bulk ровно 40 байт, payload 36

`[iconId:u8][packageDigest:u16][format:u8][32 × 16×16 1bpp]`; `format` 1.

### `media_metadata` (0x12) — bulk ≤ 180 байт, максимальная форма 136 (payload 132)

`[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`;
`state` 1 playing, 2 paused, 3 none. Лимиты строк (ADR-008): `player` ≤ 48,
`title` ≤ 48, `artist` ≤ 32 байта UTF-8. Максимальная форма:
1 + 1 + 48 + 1 + 48 + 1 + 32 = **132** payload, **136** байт кадра, запас
44 байта до потолка 180.

Обрезка выполняется по границе code point в порядке artist → title → player,
до своего лимита; `encode()` никогда не бросает на длинных строках, потому что
сумма структурно ≤ 132. Если урезано хотя бы одно поле, выставляется `b4
TRUNCATED`, и `companion` дописывает «…». Обрезка не равна отсутствию
метаданных: R22 — это `state` есть, `title` пуст; R29 — `state = none`.

### `media_command` (0x20) — ровно 6 байт, payload 2

`[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 next, 4 previous.

### `ride_control` (0x21) — ровно 5 байт, payload 1

`[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Направление — оба: экран шлёт
1–4, `primary` шлёт 4 из действия «Закончить поездку» в уведомлении FGS.

### `pair_request` (0x30) — bulk ровно 79 байт, payload 75

`[protoMin:u8][protoMax:u8][ephemeralPub:65][proof:8]`;
`proof = HMAC-SHA256(pbkdf2(pin), transcript)[0..7]`.

Параметры `pbkdf2` (ADR-006, AS-2) — часть схемы, а не деталь реализации:

| Параметр | Значение |
|---|---|
| функция | `PBKDF2WithHmacSHA256` |
| итераций | **210 000** |
| соль | `deviceIdPrimary` (8 байт) ‖ `deviceIdCompanion` (8 байт) — 16 байт, те же два `deviceId`, что несёт `hello`, отдельного поля нет |
| длина ключа | 32 байта (256 бит) |

Транскрипт `pair_request`: `"vc/pair/v1/request" ‖ protoMin ‖ protoMax ‖
deviceIdCompanion ‖ deviceIdPrimary ‖ ephemeralPubCompanion`.

### `pair_reply` (0x31) — bulk ровно 78 байт, payload 74

`[status:u8][ephemeralPub:65][confirm:8]`; `status` 0 ok, 1 proof-rejected,
2 window-closed.

`confirm = HMAC-SHA256(pbkdf2(pin), "vc/pair/v1/confirm" ‖ protoMin ‖ protoMax ‖
deviceIdCompanion ‖ deviceIdPrimary ‖ ephemeralPubCompanion ‖
ephemeralPubPrimary)[0..7]` — им `primary` доказывает, что вывел тот же ключ.

### `pair_proof` (0x32) — bulk ровно 32 байта, payload 28

| Смещение | Поле | Тип | Смысл |
|---|---|---|---|
| 4–7 | `sessionId` | u32 | монотонно растущий номер сессии пары |
| 8–15 | `nonce` | 8 байт | случайный, приходит извне |
| 16–31 | `tag` | 16 байт | `HMAC-SHA256(pairingKey, "vc/proof/v1" ‖ sessionId ‖ nonce ‖ protoMajor ‖ protoMinor)[0..15]` |

Тег проверяется только по собранному сообщению; по кадру-фрагменту — никогда.
Порядок проверки на `primary`: сначала тег за постоянное время, затем
`sessionId` (`<` сохранённого — replay и пара недействительна, `==` —
идемпотентный повтор той же сессии).

## Версии и неизвестные кадры (AD-5, ADR-005)

| Вход | Поведение |
|---|---|
| Известный тип, major 1, больший minor | принять; незнакомые биты `flags` игнорировать |
| Неизвестный тип | отбросить, `DecodeResult.UnknownType`, счётчик `unknown_type` |
| Неизвестный major | отбросить, `DecodeResult.UnsupportedVersion`; не более одного `hello` в 5 с |
| Первый байт вне `0x1x` | отбросить всегда (INV-2), счётчик `bad_version` |
| Длина больше объявленного максимума типа | отбросить, `DecodeResult.Oversize`, счётчик `oversize` |
| Фрагментные биты без `FRAGMENT_START` либо невалидный фрагмент (нет `START`, индекс ≥ 16, данные длиннее payload типа) | отбросить, `DecodeResult.Malformed`, счётчик `bad_fragment` |
| Битые байты / не та длина | `DecodeResult.Malformed`, без исключения наружу |

Диапазоны версий, которые не пересекаются, дают явное
`NegotiationResult.Incompatible`: экран поездки остаётся доступным (E01-REQ-30).
Новый смысл — новый тип, а не выросший старый: длина фиксированного кадра не
меняется никогда.

## MTU и фрагментация (E01-REQ-21..26, ADR-004)

- `attPayload = mtu − 3`; по умолчанию 20 (MTU 23).
- Если кадр `≤ attPayload` — он идёт целиком, фрагментации нет.
- Иначе — чанки по `attPayload − 6` байт: 4 байта общего заголовка плюс 2 байта
  фрагментного заголовка `[messageId:u8][fragmentIndex:u8]`; при MTU 23 чанк
  данных — 14 байт.
- `FRAGMENT_START` стоит на каждом фрагменте (это признак фрагмента),
  `FRAGMENT_MORE` — только там, где дальше есть данные. Невалидный фрагмент —
  `(START=0, MORE=1)`, `fragmentIndex ≥ 16` или данные длиннее payload типа —
  отбрасывается со счётчиком `bad_fragment`.
- `ACK_REQUESTED`, `RESPONSE`, `TRUNCATED` — биты уровня сообщения: их несёт
  только первый фрагмент, и собранный кадр получает их один раз.
- Максимум 16 фрагментов; ни один кадр и ни одно собранное сообщение не длиннее
  180 байт.
- Сборка — по `(type, messageId)`, таймаут 400 мс; неполная сборка
  отбрасывается целиком и наружу не отдаёт ни байта payload-а. Причина отброса —
  `DiscardReason` (`not-a-fragment`, `orphan`, `out-of-order`, `oversized`,
  `malformed`); истёкшие серии возвращаются вызывающему вместе с результатом
  приёма.
- `pair_proof` (32 байта) при MTU 23 — ровно два фрагмента.

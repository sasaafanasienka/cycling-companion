package com.velocompanion.companion.ride.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Отдаёт теги зон экрана в дерево доступности как `resource-id`.
 *
 * Нужен ровно для одного: `E02-REQ-64/65` проверяются дампом границ
 * (`uiautomator`), а пустой `Box` без семантики в дамп не попадает. Флаг не
 * добавляет ни текста, ни роли, ни фокуса, поэтому TalkBack пустые зоны
 * пропускает.
 *
 * Единственный `@OptIn(ExperimentalComposeUiApi::class)` экрана живёт здесь:
 * `testTagsAsResourceId` — экспериментальный API Compose, и его обновление или
 * стабилизация правятся в одном месте, а не в каждом экране.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.exposeTestTagsAsResourceIds(): Modifier =
    semantics { testTagsAsResourceId = true }

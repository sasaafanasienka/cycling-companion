package com.velocompanion.buildlogic

import com.android.build.api.dsl.ApplicationExtension

/**
 * Параметры приложения, которые конвенция знать заранее не может:
 * `namespace`, `applicationId` и `minSdk` (26 у `:companion`, 29 у `:primary` — ADR-002).
 *
 * Сеттеры пишут прямо в AGP DSL, поэтому значение попадает туда во время
 * вычисления build-файла — до того, как AGP зафиксирует DSL в `afterEvaluate`.
 * Так `minSdk` остаётся параметром конвенции, а не повтором в двух местах.
 *
 * ```kotlin
 * velocompanion {
 *     namespace = "com.velocompanion.primary"
 *     applicationId = "com.velocompanion.primary"
 *     minSdk = 29
 * }
 * ```
 */
open class VeloAppExtension(private val android: ApplicationExtension) {

    var namespace: String?
        get() = android.namespace
        set(value) {
            android.namespace = value
        }

    /**
     * `applicationId` объявляется явно, хотя совпадает с `namespace`: это два
     * разных контракта, и молчаливое наследование одного от другого ломает
     * установку рядом двух приложений при первом же рефакторинге пакетов.
     */
    var applicationId: String?
        get() = android.defaultConfig.applicationId
        set(value) {
            android.defaultConfig.applicationId = value
        }

    var minSdk: Int?
        get() = android.defaultConfig.minSdk
        set(value) {
            android.defaultConfig.minSdk = value
        }
}

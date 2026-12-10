package com.velocompanion.buildlogic

/**
 * Числа, которые по ADR-002 задаёт сборка, а не модуль.
 *
 * Версии зависимостей и Build-Tools живут в `gradle/libs.versions.toml`.
 * SDK-уровни, версия JDK и версия приложений — параметры конвенции
 * (E01-REQ-08, E01-REQ-09), поэтому у каждого из них здесь одно место.
 */
internal object VeloBuild {

    /**
     * `compileSdk` и `targetSdk` держатся на одном уровне осознанно (ADR-002):
     * 36 — согласованный потолок, 37 вводится отдельным решением.
     */
    const val SDK_LEVEL: Int = 36

    const val JDK_TOOLCHAIN: Int = 17

    /**
     * Одна версия на оба приложения: они ставятся парой, рукопожатятся по BLE
     * и должны обновляться вместе (INV-2 — кадры версионируются, сборки тоже).
     */
    const val VERSION_CODE: Int = 1
    const val VERSION_NAME: String = "0.1.0"
}

package com.velocompanion.companion.ui.theme

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

/**
 * Системные семейства шрифтов по имени — так, как их называет DESIGN.md.
 *
 * Compose адресует только `FontFamily.SansSerif`/`Serif`/`Monospace` и
 * ресурсные шрифты; `sans-serif-condensed` из контракта достижим через
 * платформенный `Typeface.create(name, NORMAL)` и `FontFamily(typeface)`. Это
 * публичный API, ассет в APK не добавляется, и цифры получают ту же width-метрику,
 * что в макете: подгонка 148 → 60sp считается по настоящей ширине цифры.
 */
object PlatformTypeface {

    fun systemFamily(name: String): FontFamily = FontFamily(Typeface.create(name, Typeface.NORMAL))
}

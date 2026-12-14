package com.velocompanion.companion.ride.ui

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Reduce motion: системный переключатель «убрать анимации».
 *
 * `ValueAnimator.areAnimatorsEnabled()` — тот же флаг, которым пользуется сама
 * платформа (он есть с API 26, то есть с `minSdk` `companion`). Пока он выключен,
 * ступень скорости меняется без движения и без кроссфейда (E02-REQ-18), а карточка
 * входит мгновенно.
 */
@Composable
fun rememberReduceMotion(): Boolean = remember { !ValueAnimator.areAnimatorsEnabled() }

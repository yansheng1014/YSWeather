package com.ys.weather.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * 三星 Galaxy Watch7 触控旋转表圈（Touch Bezel）步进适配器：
 * 将旋转像素累积为清晰步进并触发 Watch7 线性马达细腻微震。
 */
fun Modifier.watchRotaryStep(
    active: Boolean,
    stepThresholdPx: Float = 36f,
    onStep: (delta: Int) -> Unit
): Modifier = composed {
    val focusRequester = remember { FocusRequester() }
    val haptic = LocalHapticFeedback.current
    var accumulator by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        if (active) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    this
        .onRotaryScrollEvent { event ->
            accumulator += event.verticalScrollPixels
            val steps = (accumulator / stepThresholdPx).toInt()
            if (steps != 0) {
                accumulator -= steps * stepThresholdPx
                onStep(steps)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            true
        }
        .focusRequester(focusRequester)
        .focusable()
}

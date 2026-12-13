package com.ys.weather.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import com.ys.weather.model.WeatherCategory
import com.ys.weather.ui.theme.LocalWeatherAtmosphere
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 全屏通透气象动态天空背景：
 * 与 LocalWeatherAtmosphere 动态色板联动，随昼夜与真实气象呈现柔和日光晕、飘云、微雨、飞雪、星空或晚霞余晖。
 */
@Composable
fun WeatherDynamicBackground(
    category: WeatherCategory,
    isDay: Boolean,
    isSunsetGolden: Boolean,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val phase: Float
    val fastPhase: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "weather_bg")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_phase"
        )
        val fp by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_fast"
        )
        phase = p
        fastPhase = fp
    } else {
        phase = 0.25f
        fastPhase = 0.25f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to atmosphere.skyTop,
                    0.55f to atmosphere.skyMid,
                    1.0f to atmosphere.skyBottom
                )
            ),
            size = size
        )

        when {
            isSunsetGolden && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                val shift = sin((phase * 2 * PI).toFloat()) * w * 0.08f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x70FFB870), Color(0x38FF7484), Color.Transparent),
                        center = Offset(w * 0.5f + shift, h * 0.78f),
                        radius = w * 0.75f
                    ),
                    radius = w * 0.75f,
                    center = Offset(w * 0.5f + shift, h * 0.78f)
                )
            }

            category == WeatherCategory.CLEAR && isDay -> {
                val breathe = 1f + 0.07f * sin((phase * 2 * PI).toFloat())
                val sunCenter = Offset(w * 0.74f, h * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x75FFF2A6), Color(0x30FFD26E), Color.Transparent),
                        center = sunCenter,
                        radius = w * 0.54f * breathe
                    ),
                    radius = w * 0.54f * breathe,
                    center = sunCenter
                )
                // 柔和旋转光束
                for (i in 0 until 6) {
                    val angle = (phase * 2 * PI + i * PI / 3.0).toFloat()
                    val end = Offset(
                        sunCenter.x + cos(angle) * w * 0.42f,
                        sunCenter.y + sin(angle) * w * 0.42f
                    )
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0x28FFF4B8), Color.Transparent),
                            start = sunCenter,
                            end = end
                        ),
                        start = sunCenter,
                        end = end,
                        strokeWidth = w * 0.06f,
                        cap = StrokeCap.Round
                    )
                }
            }

            (category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY) && !isDay -> {
                val stars = listOf(
                    Triple(0.20f, 0.22f, 0.00f),
                    Triple(0.76f, 0.18f, 0.22f),
                    Triple(0.32f, 0.36f, 0.48f),
                    Triple(0.84f, 0.34f, 0.70f),
                    Triple(0.16f, 0.52f, 0.14f),
                    Triple(0.68f, 0.28f, 0.85f),
                    Triple(0.48f, 0.14f, 0.38f),
                    Triple(0.82f, 0.56f, 0.62f),
                    Triple(0.26f, 0.68f, 0.52f),
                    Triple(0.62f, 0.72f, 0.10f)
                )
                for ((sx, sy, offset) in stars) {
                    val alpha = 0.25f + 0.70f * ((sin(((phase + offset) * 2 * PI).toFloat()) + 1f) * 0.5f)
                    drawCircle(
                        color = Color(0xFFF2F7FF).copy(alpha = alpha),
                        radius = w * 0.0085f,
                        center = Offset(w * sx, h * sy)
                    )
                }
            }

            category in listOf(
                WeatherCategory.DRIZZLE,
                WeatherCategory.RAIN,
                WeatherCategory.HEAVY_RAIN,
                WeatherCategory.THUNDERSTORM
            ) -> {
                // 柔和顶部云雾层次
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x28B6D8FA), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.12f),
                        radius = w * 0.62f
                    ),
                    radius = w * 0.62f,
                    center = Offset(w * 0.5f, h * 0.12f)
                )
                val count = if (category == WeatherCategory.HEAVY_RAIN || category == WeatherCategory.THUNDERSTORM) 22 else 14
                for (i in 0 until count) {
                    val seedX = ((i * 73 + 17) % 100) / 100f
                    val p = (fastPhase + (i * 0.137f)) % 1f
                    val x = w * seedX - p * w * 0.11f
                    val y = -h * 0.08f + p * h * 1.18f
                    drawLine(
                        color = Color(0xFFC2E4FF).copy(alpha = 0.22f + (i % 3) * 0.10f),
                        start = Offset(x, y),
                        end = Offset(x - w * 0.022f, y + h * 0.075f),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round
                    )
                }
                if (category == WeatherCategory.THUNDERSTORM && fastPhase in 0.87f..0.92f) {
                    drawRect(color = Color(0x2CE0EEFF), size = size)
                }
            }

            category == WeatherCategory.SNOW -> {
                for (i in 0 until 20) {
                    val seedX = ((i * 59 + 11) % 100) / 100f
                    val p = (phase * 1.6f + i * 0.09f) % 1f
                    val sway = sin(((p * 2 * PI) + i).toFloat()) * w * 0.045f
                    val x = w * seedX + sway
                    val y = p * h
                    drawCircle(
                        color = Color(0xFFFFFFFF).copy(alpha = 0.42f + (i % 4) * 0.12f),
                        radius = w * (0.008f + (i % 3) * 0.0045f),
                        center = Offset(x, y)
                    )
                }
            }

            else -> {
                // 多云 / 雾：柔光云霭缓慢漂移
                val drift = sin((phase * 2 * PI).toFloat()) * w * 0.11f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x36DCEBFF), Color.Transparent),
                        center = Offset(w * 0.30f + drift, h * 0.25f),
                        radius = w * 0.50f
                    ),
                    radius = w * 0.50f,
                    center = Offset(w * 0.30f + drift, h * 0.25f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x28C4DCF7), Color.Transparent),
                        center = Offset(w * 0.74f - drift, h * 0.54f),
                        radius = w * 0.46f
                    ),
                    radius = w * 0.46f,
                    center = Offset(w * 0.74f - drift, h * 0.54f)
                )
            }
        }
    }
}

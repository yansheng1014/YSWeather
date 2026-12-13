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
import kotlin.math.PI
import kotlin.math.sin

/**
 * 实时天气动态背景：
 * 随天气类型、昼夜、晚霞概率自动匹配天色渐变并渲染 60fps 轻量化粒子动效（兼顾 AMOLED 省电）
 */
@Composable
fun WeatherDynamicBackground(
    category: WeatherCategory,
    isDay: Boolean,
    isSunsetGolden: Boolean,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val phase: Float
    val fastPhase: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "weather_bg")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_phase"
        )
        val fp by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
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

    val colors = resolveSkyGradient(category, isDay, isSunsetGolden)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(colors = colors),
            size = size
        )

        when {
            isSunsetGolden && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                val shift = sin((phase * 2 * PI).toFloat()) * w * 0.06f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x55FF9E64), Color(0x22E8627A), Color.Transparent),
                        center = Offset(w * 0.5f + shift, h * 0.72f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.5f + shift, h * 0.72f)
                )
            }

            category == WeatherCategory.CLEAR && isDay -> {
                val breathe = 1f + 0.08f * sin((phase * 2 * PI).toFloat())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4DFFDB82), Color(0x18FFAA52), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.24f),
                        radius = w * 0.46f * breathe
                    ),
                    radius = w * 0.46f * breathe,
                    center = Offset(w * 0.5f, h * 0.24f)
                )
            }

            (category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY) && !isDay -> {
                // 静谧闪烁星空
                val stars = listOf(
                    Triple(0.22f, 0.24f, 0.0f),
                    Triple(0.76f, 0.20f, 0.25f),
                    Triple(0.32f, 0.40f, 0.50f),
                    Triple(0.82f, 0.38f, 0.72f),
                    Triple(0.18f, 0.56f, 0.15f),
                    Triple(0.68f, 0.30f, 0.88f),
                    Triple(0.48f, 0.16f, 0.40f),
                    Triple(0.84f, 0.58f, 0.60f)
                )
                for ((sx, sy, offset) in stars) {
                    val alpha = 0.22f + 0.68f * ((sin(((phase + offset) * 2 * PI).toFloat()) + 1f) * 0.5f)
                    drawCircle(
                        color = Color(0xFFEAF2FF).copy(alpha = alpha),
                        radius = w * 0.009f,
                        center = Offset(w * sx, h * sy)
                    )
                }
            }

            category in listOf(WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.HEAVY_RAIN, WeatherCategory.THUNDERSTORM) -> {
                val count = if (category == WeatherCategory.HEAVY_RAIN || category == WeatherCategory.THUNDERSTORM) 18 else 11
                for (i in 0 until count) {
                    val seedX = ((i * 73 + 17) % 100) / 100f
                    val p = (fastPhase + (i * 0.137f)) % 1f
                    val x = w * seedX - p * w * 0.10f
                    val y = -h * 0.1f + p * h * 1.2f
                    drawLine(
                        color = Color(0xFF9AD0FF).copy(alpha = 0.28f + (i % 3) * 0.10f),
                        start = Offset(x, y),
                        end = Offset(x - w * 0.025f, y + h * 0.085f),
                        strokeWidth = 2.2f,
                        cap = StrokeCap.Round
                    )
                }
                if (category == WeatherCategory.THUNDERSTORM && fastPhase in 0.86f..0.92f) {
                    drawRect(color = Color(0x28DCEBFF), size = size)
                }
            }

            category == WeatherCategory.SNOW -> {
                for (i in 0 until 16) {
                    val seedX = ((i * 59 + 11) % 100) / 100f
                    val p = (phase * 1.5f + i * 0.09f) % 1f
                    val sway = sin(((p * 2 * PI) + i).toFloat()) * w * 0.04f
                    val x = w * seedX + sway
                    val y = p * h
                    drawCircle(
                        color = Color(0xFFFFFFFF).copy(alpha = 0.35f + (i % 4) * 0.12f),
                        radius = w * (0.008f + (i % 3) * 0.004f),
                        center = Offset(x, y)
                    )
                }
            }

            else -> {
                // 多云/雾：柔和飘移云带
                val drift = sin((phase * 2 * PI).toFloat()) * w * 0.10f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x26C8DCFA), Color.Transparent),
                        center = Offset(w * 0.34f + drift, h * 0.30f),
                        radius = w * 0.45f
                    ),
                    radius = w * 0.45f,
                    center = Offset(w * 0.34f + drift, h * 0.30f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x20A2C0E8), Color.Transparent),
                        center = Offset(w * 0.72f - drift, h * 0.56f),
                        radius = w * 0.42f
                    ),
                    radius = w * 0.42f,
                    center = Offset(w * 0.72f - drift, h * 0.56f)
                )
            }
        }
    }
}

private fun resolveSkyGradient(
    category: WeatherCategory,
    isDay: Boolean,
    isSunsetGolden: Boolean
): List<Color> {
    if (isSunsetGolden && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY)) {
        return listOf(Color(0xFF1A224A), Color(0xFF422C58), Color(0xFF9C4B46))
    }
    return when (category) {
        WeatherCategory.CLEAR -> if (isDay) {
            listOf(Color(0xFF11356B), Color(0xFF1E508A), Color(0xFF12233E))
        } else {
            listOf(Color(0xFF070C1B), Color(0xFF121C38), Color(0xFF0A0F1F))
        }

        WeatherCategory.PARTLY_CLOUDY -> if (isDay) {
            listOf(Color(0xFF172F54), Color(0xFF28466E), Color(0xFF131D30))
        } else {
            listOf(Color(0xFF0A1021), Color(0xFF17223B), Color(0xFF0C1220))
        }

        WeatherCategory.CLOUDY, WeatherCategory.FOG -> {
            listOf(Color(0xFF1A2230), Color(0xFF283345), Color(0xFF121721))
        }

        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.HEAVY_RAIN -> {
            listOf(Color(0xFF0E1B2E), Color(0xFF182C47), Color(0xFF0B121F))
        }

        WeatherCategory.THUNDERSTORM -> {
            listOf(Color(0xFF131426), Color(0xFF21243E), Color(0xFF0D0E1A))
        }

        WeatherCategory.SNOW -> {
            listOf(Color(0xFF1B2B44), Color(0xFF2D4363), Color(0xFF141E2F))
        }
    }
}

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
 * 多层景深动态气象背景引擎：
 * - 雨天：顶部柔光雨云层 + 三层视差渐变水滴（透明拖尾 + 亮白水滴头部）+ 底部柔和雨雾微光；
 * - 晴天：柔和日冕光晕 + 缓慢旋转体积光束 + 微光空气尘粒；
 * - 晴夜：多星等闪烁星空 + 周期性柔和流星划过；
 * - 雪天：三层景深柔焦飘雪随风摇曳；
 * - 多云/雾/晚霞：多层视差柔和云霭缓慢流动。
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
    val slowPhase: Float
    val medPhase: Float
    val fastPhase: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "weather_bg")
        val sp by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_slow"
        )
        val mp by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_med"
        )
        val fp by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bg_fast"
        )
        slowPhase = sp
        medPhase = mp
        fastPhase = fp
    } else {
        slowPhase = 0.25f
        medPhase = 0.25f
        fastPhase = 0.25f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to atmosphere.skyTop,
                    0.54f to atmosphere.skyMid,
                    1.0f to atmosphere.skyBottom
                )
            ),
            size = size
        )

        when {
            isSunsetGolden && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                val shift = sin((slowPhase * 2 * PI).toFloat()) * w * 0.10f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x88FFC178), Color(0x44FF7682), Color.Transparent),
                        center = Offset(w * 0.5f + shift, h * 0.80f),
                        radius = w * 0.82f
                    ),
                    radius = w * 0.82f,
                    center = Offset(w * 0.5f + shift, h * 0.80f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x38FFD89E), Color.Transparent),
                        center = Offset(w * 0.28f - shift, h * 0.34f),
                        radius = w * 0.48f
                    ),
                    radius = w * 0.48f,
                    center = Offset(w * 0.28f - shift, h * 0.34f)
                )
            }

            category == WeatherCategory.CLEAR && isDay -> {
                val breathe = 1f + 0.08f * sin((medPhase * 2 * PI).toFloat())
                val sunCenter = Offset(w * 0.78f, h * 0.18f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x88FFF6B8), Color(0x38FFD06E), Color.Transparent),
                        center = sunCenter,
                        radius = w * 0.58f * breathe
                    ),
                    radius = w * 0.58f * breathe,
                    center = sunCenter
                )
                for (i in 0 until 7) {
                    val angle = (slowPhase * 2 * PI + i * (2 * PI / 7.0)).toFloat()
                    val end = Offset(
                        sunCenter.x + cos(angle) * w * 0.50f,
                        sunCenter.y + sin(angle) * w * 0.50f
                    )
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0x2EFFF5C4), Color.Transparent),
                            start = sunCenter,
                            end = end
                        ),
                        start = sunCenter,
                        end = end,
                        strokeWidth = w * 0.075f,
                        cap = StrokeCap.Round
                    )
                }
                // 轻柔漂浮阳光微尘
                for (i in 0 until 8) {
                    val px = ((i * 37 + 19) % 86 + 7) / 100f
                    val py = (((i * 53 + 11) % 80) / 100f + medPhase * 0.15f) % 1f
                    val alpha = 0.18f + 0.25f * ((sin(((medPhase + i * 0.2f) * 2 * PI).toFloat()) + 1f) * 0.5f)
                    drawCircle(
                        color = Color(0xFFFFF8D6).copy(alpha = alpha),
                        radius = w * (0.008f + (i % 3) * 0.004f),
                        center = Offset(w * px, h * py)
                    )
                }
            }

            (category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY) && !isDay -> {
                // 柔和银河光带
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x246C9CFF), Color.Transparent),
                        center = Offset(w * 0.30f, h * 0.25f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.30f, h * 0.25f)
                )
                val stars = listOf(
                    Triple(0.18f, 0.22f, 0.00f),
                    Triple(0.76f, 0.17f, 0.22f),
                    Triple(0.32f, 0.36f, 0.48f),
                    Triple(0.84f, 0.34f, 0.70f),
                    Triple(0.15f, 0.52f, 0.14f),
                    Triple(0.68f, 0.27f, 0.85f),
                    Triple(0.48f, 0.14f, 0.38f),
                    Triple(0.82f, 0.56f, 0.62f),
                    Triple(0.26f, 0.68f, 0.52f),
                    Triple(0.62f, 0.72f, 0.10f),
                    Triple(0.42f, 0.80f, 0.78f),
                    Triple(0.74f, 0.44f, 0.31f)
                )
                for ((idx, star) in stars.withIndex()) {
                    val (sx, sy, offset) = star
                    val alpha = 0.22f + 0.74f * ((sin(((medPhase + offset) * 2 * PI).toFloat()) + 1f) * 0.5f)
                    val r = w * if (idx % 3 == 0) 0.010f else 0.0065f
                    drawCircle(
                        color = Color(0xFFF2F7FF).copy(alpha = alpha),
                        radius = r,
                        center = Offset(w * sx, h * sy)
                    )
                }
                // 周期性柔和流星
                if (slowPhase in 0.72f..0.82f) {
                    val t = (slowPhase - 0.72f) / 0.10f
                    val startX = w * (0.85f - t * 0.55f)
                    val startY = h * (0.14f + t * 0.32f)
                    val tailX = startX + w * 0.14f
                    val tailY = startY - h * 0.08f
                    val fade = sin((t * PI).toFloat())
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.85f * fade), Color.Transparent),
                            start = Offset(startX, startY),
                            end = Offset(tailX, tailY)
                        ),
                        start = Offset(startX, startY),
                        end = Offset(tailX, tailY),
                        strokeWidth = 2.2f,
                        cap = StrokeCap.Round
                    )
                }
            }

            category in listOf(
                WeatherCategory.DRIZZLE,
                WeatherCategory.RAIN,
                WeatherCategory.HEAVY_RAIN,
                WeatherCategory.THUNDERSTORM
            ) -> {
                // 1. 顶部流动雨云柔光层 + 底部微雾水汽
                val cloudDrift = sin((slowPhase * 2 * PI).toFloat()) * w * 0.09f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x36BFDFFF), Color.Transparent),
                        center = Offset(w * 0.36f + cloudDrift, h * 0.08f),
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = Offset(w * 0.36f + cloudDrift, h * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2890C4F0), Color.Transparent),
                        center = Offset(w * 0.68f - cloudDrift, h * 0.14f),
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = Offset(w * 0.68f - cloudDrift, h * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x248CC8F5), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.96f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.5f, h * 0.96f)
                )

                // 2. 三层景深渐变水滴（透明拖尾 -> 晶莹水滴头部）
                val dropCount = when (category) {
                    WeatherCategory.DRIZZLE -> 16
                    WeatherCategory.RAIN -> 22
                    else -> 28
                }
                for (i in 0 until dropCount) {
                    val depth = i % 3 // 0=远景, 1=中景, 2=前景
                    val speedMul = when (depth) {
                        0 -> 0.70f
                        1 -> 1.00f
                        else -> 1.35f
                    }
                    val phaseBase = if (depth == 0) (medPhase * 2.5f) else (fastPhase * speedMul)
                    val p = (phaseBase + i * 0.137f) % 1f
                    val seedX = ((i * 67 + 13) % 96 + 2) / 100f
                    val len = h * (0.042f + depth * 0.022f)
                    val slant = w * (0.014f + depth * 0.006f)

                    val headX = w * seedX - p * w * 0.09f
                    val headY = -len + p * (h + len * 2.2f)
                    val tailX = headX + slant
                    val tailY = headY - len
                    val alpha = 0.18f + depth * 0.14f
                    val strokeW = 1.3f + depth * 0.9f

                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color(0xFFD6EEFF).copy(alpha = alpha)),
                            start = Offset(tailX, tailY),
                            end = Offset(headX, headY)
                        ),
                        start = Offset(tailX, tailY),
                        end = Offset(headX, headY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    if (depth == 2) {
                        drawCircle(
                            color = Color(0xFFEAF7FF).copy(alpha = alpha * 1.15f),
                            radius = 1.9f,
                            center = Offset(headX, headY)
                        )
                    }
                }

                if (category == WeatherCategory.THUNDERSTORM && fastPhase in 0.87f..0.92f) {
                    drawRect(color = Color(0x30E4F0FF), size = size)
                }
            }

            category == WeatherCategory.SNOW -> {
                for (i in 0 until 24) {
                    val depth = i % 3
                    val seedX = ((i * 59 + 11) % 96 + 2) / 100f
                    val p = (medPhase * (0.85f + depth * 0.35f) + i * 0.09f) % 1f
                    val sway = sin(((p * 2 * PI) + i * 0.7).toFloat()) * w * (0.03f + depth * 0.015f)
                    val x = w * seedX + sway
                    val y = -h * 0.05f + p * h * 1.10f
                    val r = w * (0.006f + depth * 0.0045f)
                    if (depth == 2) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xAAFFFFFF), Color.Transparent),
                                center = Offset(x, y),
                                radius = r * 2.2f
                            ),
                            radius = r * 2.2f,
                            center = Offset(x, y)
                        )
                    }
                    drawCircle(
                        color = Color(0xFFFFFFFF).copy(alpha = 0.34f + depth * 0.22f),
                        radius = r,
                        center = Offset(x, y)
                    )
                }
            }

            else -> {
                val drift = sin((slowPhase * 2 * PI).toFloat()) * w * 0.12f
                val drift2 = cos((slowPhase * 2 * PI).toFloat()) * w * 0.09f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x42E4F1FF), Color.Transparent),
                        center = Offset(w * 0.28f + drift, h * 0.22f),
                        radius = w * 0.56f
                    ),
                    radius = w * 0.56f,
                    center = Offset(w * 0.28f + drift, h * 0.22f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x32C8E0FA), Color.Transparent),
                        center = Offset(w * 0.74f - drift, h * 0.50f),
                        radius = w * 0.50f
                    ),
                    radius = w * 0.50f,
                    center = Offset(w * 0.74f - drift, h * 0.50f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x28D4E6FA), Color.Transparent),
                        center = Offset(w * 0.45f + drift2, h * 0.78f),
                        radius = w * 0.48f
                    ),
                    radius = w * 0.48f,
                    center = Offset(w * 0.45f + drift2, h * 0.78f)
                )
            }
        }
    }
}

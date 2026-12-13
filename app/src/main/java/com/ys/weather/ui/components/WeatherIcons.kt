package com.ys.weather.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ys.weather.model.WeatherCategory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 参考 Google Weather / Apple SF Symbols / Meteocons 设计的精致矢量多层渐变天气图标
 */
@Composable
fun WeatherIcon(
    category: WeatherCategory,
    isDay: Boolean = true,
    size: Dp = 28.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier
) {
    val t: Float = if (animated) {
        val transition = rememberInfiniteTransition(label = "weather_icon")
        val pulse by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "icon_pulse"
        )
        pulse
    } else {
        0.3f
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (category) {
            WeatherCategory.CLEAR -> {
                if (isDay) drawSun(Offset(w * 0.5f, h * 0.5f), w * 0.27f, t)
                else drawCrescentMoon(Offset(w * 0.5f, h * 0.5f), w * 0.28f, t)
            }

            WeatherCategory.PARTLY_CLOUDY -> {
                if (isDay) drawSun(Offset(w * 0.62f, h * 0.36f), w * 0.20f, t)
                else drawCrescentMoon(Offset(w * 0.64f, h * 0.36f), w * 0.20f, t)
                drawCloud(Offset(w * 0.45f, h * 0.64f), w * 0.68f, Color(0xFFFFFFFF), Color(0xFFD2E2F7))
            }

            WeatherCategory.CLOUDY -> {
                drawCloud(Offset(w * 0.58f, h * 0.44f), w * 0.56f, Color(0xFFD5E1F2), Color(0xFF9EB3CE))
                drawCloud(Offset(w * 0.44f, h * 0.62f), w * 0.72f, Color(0xFFF4F8FF), Color(0xFFC2D4EB))
            }

            WeatherCategory.FOG -> {
                drawCloud(Offset(w * 0.50f, h * 0.44f), w * 0.66f, Color(0xFFE2EBF7), Color(0xFFAEBFD6))
                for (i in 0..2) {
                    val y = h * (0.68f + i * 0.10f)
                    val shift = sin((t * 2 * PI + i).toFloat()) * w * 0.04f
                    drawLine(
                        color = Color(0xFFC2D4EA).copy(alpha = 0.85f - i * 0.15f),
                        start = Offset(w * 0.18f + shift, y),
                        end = Offset(w * 0.82f + shift, y),
                        strokeWidth = w * 0.065f,
                        cap = StrokeCap.Round
                    )
                }
            }

            WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.HEAVY_RAIN -> {
                drawCloud(Offset(w * 0.50f, h * 0.42f), w * 0.70f, Color(0xFFE3ECFA), Color(0xFFA9C0DE))
                val drops = if (category == WeatherCategory.HEAVY_RAIN) 4 else 3
                for (i in 0 until drops) {
                    val phase = (t + i * 0.28f) % 1f
                    val x = w * (0.28f + i * (0.44f / (drops - 1).coerceAtLeast(1)))
                    val yStart = h * (0.62f + phase * 0.18f)
                    drawLine(
                        color = Color(0xFF64BEFF).copy(alpha = 1f - phase * 0.55f),
                        start = Offset(x, yStart),
                        end = Offset(x - w * 0.05f, yStart + h * 0.15f),
                        strokeWidth = w * 0.065f,
                        cap = StrokeCap.Round
                    )
                }
            }

            WeatherCategory.SNOW -> {
                drawCloud(Offset(w * 0.50f, h * 0.42f), w * 0.70f, Color(0xFFF0F6FF), Color(0xFFC5D8F0))
                for (i in 0..2) {
                    val phase = (t + i * 0.33f) % 1f
                    val x = w * (0.30f + i * 0.20f) + sin((phase * 2 * PI).toFloat()) * w * 0.03f
                    val y = h * (0.64f + phase * 0.24f)
                    drawCircle(
                        color = Color(0xFFEAF6FF).copy(alpha = 1f - phase * 0.5f),
                        radius = w * 0.055f,
                        center = Offset(x, y)
                    )
                }
            }

            WeatherCategory.THUNDERSTORM -> {
                drawCloud(Offset(w * 0.50f, h * 0.40f), w * 0.72f, Color(0xFFCEDAEF), Color(0xFF7D92B2))
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.52f)
                    lineTo(w * 0.41f, h * 0.72f)
                    lineTo(w * 0.51f, h * 0.72f)
                    lineTo(w * 0.44f, h * 0.92f)
                    lineTo(w * 0.63f, h * 0.66f)
                    lineTo(w * 0.52f, h * 0.66f)
                    close()
                }
                val flashAlpha = 0.78f + 0.22f * sin((t * 4 * PI).toFloat())
                drawPath(
                    path = bolt,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color(0xFFFFEE88).copy(alpha = flashAlpha),
                            Color(0xFFFFA83A).copy(alpha = flashAlpha)
                        )
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawSun(center: Offset, radius: Float, t: Float) {
    val glowScale = 1.48f + 0.08f * sin((t * 2 * PI).toFloat())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x66FFD26E), Color.Transparent),
            center = center,
            radius = radius * glowScale * 1.3f
        ),
        radius = radius * glowScale * 1.3f,
        center = center
    )
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFEC84), Color(0xFFFF9A42)),
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius)
        ),
        radius = radius,
        center = center
    )
}

private fun DrawScope.drawCrescentMoon(center: Offset, radius: Float, t: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x44B4D2FF), Color.Transparent),
            center = center,
            radius = radius * 1.7f
        ),
        radius = radius * 1.7f,
        center = center
    )
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFF5CC), Color(0xFFD6E4FF)),
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius)
        ),
        radius = radius,
        center = center
    )
    // 暗部遮罩形成弯月
    drawCircle(
        color = Color(0xFF141D36),
        radius = radius * 0.82f,
        center = Offset(center.x + radius * 0.42f, center.y - radius * 0.22f)
    )
    val starAlpha = 0.55f + 0.45f * sin((t * 2 * PI).toFloat())
    drawCircle(
        color = Color(0xFFFFF6D6).copy(alpha = starAlpha),
        radius = radius * 0.14f,
        center = Offset(center.x + radius * 0.85f, center.y - radius * 0.65f)
    )
}

private fun DrawScope.drawCloud(center: Offset, width: Float, topColor: Color, bottomColor: Color) {
    val h = width * 0.56f
    val brush = Brush.verticalGradient(
        colors = listOf(topColor, bottomColor),
        startY = center.y - h * 0.6f,
        endY = center.y + h * 0.4f
    )
    drawCircle(brush = brush, radius = width * 0.25f, center = Offset(center.x - width * 0.18f, center.y - h * 0.02f))
    drawCircle(brush = brush, radius = width * 0.30f, center = Offset(center.x + width * 0.04f, center.y - h * 0.18f))
    drawCircle(brush = brush, radius = width * 0.22f, center = Offset(center.x + width * 0.26f, center.y + h * 0.02f))
    drawRoundRect(
        brush = brush,
        topLeft = Offset(center.x - width * 0.42f, center.y - h * 0.06f),
        size = Size(width * 0.86f, h * 0.44f),
        cornerRadius = CornerRadius(h * 0.22f, h * 0.22f)
    )
}

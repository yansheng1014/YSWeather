package com.ys.weather.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ys.weather.model.WeatherCategory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 精致高分辨率发光渐变 Canvas 矢量天气图标：
 * - 彻底替换原纯黑新月与平涂 WebP 素材，任意表盘 DPI 均锐利通透；
 * - 晴夜采用暖银色发光弯月 + 闪烁四角星芒（绝无纯黑圆球）；
 * - 晴日采用多层瑞利散射柔光日冕 + 立体暖金太阳；
 * - 云层、雨丝、雪晶与雷电均为立体渐变光影设计，主视觉支持丝滑轻动效。
 */
@Composable
fun WeatherIcon(
    category: WeatherCategory,
    isDay: Boolean = true,
    size: Dp = 28.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier
) {
    val pulse: Float
    val cycle: Float
    if (animated) {
        val transition = rememberInfiniteTransition(label = "wx_vector_anim")
        pulse = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wx_pulse"
        ).value
        cycle = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wx_cycle"
        ).value
    } else {
        pulse = 0.5f
        cycle = 0.35f
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val floatY = if (animated) (pulse - 0.5f) * h * 0.045f else 0f

        when (category) {
            WeatherCategory.CLEAR -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(w * 0.50f, h * 0.50f + floatY),
                        radius = w * 0.255f,
                        pulse = pulse,
                        animated = animated
                    )
                } else {
                    drawGlowingCrescentMoon(
                        center = Offset(w * 0.48f, h * 0.51f + floatY),
                        radius = w * 0.275f,
                        pulse = pulse,
                        showSparkles = true
                    )
                }
            }

            WeatherCategory.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(w * 0.64f, h * 0.35f + floatY * 0.5f),
                        radius = w * 0.195f,
                        pulse = pulse,
                        animated = animated
                    )
                    drawSculptedCloud(
                        left = w * 0.10f,
                        top = h * 0.37f + floatY,
                        width = w * 0.72f,
                        height = h * 0.46f,
                        topColor = Color(0xFFFFFFFF),
                        midColor = Color(0xFFEAF3FF),
                        bottomColor = Color(0xFFBBD3F0)
                    )
                } else {
                    drawGlowingCrescentMoon(
                        center = Offset(w * 0.66f, h * 0.33f + floatY * 0.5f),
                        radius = w * 0.195f,
                        pulse = pulse,
                        showSparkles = true
                    )
                    drawSculptedCloud(
                        left = w * 0.10f,
                        top = h * 0.40f + floatY,
                        width = w * 0.72f,
                        height = h * 0.45f,
                        topColor = Color(0xFFEBF2FC),
                        midColor = Color(0xFFC5D5EC),
                        bottomColor = Color(0xFF8AA4CC)
                    )
                }
            }

            WeatherCategory.CLOUDY -> {
                val drift = if (animated) (pulse - 0.5f) * w * 0.04f else 0f
                drawSculptedCloud(
                    left = w * 0.26f - drift,
                    top = h * 0.22f + floatY * 0.4f,
                    width = w * 0.64f,
                    height = h * 0.39f,
                    topColor = Color(0xFFD5E2F5),
                    midColor = Color(0xFFABC0DE),
                    bottomColor = Color(0xFF7B93B5)
                )
                drawSculptedCloud(
                    left = w * 0.08f + drift,
                    top = h * 0.36f + floatY,
                    width = w * 0.78f,
                    height = h * 0.48f,
                    topColor = Color(0xFFF6F9FF),
                    midColor = Color(0xFFDDE7F5),
                    bottomColor = Color(0xFFA7BBD6)
                )
            }

            WeatherCategory.FOG -> {
                drawSculptedCloud(
                    left = w * 0.14f,
                    top = h * 0.18f + floatY * 0.6f,
                    width = w * 0.72f,
                    height = h * 0.40f,
                    topColor = Color(0xFFF0F5FA),
                    midColor = Color(0xFFD0DCEB),
                    bottomColor = Color(0xFFA4B8CF)
                )
                val shift = if (animated) (pulse - 0.5f) * w * 0.08f else 0f
                val strokeH = (h * 0.072f).coerceAtLeast(1.8f)
                val lines = listOf(
                    Triple(0.14f, 0.72f, 0.64f),
                    Triple(0.24f, 0.56f, 0.76f),
                    Triple(0.18f, 0.64f, 0.88f)
                )
                lines.forEachIndexed { idx, (startX, lenW, yFrac) ->
                    val dx = if (idx % 2 == 0) shift else -shift
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0x28DCE8F7),
                                Color(0xCCE8F1FC),
                                Color(0x28DCE8F7)
                            ),
                            startX = w * startX + dx,
                            endX = w * (startX + lenW) + dx
                        ),
                        topLeft = Offset(w * startX + dx, h * yFrac - strokeH / 2f),
                        size = Size(w * lenW, strokeH),
                        cornerRadius = CornerRadius(strokeH / 2f, strokeH / 2f)
                    )
                }
            }

            WeatherCategory.DRIZZLE -> {
                drawSculptedCloud(
                    left = w * 0.12f,
                    top = h * 0.16f + floatY * 0.6f,
                    width = w * 0.76f,
                    height = h * 0.46f,
                    topColor = Color(0xFFF1F6FF),
                    midColor = Color(0xFFD1E0F2),
                    bottomColor = Color(0xFF95AECB)
                )
                drawRainStreaks(
                    xs = listOf(0.32f, 0.52f, 0.70f),
                    startY = 0.66f,
                    dropLen = 0.15f,
                    strokeW = (w * 0.052f).coerceAtLeast(1.5f),
                    cycle = cycle,
                    animated = animated,
                    color = Color(0xFF8CD6FF)
                )
            }

            WeatherCategory.RAIN -> {
                drawSculptedCloud(
                    left = w * 0.11f,
                    top = h * 0.14f + floatY * 0.6f,
                    width = w * 0.78f,
                    height = h * 0.46f,
                    topColor = Color(0xFFE6EEF9),
                    midColor = Color(0xFFBACCE6),
                    bottomColor = Color(0xFF7B95B8)
                )
                drawRainStreaks(
                    xs = listOf(0.29f, 0.48f, 0.67f, 0.80f),
                    startY = 0.64f,
                    dropLen = 0.21f,
                    strokeW = (w * 0.058f).coerceAtLeast(1.6f),
                    cycle = cycle,
                    animated = animated,
                    color = Color(0xFF6CC7FF)
                )
            }

            WeatherCategory.HEAVY_RAIN -> {
                drawSculptedCloud(
                    left = w * 0.09f,
                    top = h * 0.12f + floatY * 0.6f,
                    width = w * 0.82f,
                    height = h * 0.46f,
                    topColor = Color(0xFFD6E2F2),
                    midColor = Color(0xFFA0B6D4),
                    bottomColor = Color(0xFF627CA3)
                )
                drawRainStreaks(
                    xs = listOf(0.24f, 0.39f, 0.54f, 0.69f, 0.82f),
                    startY = 0.62f,
                    dropLen = 0.25f,
                    strokeW = (w * 0.060f).coerceAtLeast(1.6f),
                    cycle = cycle,
                    animated = animated,
                    color = Color(0xFF56BDFF)
                )
            }

            WeatherCategory.SNOW -> {
                drawSculptedCloud(
                    left = w * 0.12f,
                    top = h * 0.14f + floatY * 0.6f,
                    width = w * 0.76f,
                    height = h * 0.45f,
                    topColor = Color(0xFFF6FAFF),
                    midColor = Color(0xFFDCEBF9),
                    bottomColor = Color(0xFFA2BDD9)
                )
                val flakes = listOf(0.30f to 0.72f, 0.50f to 0.82f, 0.70f to 0.70f)
                flakes.forEachIndexed { idx, (fx, baseY) ->
                    val phaseOffset = (cycle + idx * 0.33f) % 1f
                    val dy = if (animated) phaseOffset * h * 0.12f else 0f
                    val alpha = if (animated) (1f - phaseOffset * 0.55f).coerceIn(0.4f, 1f) else 0.95f
                    drawSnowCrystal(
                        center = Offset(w * fx, h * baseY + dy),
                        radius = w * 0.068f,
                        alpha = alpha
                    )
                }
            }

            WeatherCategory.THUNDERSTORM -> {
                val flashAlpha = if (animated) {
                    val p = sin(cycle * 2f * PI.toFloat())
                    if (p > 0.78f) 0.95f else 0.35f
                } else {
                    0.5f
                }
                drawSculptedCloud(
                    left = w * 0.10f,
                    top = h * 0.12f + floatY * 0.5f,
                    width = w * 0.80f,
                    height = h * 0.45f,
                    topColor = Color(0xFFD2DCEF),
                    midColor = Color(0xFF93A5C9),
                    bottomColor = Color(0xFF536387)
                )
                // 闪电微光
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFE57F).copy(alpha = 0.55f * flashAlpha),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.50f, h * 0.68f),
                        radius = w * 0.28f
                    ),
                    radius = w * 0.28f,
                    center = Offset(w * 0.50f, h * 0.68f)
                )
                drawRainStreaks(
                    xs = listOf(0.28f, 0.74f),
                    startY = 0.62f,
                    dropLen = 0.19f,
                    strokeW = (w * 0.052f).coerceAtLeast(1.5f),
                    cycle = cycle,
                    animated = animated,
                    color = Color(0xFF72CAFF)
                )
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.49f)
                    lineTo(w * 0.39f, h * 0.70f)
                    lineTo(w * 0.50f, h * 0.70f)
                    lineTo(w * 0.44f, h * 0.92f)
                    lineTo(w * 0.64f, h * 0.65f)
                    lineTo(w * 0.52f, h * 0.65f)
                    close()
                }
                drawPath(
                    path = bolt,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFF5B8), Color(0xFFFFD15C), Color(0xFFFF9F2E)),
                        startY = h * 0.49f,
                        endY = h * 0.92f
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawRadiantSun(
    center: Offset,
    radius: Float,
    pulse: Float,
    animated: Boolean
) {
    val coronaScale = if (animated) 1.0f + pulse * 0.14f else 1.05f

    // 1. 外层柔和大器日冕光晕
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color(0x99FFE680),
                0.42f to Color(0x55FFB84D),
                0.78f to Color(0x1AFF9436),
                1.00f to Color.Transparent
            ),
            center = center,
            radius = radius * 1.92f * coronaScale
        ),
        radius = radius * 1.92f * coronaScale,
        center = center
    )

    // 2. 柔和立体暖金太阳球体（高光中心 -> 金黄 -> 暖琥珀边缘）
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFFFFFBE0),
                0.42f to Color(0xFFFFDE69),
                0.78f to Color(0xFFFFAE3B),
                1.00f to Color(0xFFF28822)
            ),
            center = Offset(center.x - radius * 0.24f, center.y - radius * 0.26f),
            radius = radius * 1.28f
        ),
        radius = radius,
        center = center
    )

    // 3. 顶部柔和高光
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x66FFFFFF), Color.Transparent),
            center = Offset(center.x - radius * 0.28f, center.y - radius * 0.30f),
            radius = radius * 0.62f
        ),
        radius = radius * 0.62f,
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.30f)
    )
}

private fun DrawScope.drawGlowingCrescentMoon(
    center: Offset,
    radius: Float,
    pulse: Float,
    showSparkles: Boolean
) {
    val haloScale = 1.0f + pulse * 0.12f

    // 1. 柔和清透的银蓝月晕
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color(0x88FFF0C2),
                0.38f to Color(0x44BFD8FF),
                0.75f to Color(0x1680A8F0),
                1.00f to Color.Transparent
            ),
            center = center,
            radius = radius * 1.90f * haloScale
        ),
        radius = radius * 1.90f * haloScale,
        center = center
    )

    // 2. 精确圆弧差集绘制优雅弯月（绝无实心黑圆！）
    rotate(degrees = -18f, pivot = center) {
        val outer = Path().apply {
            addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
        val cutoutCenter = Offset(center.x + radius * 0.44f, center.y - radius * 0.20f)
        val cutoutR = radius * 0.84f
        val inner = Path().apply {
            addOval(
                Rect(
                    cutoutCenter.x - cutoutR,
                    cutoutCenter.y - cutoutR,
                    cutoutCenter.x + cutoutR,
                    cutoutCenter.y + cutoutR
                )
            )
        }
        val crescent = Path().apply {
            op(outer, inner, PathOperation.Difference)
        }
        drawPath(
            path = crescent,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFFFCEB),
                    0.45f to Color(0xFFFFE7A3),
                    0.82f to Color(0xFFDDE8FF),
                    1.00f to Color(0xFFBACDF2)
                ),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius * 0.8f, center.y + radius)
            )
        )
    }

    // 3. 闪烁四角星芒
    if (showSparkles) {
        val a1 = 0.55f + 0.45f * pulse
        val a2 = 0.95f - 0.45f * pulse
        drawFourPointStar(
            center = Offset(center.x + radius * 0.78f, center.y - radius * 0.58f),
            radius = radius * 0.34f,
            color = Color(0xFFFFF8DC).copy(alpha = a1)
        )
        drawFourPointStar(
            center = Offset(center.x + radius * 0.96f, center.y + radius * 0.06f),
            radius = radius * 0.20f,
            color = Color(0xFFD9EAFF).copy(alpha = a2)
        )
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner * 0.6f, center.y - inner * 0.6f, center.x + radius, center.y)
        quadraticTo(center.x + inner * 0.6f, center.y + inner * 0.6f, center.x, center.y + radius)
        quadraticTo(center.x - inner * 0.6f, center.y + inner * 0.6f, center.x - radius, center.y)
        quadraticTo(center.x - inner * 0.6f, center.y - inner * 0.6f, center.x, center.y - radius)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawSculptedCloud(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    topColor: Color,
    midColor: Color,
    bottomColor: Color
) {
    val baseY = top + height
    val cloudPath = Path().apply {
        // 底部平缓圆角云基
        val baseH = height * 0.52f
        val r = baseH / 2f
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = left,
                top = baseY - baseH,
                right = left + width,
                bottom = baseY,
                cornerRadius = CornerRadius(r, r)
            )
        )
        // 左侧云朵圆拱
        addOval(
            Rect(
                left = left + width * 0.12f,
                top = top + height * 0.18f,
                right = left + width * 0.54f,
                bottom = baseY - height * 0.10f
            )
        )
        // 中央主峰云拱
        addOval(
            Rect(
                left = left + width * 0.30f,
                top = top,
                right = left + width * 0.78f,
                bottom = baseY - height * 0.08f
            )
        )
        // 右侧副峰云拱
        addOval(
            Rect(
                left = left + width * 0.56f,
                top = top + height * 0.24f,
                right = left + width * 0.90f,
                bottom = baseY - height * 0.12f
            )
        )
    }

    drawPath(
        path = cloudPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to topColor,
                0.58f to midColor,
                1.00f to bottomColor
            ),
            startY = top,
            endY = baseY
        )
    )
}

private fun DrawScope.drawRainStreaks(
    xs: List<Float>,
    startY: Float,
    dropLen: Float,
    strokeW: Float,
    cycle: Float,
    animated: Boolean,
    color: Color
) {
    val w = size.width
    val h = size.height
    xs.forEachIndexed { idx, xFrac ->
        val p = if (animated) (cycle + idx * 0.27f) % 1f else 0.2f
        val yShift = if (animated) p * dropLen * 0.55f else 0f
        val alpha = if (animated) {
            (sin(p * PI).toFloat() * 0.55f + 0.45f).coerceIn(0.35f, 1f)
        } else {
            0.92f
        }
        val topX = w * xFrac + h * yShift * 0.24f
        val topY = h * (startY + yShift)
        val botX = topX - h * dropLen * 0.28f
        val botY = topY + h * dropLen
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(color.copy(alpha = alpha * 0.4f), color.copy(alpha = alpha)),
                start = Offset(topX, topY),
                end = Offset(botX, botY)
            ),
            start = Offset(topX, topY),
            end = Offset(botX, botY),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSnowCrystal(
    center: Offset,
    radius: Float,
    alpha: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.65f * alpha),
                Color.Transparent
            ),
            center = center,
            radius = radius * 1.65f
        ),
        radius = radius * 1.65f,
        center = center
    )
    val armStroke = (radius * 0.34f).coerceAtLeast(1.1f)
    for (i in 0 until 3) {
        val rad = (i * PI / 3.0)
        val dx = (cos(rad) * radius).toFloat()
        val dy = (sin(rad) * radius).toFloat()
        drawLine(
            color = Color(0xFFF2F9FF).copy(alpha = alpha),
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = armStroke,
            cap = StrokeCap.Round
        )
    }
}

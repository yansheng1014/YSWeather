package com.ys.weather.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.model.AstronomyInfo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 精致日出日落 + 月升月落双轨天文动画：
 * 支持随当前时间或旋转表圈预览时间平滑移动发光太阳与月亮
 */
@Composable
fun SunMoonOrbitCanvas(
    astronomy: AstronomyInfo,
    previewMinuteOfDay: Int,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val glowPulse: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "orbit_glow")
        val p by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sun_glow"
        )
        glowPulse = p
    } else {
        glowPulse = 1.0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val w = size.width
        val h = size.height
        val padX = w * 0.08f
        val usableW = w - padX * 2
        val horizonY = h * 0.56f
        val ampY = h * 0.36f

        // 1. 地平线发光带
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0x6696B2DF), Color.Transparent)
            ),
            start = Offset(padX * 0.5f, horizonY),
            end = Offset(w - padX * 0.5f, horizonY),
            strokeWidth = 1.4.dp.toPx()
        )

        // 2. 太阳完整轨迹（白天暖金，夜间靛蓝）
        val dayPath = Path()
        val nightPath = Path()
        var dayStarted = false
        var nightStarted = false
        val steps = 72
        for (i in 0..steps) {
            val minute = (i * 1440) / steps
            val x = padX + (minute / 1440f) * usableW
            val elev = AstronomyEngine.sunNormalizedElevation(minute, astronomy)
            val y = horizonY - elev * ampY
            if (elev >= 0f) {
                if (!dayStarted) {
                    dayPath.moveTo(x, y)
                    dayStarted = true
                } else {
                    dayPath.lineTo(x, y)
                }
            } else {
                if (!nightStarted) {
                    nightPath.moveTo(x, y)
                    nightStarted = true
                } else {
                    nightPath.lineTo(x, y)
                }
            }
        }

        // 夜间微暗弧
        drawPath(
            path = nightPath,
            color = Color(0xFF47639E).copy(alpha = 0.45f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )

        // 白天暖金弧
        drawPath(
            path = dayPath,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFFFFB96B), Color(0xFFFFE082), Color(0xFFFF8663))
            ),
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )

        // 3. 月亮轨迹（柔和银蓝虚线）
        val moonPath = Path()
        for (i in 0..steps) {
            val minute = (i * 1440) / steps
            val x = padX + (minute / 1440f) * usableW
            val elev = AstronomyEngine.moonNormalizedElevation(minute, astronomy)
            val y = horizonY - elev * (ampY * 0.78f)
            if (i == 0) moonPath.moveTo(x, y) else moonPath.lineTo(x, y)
        }
        drawPath(
            path = moonPath,
            color = Color(0xFF9AC2FF).copy(alpha = 0.34f),
            style = Stroke(
                width = 1.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
            )
        )

        // 4. 日出 / 日落交点标记
        val srX = padX + (astronomy.sunriseMinute / 1440f) * usableW
        val ssX = padX + (astronomy.sunsetMinute / 1440f) * usableW
        drawCircle(color = Color(0xFFFFC878), radius = 3.dp.toPx(), center = Offset(srX, horizonY))
        drawCircle(color = Color(0xFFFF8A66), radius = 3.dp.toPx(), center = Offset(ssX, horizonY))

        // 5. 当前预览时刻的太阳位置
        val curX = padX + (previewMinuteOfDay / 1440f) * usableW
        val sunElev = AstronomyEngine.sunNormalizedElevation(previewMinuteOfDay, astronomy)
        val sunY = horizonY - sunElev * ampY
        val sunAbove = sunElev >= 0f

        drawCircle(
            brush = Brush.radialGradient(
                colors = if (sunAbove) {
                    listOf(Color(0x99FFB65C), Color.Transparent)
                } else {
                    listOf(Color(0x557595D9), Color.Transparent)
                },
                center = Offset(curX, sunY),
                radius = 14.dp.toPx() * glowPulse
            ),
            radius = 14.dp.toPx() * glowPulse,
            center = Offset(curX, sunY)
        )
        drawCircle(
            color = if (sunAbove) Color(0xFFFFE89C) else Color(0xFF8AA4D6),
            radius = 4.6.dp.toPx(),
            center = Offset(curX, sunY)
        )

        // 6. 当前预览时刻的月亮位置
        val moonElev = AstronomyEngine.moonNormalizedElevation(previewMinuteOfDay, astronomy)
        val moonY = horizonY - moonElev * (ampY * 0.78f)
        drawCircle(
            color = Color(0xFFDCEBFF).copy(alpha = if (moonElev >= 0f) 0.95f else 0.42f),
            radius = 3.4.dp.toPx(),
            center = Offset(curX, moonY)
        )
    }
}

/**
 * 3D 质感真实月相圆盘：依据 phase (0..1) 实时绘制明暗交界线与月海细节
 */
@Composable
fun RealisticMoonPhaseDisc(
    phaseFraction: Double,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val moonClip = Path().apply {
            addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
        }

        // 外圈微弱月晕
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x33DCE6FF), Color.Transparent),
                center = center,
                radius = r * 1.32f
            ),
            radius = r * 1.32f,
            center = center
        )

        clipPath(moonClip) {
            // 暗面底色
            drawCircle(color = Color(0xFF1D2438), radius = r, center = center)

            val litBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFBF0), Color(0xFFE4E1D0)),
                center = Offset(center.x - r * 0.2f, center.y - r * 0.2f),
                radius = r * 1.4f
            )

            // phase: 0=新月, 0.25=上弦(右亮), 0.5=满月, 0.75=下弦(左亮)
            val waxing = phaseFraction < 0.5
            val k = cos(2.0 * PI * phaseFraction).toFloat() // 1 (new) -> 0 (quarter) -> -1 (full)
            val termRx = abs(k) * r

            // 先画亮半圆（上弦在右，下弦在左）
            drawArc(
                brush = litBrush,
                startAngle = if (waxing) -90f else 90f,
                sweepAngle = 180f,
                useCenter = true
            )

            // 再用椭圆修饰明暗交界线（亏/盈）
            val fillLitOval = k < 0f // 超过半月（凸月/满月）用亮色椭圆补齐；不足半月（蛾眉/残月）用暗色椭圆切去
            val ovalRect = Rect(center.x - termRx, center.y - r, center.x + termRx, center.y + r)
            if (fillLitOval) {
                drawOval(
                    brush = litBrush,
                    topLeft = ovalRect.topLeft,
                    size = ovalRect.size
                )
            } else {
                drawOval(
                    color = Color(0xFF1D2438),
                    topLeft = ovalRect.topLeft,
                    size = ovalRect.size
                )
            }

            // 极淡月海纹理增加写实质感
            drawCircle(
                color = Color(0x164E5468),
                radius = r * 0.22f,
                center = Offset(center.x + r * 0.20f, center.y - r * 0.18f)
            )
            drawCircle(
                color = Color(0x144E5468),
                radius = r * 0.28f,
                center = Offset(center.x - r * 0.16f, center.y + r * 0.22f)
            )
            drawCircle(
                color = Color(0x124E5468),
                radius = r * 0.14f,
                center = Offset(center.x + r * 0.34f, center.y + r * 0.26f)
            )
        }

        // 精细月轮描边
        drawCircle(
            color = Color(0x44C8D8F5),
            radius = r - 0.5.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

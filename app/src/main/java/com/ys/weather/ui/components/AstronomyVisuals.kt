package com.ys.weather.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ys.weather.R
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.model.AstronomyInfo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 精致日出日落 + 月升月落双轨交互天文画布：
 * - 修复夜间两段轨迹不相连（不再产生贯穿地平线的直线弦）；
 * - 支持手指直接在轨迹上左右拖动实时预览任意时刻太阳与月亮位置。
 */
@Composable
fun SunMoonOrbitCanvas(
    astronomy: AstronomyInfo,
    previewMinuteOfDay: Int,
    onScrubMinute: ((Int) -> Unit)? = null,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val glowPulse: Float = if (animate) {
        val transition = rememberInfiniteTransition(label = "orbit_glow")
        val p by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sun_glow"
        )
        p
    } else {
        1.0f
    }

    val gestureModifier = if (onScrubMinute != null) {
        Modifier
            .pointerInput(onScrubMinute) {
                detectTapGestures { pos ->
                    val padX = size.width * 0.06f
                    val usable = (size.width - padX * 2f).coerceAtLeast(1f)
                    val frac = ((pos.x - padX) / usable).coerceIn(0f, 1f)
                    onScrubMinute((frac * 1439f).toInt())
                }
            }
            .pointerInput(onScrubMinute) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val padX = size.width * 0.06f
                    val usable = (size.width - padX * 2f).coerceAtLeast(1f)
                    val frac = ((change.position.x - padX) / usable).coerceIn(0f, 1f)
                    onScrubMinute((frac * 1439f).toInt())
                }
            }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(84.dp)
            .then(gestureModifier)
    ) {
        val w = size.width
        val h = size.height
        val padX = w * 0.06f
        val usableW = w - padX * 2f
        val horizonY = h * 0.56f
        val ampY = h * 0.37f

        // 1. 地平线发光带
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0x80BDD4F5), Color.Transparent)
            ),
            start = Offset(padX * 0.4f, horizonY),
            end = Offset(w - padX * 0.4f, horizonY),
            strokeWidth = 1.2.dp.toPx()
        )

        // 2. 太阳完整轨迹：拆分白天连续弧 + 左右两段独立夜间弧（彻底消除横跨弦线）
        val dayPath = Path()
        val nightPath = Path()
        var prevAbove: Boolean? = null
        val steps = 96
        for (i in 0..steps) {
            val minute = (i * 1440) / steps
            val x = padX + (minute / 1440f) * usableW
            val elev = AstronomyEngine.sunNormalizedElevation(minute, astronomy)
            val y = horizonY - elev * ampY
            val above = elev >= 0f
            if (above) {
                if (prevAbove != true) dayPath.moveTo(x, y) else dayPath.lineTo(x, y)
            } else {
                if (prevAbove != false) nightPath.moveTo(x, y) else nightPath.lineTo(x, y)
            }
            prevAbove = above
        }

        // 夜间微暗弧（左右独立分段）
        drawPath(
            path = nightPath,
            color = Color(0xFF7CA0DE).copy(alpha = 0.42f),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )

        // 白天暖金弧
        drawPath(
            path = dayPath,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFFFFC875), Color(0xFFFFE68F), Color(0xFFFF8F6B))
            ),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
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
            color = Color(0xFFC2DCFF).copy(alpha = 0.42f),
            style = Stroke(
                width = 1.3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
            )
        )

        // 4. 日出 / 日落交点标记
        val srX = padX + (astronomy.sunriseMinute / 1440f) * usableW
        val ssX = padX + (astronomy.sunsetMinute / 1440f) * usableW
        drawCircle(color = Color(0xFFFFD080), radius = 2.8.dp.toPx(), center = Offset(srX, horizonY))
        drawCircle(color = Color(0xFFFF8E6E), radius = 2.8.dp.toPx(), center = Offset(ssX, horizonY))

        // 5. 当前时刻垂直细引导线
        val curX = padX + (previewMinuteOfDay / 1440f) * usableW
        drawLine(
            color = Color(0x38FFFFFF),
            start = Offset(curX, h * 0.08f),
            end = Offset(curX, h * 0.94f),
            strokeWidth = 1.dp.toPx()
        )

        // 6. 当前预览时刻的太阳位置
        val sunElev = AstronomyEngine.sunNormalizedElevation(previewMinuteOfDay, astronomy)
        val sunY = horizonY - sunElev * ampY
        val sunAbove = sunElev >= 0f

        drawCircle(
            brush = Brush.radialGradient(
                colors = if (sunAbove) {
                    listOf(Color(0xAAFFC266), Color.Transparent)
                } else {
                    listOf(Color(0x6688A8E6), Color.Transparent)
                },
                center = Offset(curX, sunY),
                radius = 13.dp.toPx() * glowPulse
            ),
            radius = 13.dp.toPx() * glowPulse,
            center = Offset(curX, sunY)
        )
        drawCircle(
            color = if (sunAbove) Color(0xFFFFEEA3) else Color(0xFFA2BCEB),
            radius = 4.4.dp.toPx(),
            center = Offset(curX, sunY)
        )

        // 7. 当前预览时刻的月亮位置
        val moonElev = AstronomyEngine.moonNormalizedElevation(previewMinuteOfDay, astronomy)
        val moonY = horizonY - moonElev * (ampY * 0.78f)
        drawCircle(
            color = Color(0xFFE6F2FF).copy(alpha = if (moonElev >= 0f) 0.96f else 0.48f),
            radius = 3.2.dp.toPx(),
            center = Offset(curX, moonY)
        )
    }
}

/**
 * 逼真 3D 月相圆盘：
 * 以高清 3D 满月表面纹理为底，叠加天文精确球面明暗交界线（保留地球反照微弱暗面陨石坑质感）与月晕光环。
 */
@Composable
fun RealisticMoonPhaseDisc(
    phaseFraction: Double,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // 1. 柔和外月晕
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55E6F0FF), Color.Transparent),
                    center = center,
                    radius = r * 1.28f
                ),
                radius = r * 1.28f,
                center = center
            )
        }

        // 2. 高清 3D 月面纹理底图
        Image(
            painter = painterResource(id = R.drawable.ic_moon_3d),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        )

        // 3. 天文精确明暗交界阴影层（半透明地球反照阴影，暗部仍隐约可见真实月海纹理）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val moonClip = Path().apply {
                addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
            }
            val shadowColor = Color(0xD80A1326)

            clipPath(moonClip) {
                val waxing = phaseFraction < 0.5
                val k = cos(2.0 * PI * phaseFraction).toFloat() // 1=新月, 0=弦月, -1=满月
                val termRx = abs(k) * r

                // 阴影半圆（盈月时暗部在左 90..270°，亏月时暗部在右 -90..90°）
                if (k > -0.98f) {
                    val darkPath = Path().apply {
                        if (waxing) {
                            // 左侧暗部半圆
                            arcTo(Rect(center.x - r, center.y - r, center.x + r, center.y + r), 90f, 180f, false)
                            if (k >= 0f) {
                                // 不足半月：暗部向右凸出（椭圆右半边）
                                arcTo(Rect(center.x - termRx, center.y - r, center.x + termRx, center.y + r), -90f, 180f, false)
                            } else {
                                // 超过半月：暗部向左凹进（椭圆左半边）
                                arcTo(Rect(center.x - termRx, center.y - r, center.x + termRx, center.y + r), -90f, -180f, false)
                            }
                            close()
                        } else {
                            // 右侧暗部半圆
                            arcTo(Rect(center.x - r, center.y - r, center.x + r, center.y + r), -90f, 180f, false)
                            if (k >= 0f) {
                                // 不足半月：暗部向左凸出
                                arcTo(Rect(center.x - termRx, center.y - r, center.x + termRx, center.y + r), 90f, 180f, false)
                            } else {
                                // 超过半月：暗部向右凹进
                                arcTo(Rect(center.x - termRx, center.y - r, center.x + termRx, center.y + r), 90f, -180f, false)
                            }
                            close()
                        }
                    }
                    drawPath(path = darkPath, color = shadowColor)
                }

                // 球面边缘柔暗光晕（Limb Darkening）增加立体球感
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.72f to Color.Transparent,
                            1.0f to Color(0x55081020)
                        ),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
            }

            // 极细月轮银边
            drawCircle(
                color = Color(0x48DDE8FF),
                radius = r - 0.5.dp.toPx(),
                center = center,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    }
}

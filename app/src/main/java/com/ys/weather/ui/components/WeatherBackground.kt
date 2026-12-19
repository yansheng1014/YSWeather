package com.ys.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import com.ys.weather.model.SkyTimePhase
import com.ys.weather.model.WeatherCategory
import com.ys.weather.ui.theme.LocalWeatherAtmosphere
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 电影级连续物理动态气象背景引擎（ZERO 周期跳变 / ZERO 卡通线条）：
 *
 * 彻底根除原 RepeatMode.Restart + 非整数倍相位的回绕卡顿问题：
 * 全面改用 `withFrameNanos` 真实帧间隔 `dt` 驱动持久粒子状态，
 * 雪花、雨丝、云霭、微光尘埃均在视口外无缝重生，丝滑如物理实时渲染。
 *
 * 覆盖全部昼夜时段 (DAWN / DAY / GOLDEN_HOUR / DUSK / NIGHT) × 全部天气态：
 * - 晴天白天：多层瑞利散射柔和日冕光穹 + 高空微动卷云 + 柔和空气bokeh（零线条画阳光！）
 * - 黎明/日落黄金时刻/暮色：地平线多层大气辉光 + 逆光流动薄云
 * - 晴夜/少云夜：斜向银河星云 + 多星等微色温闪烁星空 + 随机自然流星
 * - 多云/阴天：三层景深体积柔云（椭圆多层径向渐变）视差流动
 * - 雾霾：缓慢涌动的多层半透明水平雾幕
 * - 毛毛雨/雨/暴雨：三层景深斜落渐变雨丝 + 顶部移动雨云 + 底部水汽微雾
 * - 雷暴：暗涌云层 + 暴雨物理 + 随机双脉冲自然云内闪电辉光
 * - 雪天：三层景深真实重力飘雪 + 正弦风场摇曳 + 近景柔焦雪花（绝对连贯不回跳！）
 */
@Composable
fun WeatherDynamicBackground(
    category: WeatherCategory,
    skyPhase: SkyTimePhase,
    isSunsetGolden: Boolean,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val sim = remember { WeatherParticleSystem() }
    var frameTrigger by remember { mutableLongStateOf(0L) }

    LaunchedEffect(animate, category) {
        if (!animate) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = nowNanos
            sim.step(dt, category)
            frameTrigger = nowNanos
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // 读取触发器以驱动每帧平滑重绘
        @Suppress("UNUSED_EXPRESSION")
        frameTrigger

        val w = size.width
        val h = size.height
        val t = sim.elapsedSec
        val isNight = skyPhase == SkyTimePhase.NIGHT

        // 1. 基底连续垂直大气渐变
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to atmosphere.skyTop,
                    0.50f to atmosphere.skyMid,
                    1.00f to atmosphere.skyBottom
                )
            ),
            size = size
        )

        // 2. 时段与天气叠加光影层
        when {
            (skyPhase == SkyTimePhase.GOLDEN_HOUR || isSunsetGolden) &&
                category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                drawHorizonGlow(
                    w = w,
                    h = h,
                    t = t,
                    primary = Color(0xA6FFC27A),
                    secondary = Color(0x5EFF7788),
                    horizonY = 0.80f
                )
                // 柔美晚霞斜照光晕
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x66FFE9C2),
                            0.40f to Color(0x36FF9D78),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(w * 0.72f + sin(t * 0.16f) * w * 0.02f, h * 0.28f),
                        radius = w * 0.62f
                    ),
                    radius = w * 0.62f,
                    center = Offset(w * 0.72f + sin(t * 0.16f) * w * 0.02f, h * 0.28f)
                )
                drawCloudBanks(sim.clouds, w, h, tint = Color(0x4AD4A2B0), count = 4)
            }

            skyPhase == SkyTimePhase.DAWN &&
                category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                drawHorizonGlow(
                    w = w,
                    h = h,
                    t = t,
                    primary = Color(0x6EFFB6A6),
                    secondary = Color(0x389FB8FF),
                    horizonY = 0.86f
                )
                drawCloudBanks(sim.clouds, w, h, tint = Color(0x30FFE0D4), count = 3)
            }

            skyPhase == SkyTimePhase.DUSK &&
                category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY) -> {
                drawHorizonGlow(
                    w = w,
                    h = h,
                    t = t,
                    primary = Color(0x52D98899),
                    secondary = Color(0x30697ACC),
                    horizonY = 0.86f
                )
                drawStarfield(sim.stars, w, h, t, alphaScale = 0.65f)
                drawCloudBanks(sim.clouds, w, h, tint = Color(0x28D4B8D8), count = 3)
            }

            category == WeatherCategory.CLEAR && !isNight -> {
                // 柔和瑞利散射日冕（绝不使用 drawLine 线条画太阳！）
                val breath = 1f + 0.045f * sin(t * 0.65f)
                val sunCenter = Offset(w * 0.80f + sin(t * 0.18f) * w * 0.02f, h * 0.14f)

                // 外层大气温润漫射光晕
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x70FFF6DC),
                            0.28f to Color(0x42FFD98E),
                            0.62f to Color(0x18B8E3FF),
                            1.00f to Color.Transparent
                        ),
                        center = sunCenter,
                        radius = w * 0.92f * breath
                    ),
                    radius = w * 0.92f * breath,
                    center = sunCenter
                )
                // 内核柔和光球
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xCCFFFFFF),
                            0.25f to Color(0x88FFF2B8),
                            0.65f to Color(0x28FFD67D),
                            1.00f to Color.Transparent
                        ),
                        center = sunCenter,
                        radius = w * 0.30f * breath
                    ),
                    radius = w * 0.30f * breath,
                    center = sunCenter
                )
                // 极淡高空卷云缓慢飘移
                drawCloudBanks(sim.clouds, w, h, tint = Color(0x1CFFFFFF), count = 3)
                // 轻柔漂浮阳光微光尘埃
                for (mote in sim.motes) {
                    val pulse = 0.45f + 0.55f * ((sin(t * mote.twinkleSpeed + mote.phase) + 1f) * 0.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFFAEA).copy(alpha = mote.alpha * pulse),
                                Color.Transparent
                            ),
                            center = Offset(mote.x * w, mote.y * h),
                            radius = mote.radius * w * 2.1f
                        ),
                        radius = mote.radius * w * 2.1f,
                        center = Offset(mote.x * w, mote.y * h)
                    )
                }
            }

            (category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY) && isNight -> {
                // 清透月晕氛围光（无硬边黑球，与发光弯月图标浑然一体）
                val moonBloom = Offset(w * 0.78f, h * 0.16f)
                val moonPulse = 1f + 0.05f * sin(t * 0.55f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x42E8F1FF),
                            0.35f to Color(0x2299BCFF),
                            0.72f to Color(0x0D5B7EE0),
                            1.00f to Color.Transparent
                        ),
                        center = moonBloom,
                        radius = w * 0.58f * moonPulse
                    ),
                    radius = w * 0.58f * moonPulse,
                    center = moonBloom
                )
                // 斜向柔和银河光带
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x2E7BA8FF),
                            0.45f to Color(0x185F7DD6),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(w * 0.30f, h * 0.28f),
                        radius = w * 0.76f
                    ),
                    radius = w * 0.76f,
                    center = Offset(w * 0.30f, h * 0.28f)
                )
                drawStarfield(sim.stars, w, h, t, alphaScale = 1.0f)

                // 自然随机流星
                if (sim.meteorAlpha > 0.01f) {
                    val hx = sim.meteorX * w
                    val hy = sim.meteorY * h
                    val tx = hx + w * 0.20f
                    val ty = hy - h * 0.11f
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF).copy(alpha = 0.90f * sim.meteorAlpha),
                                Color(0xFFBBD8FF).copy(alpha = 0.35f * sim.meteorAlpha),
                                Color.Transparent
                            ),
                            start = Offset(hx, hy),
                            end = Offset(tx, ty)
                        ),
                        start = Offset(hx, hy),
                        end = Offset(tx, ty),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.95f * sim.meteorAlpha),
                        radius = 2.1f,
                        center = Offset(hx, hy)
                    )
                }

                if (category == WeatherCategory.PARTLY_CLOUDY) {
                    drawCloudBanks(sim.clouds, w, h, tint = Color(0x246282B8), count = 4)
                }
            }

            category == WeatherCategory.PARTLY_CLOUDY -> {
                val glowCenter = Offset(w * 0.76f, h * 0.18f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x44FFEBC2), Color(0x18B5DAFF), Color.Transparent),
                        center = glowCenter,
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = glowCenter
                )
                drawCloudBanks(sim.clouds, w, h, tint = Color(0x36FFFFFF), count = 5)
            }

            category == WeatherCategory.CLOUDY -> {
                drawCloudBanks(
                    sim.clouds,
                    w,
                    h,
                    tint = if (isNight) Color(0x286C84A6) else Color(0x30DCE9F7),
                    count = 6
                )
            }

            category == WeatherCategory.FOG -> {
                drawFogLayers(sim.clouds, w, h, tint = if (isNight) Color(0x2E8EA6C2) else Color(0x38EBF3FA))
            }

            category in listOf(
                WeatherCategory.DRIZZLE,
                WeatherCategory.RAIN,
                WeatherCategory.HEAVY_RAIN,
                WeatherCategory.THUNDERSTORM
            ) -> {
                // 顶部柔和雨云层
                drawCloudBanks(
                    sim.clouds,
                    w,
                    h,
                    tint = if (category == WeatherCategory.THUNDERSTORM) Color(0x306E78B8) else Color(0x2E9FC8EE),
                    count = 4,
                    maxY = 0.32f
                )

                // 雷暴自然云内辉光（平滑指数衰减）
                if (category == WeatherCategory.THUNDERSTORM && sim.lightningFlash > 0.01f) {
                    val fx = sim.lightningX * w
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFE6ECFF).copy(alpha = 0.55f * sim.lightningFlash),
                                Color(0xFF9EB4FF).copy(alpha = 0.22f * sim.lightningFlash),
                                Color.Transparent
                            ),
                            center = Offset(fx, h * 0.22f),
                            radius = w * 0.85f
                        ),
                        radius = w * 0.85f,
                        center = Offset(fx, h * 0.22f)
                    )
                }

                // 底部微弱水汽反光
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x248CC8F5), Color.Transparent),
                        center = Offset(w * 0.5f, h * 1.02f),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.5f, h * 1.02f)
                )

                val visibleDrops = when (category) {
                    WeatherCategory.DRIZZLE -> 18
                    WeatherCategory.RAIN -> 28
                    else -> 38
                }
                for (i in 0 until visibleDrops) {
                    val d = sim.rainDrops[i]
                    val headX = d.x * w
                    val headY = d.y * h
                    val len = h * (0.042f + d.depth * 0.025f)
                    val slant = len * 0.21f
                    val tailX = headX + slant
                    val tailY = headY - len
                    val alpha = when (d.depth) {
                        0 -> 0.16f
                        1 -> 0.28f
                        else -> 0.44f
                    }
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color(0xFFD8EEFF).copy(alpha = alpha)),
                            start = Offset(tailX, tailY),
                            end = Offset(headX, headY)
                        ),
                        start = Offset(tailX, tailY),
                        end = Offset(headX, headY),
                        strokeWidth = 1.1f + d.depth * 0.85f,
                        cap = StrokeCap.Round
                    )
                }
            }

            category == WeatherCategory.SNOW -> {
                // 柔和寒雾天光
                drawCloudBanks(
                    sim.clouds,
                    w,
                    h,
                    tint = if (isNight) Color(0x227A9EC4) else Color(0x2CEEF6FF),
                    count = 4,
                    maxY = 0.40f
                )
                // 连续重力飘雪（丝滑无任何跳变或重复回放卡顿）
                for (f in sim.snowFlakes) {
                    val x = f.x * w
                    val y = f.y * h
                    val r = w * f.radiusFrac
                    if (f.depth == 2) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = f.alpha),
                                    Color(0xFFDDF0FF).copy(alpha = f.alpha * 0.35f),
                                    Color.Transparent
                                ),
                                center = Offset(x, y),
                                radius = r * 2.2f
                            ),
                            radius = r * 2.2f,
                            center = Offset(x, y)
                        )
                    } else {
                        drawCircle(
                            color = Color.White.copy(alpha = f.alpha),
                            radius = r,
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHorizonGlow(
    w: Float,
    h: Float,
    t: Float,
    primary: Color,
    secondary: Color,
    horizonY: Float
) {
    val sway = sin(t * 0.22f) * w * 0.08f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary, secondary, Color.Transparent),
            center = Offset(w * 0.50f + sway, h * horizonY),
            radius = w * 0.92f
        ),
        radius = w * 0.92f,
        center = Offset(w * 0.50f + sway, h * horizonY)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.35f), Color.Transparent),
            center = Offset(w * 0.28f - sway * 0.6f, h * 0.34f),
            radius = w * 0.55f
        ),
        radius = w * 0.55f,
        center = Offset(w * 0.28f - sway * 0.6f, h * 0.34f)
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCloudBanks(
    clouds: List<CloudPuff>,
    w: Float,
    h: Float,
    tint: Color,
    count: Int,
    maxY: Float = 0.85f
) {
    val n = count.coerceAtMost(clouds.size)
    for (i in 0 until n) {
        val c = clouds[i]
        val cx = c.x * w
        val cy = (c.y * maxY).coerceIn(0.02f, maxY) * h
        val rx = c.rx * w
        val ry = c.ry * h
        scale(scaleX = 1f, scaleY = (ry / rx).coerceAtLeast(0.18f), pivot = Offset(cx, cy)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tint.copy(alpha = tint.alpha * c.alphaScale), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = rx
                ),
                radius = rx,
                center = Offset(cx, cy)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFogLayers(
    clouds: List<CloudPuff>,
    w: Float,
    h: Float,
    tint: Color
) {
    for (i in clouds.indices) {
        val c = clouds[i]
        val y = (0.14f + i * 0.145f) * h
        val shift = sin((c.x * 2f * PI).toFloat()) * w * 0.16f
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.5f to tint.copy(alpha = tint.alpha * (0.65f + (i % 2) * 0.25f)),
                    1.0f to Color.Transparent
                ),
                startY = y - h * 0.16f,
                endY = y + h * 0.16f
            ),
            topLeft = Offset(shift - w * 0.25f, y - h * 0.16f),
            size = Size(w * 1.5f, h * 0.32f)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarfield(
    stars: List<StarPoint>,
    w: Float,
    h: Float,
    t: Float,
    alphaScale: Float
) {
    for (s in stars) {
        val twinkle = 0.30f + 0.70f * ((sin(t * s.speed + s.phase) + 1f) * 0.5f)
        val a = (s.baseAlpha * twinkle * alphaScale).coerceIn(0f, 1f)
        val cx = s.x * w
        val cy = s.y * h
        val r = s.radiusFrac * w
        if (s.hasHalo) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(s.color.copy(alpha = a * 0.55f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 3.0f
                ),
                radius = r * 3.0f,
                center = Offset(cx, cy)
            )
        }
        drawCircle(
            color = s.color.copy(alpha = a),
            radius = r,
            center = Offset(cx, cy)
        )
    }
}

private class CloudPuff(
    var x: Float,
    val y: Float,
    val rx: Float,
    val ry: Float,
    val speedX: Float,
    val alphaScale: Float
)

private class StarPoint(
    val x: Float,
    val y: Float,
    val radiusFrac: Float,
    val baseAlpha: Float,
    val speed: Float,
    val phase: Float,
    val color: Color,
    val hasHalo: Boolean
)

private class SunMote(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val alpha: Float,
    val twinkleSpeed: Float,
    val phase: Float
)

private class RainDrop(
    var x: Float,
    var y: Float,
    val depth: Int,
    val speedY: Float
)

private class SnowFlake(
    var x: Float,
    var y: Float,
    val depth: Int,
    val baseSpeedY: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phase: Float,
    val radiusFrac: Float,
    val alpha: Float
)

private class WeatherParticleSystem {
    private val rng = Random(20261219)
    var elapsedSec = 0f

    // 云层（无限循环平移，出右边界无缝从左侧进入）
    val clouds: List<CloudPuff> = List(6) { i ->
        CloudPuff(
            x = (i / 6f) + rng.nextFloat() * 0.14f,
            y = 0.08f + (i % 3) * 0.24f + rng.nextFloat() * 0.10f,
            rx = 0.42f + rng.nextFloat() * 0.24f,
            ry = 0.14f + rng.nextFloat() * 0.10f,
            speedX = 0.014f + (i % 3) * 0.008f,
            alphaScale = 0.65f + (i % 3) * 0.18f
        )
    }

    // 星空
    val stars: List<StarPoint> = List(28) { i ->
        val tint = when (i % 5) {
            0 -> Color(0xFFFFF1D6) // 暖微黄星
            1 -> Color(0xFFCDE2FF) // 蓝白星
            else -> Color(0xFFF4F8FF)
        }
        val bright = i % 5 == 0
        StarPoint(
            x = rng.nextFloat() * 0.92f + 0.04f,
            y = rng.nextFloat() * 0.88f + 0.04f,
            radiusFrac = if (bright) 0.0080f else (0.0038f + rng.nextFloat() * 0.0032f),
            baseAlpha = if (bright) 0.92f else (0.45f + rng.nextFloat() * 0.42f),
            speed = 0.65f + rng.nextFloat() * 1.35f,
            phase = rng.nextFloat() * (2f * PI.toFloat()),
            color = tint,
            hasHalo = bright
        )
    }

    // 阳光微光尘埃
    val motes: List<SunMote> = List(10) {
        SunMote(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            vx = (rng.nextFloat() - 0.5f) * 0.015f,
            vy = -0.012f - rng.nextFloat() * 0.016f,
            radius = 0.006f + rng.nextFloat() * 0.008f,
            alpha = 0.22f + rng.nextFloat() * 0.24f,
            twinkleSpeed = 0.8f + rng.nextFloat() * 1.1f,
            phase = rng.nextFloat() * (2f * PI.toFloat())
        )
    }

    // 雨丝（三层景深）
    val rainDrops: List<RainDrop> = List(38) { i ->
        val depth = i % 3
        RainDrop(
            x = rng.nextFloat() * 1.25f,
            y = rng.nextFloat() * 1.15f - 0.1f,
            depth = depth,
            speedY = when (depth) {
                0 -> 0.58f + rng.nextFloat() * 0.12f
                1 -> 0.88f + rng.nextFloat() * 0.18f
                else -> 1.24f + rng.nextFloat() * 0.24f
            }
        )
    }

    // 雪花（真实重力 + 独立摇曳频率，三层景深）
    val snowFlakes: List<SnowFlake> = List(34) { i ->
        val depth = i % 3
        SnowFlake(
            x = rng.nextFloat(),
            y = rng.nextFloat() * 1.16f - 0.08f,
            depth = depth,
            baseSpeedY = when (depth) {
                0 -> 0.058f + rng.nextFloat() * 0.018f
                1 -> 0.095f + rng.nextFloat() * 0.025f
                else -> 0.145f + rng.nextFloat() * 0.032f
            },
            swayAmp = 0.018f + depth * 0.012f,
            swayFreq = 0.75f + rng.nextFloat() * 0.85f,
            phase = rng.nextFloat() * (2f * PI.toFloat()),
            radiusFrac = when (depth) {
                0 -> 0.0045f + rng.nextFloat() * 0.002f
                1 -> 0.0070f + rng.nextFloat() * 0.0025f
                else -> 0.0105f + rng.nextFloat() * 0.0035f
            },
            alpha = when (depth) {
                0 -> 0.36f
                1 -> 0.60f
                else -> 0.82f
            }
        )
    }

    // 随机流星状态
    var meteorX = 0f
    var meteorY = 0f
    var meteorAlpha = 0f
    private var meteorActive = false
    private var meteorCooldown = 4.5f

    // 随机闪电状态
    var lightningFlash = 0f
    var lightningX = 0.5f
    private var lightningCooldown = 3.2f

    fun step(dt: Float, category: WeatherCategory) {
        elapsedSec += dt

        // 1. 连续平滑云层流动
        for (c in clouds) {
            c.x += c.speedX * dt
            if (c.x - c.rx > 1.15f) {
                c.x = -c.rx - 0.10f
            }
        }

        // 2. 阳光微尘
        if (category == WeatherCategory.CLEAR) {
            for (m in motes) {
                m.x += (m.vx + sin(elapsedSec * 0.5f + m.phase) * 0.008f) * dt
                m.y += m.vy * dt
                if (m.y < -0.08f) {
                    m.y = 1.06f
                    m.x = rng.nextFloat()
                }
                if (m.x < -0.08f) m.x = 1.08f
                if (m.x > 1.08f) m.x = -0.08f
            }
        }

        // 3. 流星自然触发
        if (meteorActive) {
            meteorX -= 0.72f * dt
            meteorY += 0.40f * dt
            meteorAlpha -= 1.35f * dt
            if (meteorAlpha <= 0f || meteorX < -0.25f || meteorY > 1.1f) {
                meteorActive = false
                meteorAlpha = 0f
                meteorCooldown = 7.0f + rng.nextFloat() * 9.0f
            }
        } else {
            meteorCooldown -= dt
            if (meteorCooldown <= 0f) {
                meteorActive = true
                meteorX = 0.65f + rng.nextFloat() * 0.40f
                meteorY = 0.06f + rng.nextFloat() * 0.22f
                meteorAlpha = 1.0f
            }
        }

        // 4. 雨滴连续物理下落
        if (category in listOf(
                WeatherCategory.DRIZZLE,
                WeatherCategory.RAIN,
                WeatherCategory.HEAVY_RAIN,
                WeatherCategory.THUNDERSTORM
            )
        ) {
            val speedScale = when (category) {
                WeatherCategory.DRIZZLE -> 0.72f
                WeatherCategory.RAIN -> 1.00f
                else -> 1.28f
            }
            for (d in rainDrops) {
                val vy = d.speedY * speedScale
                d.y += vy * dt
                d.x -= vy * 0.19f * dt
                if (d.y > 1.12f || d.x < -0.15f) {
                    d.y = -0.06f - rng.nextFloat() * 0.18f
                    d.x = rng.nextFloat() * 1.28f
                }
            }
        }

        // 5. 雷暴随机云内辉光
        if (category == WeatherCategory.THUNDERSTORM) {
            if (lightningFlash > 0f) {
                lightningFlash *= exp(-dt * 7.5f)
                if (lightningFlash < 0.01f) lightningFlash = 0f
            }
            lightningCooldown -= dt
            if (lightningCooldown <= 0f) {
                lightningFlash = 0.75f + rng.nextFloat() * 0.25f
                lightningX = 0.20f + rng.nextFloat() * 0.60f
                lightningCooldown = 3.2f + rng.nextFloat() * 5.8f
            }
        } else {
            lightningFlash = 0f
        }

        // 6. 雪花连续物理下落与风场摇曳（零跳变、零卡顿！）
        if (category == WeatherCategory.SNOW) {
            for (f in snowFlakes) {
                f.y += f.baseSpeedY * dt
                f.x += sin(elapsedSec * f.swayFreq + f.phase) * f.swayAmp * dt
                if (f.y > 1.08f) {
                    f.y = -0.06f - rng.nextFloat() * 0.06f
                    f.x = rng.nextFloat()
                }
                if (f.x < -0.08f) f.x = 1.08f
                if (f.x > 1.08f) f.x = -0.08f
            }
        }
    }
}

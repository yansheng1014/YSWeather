package com.ys.weather.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.ys.weather.model.BarometerReading
import com.ys.weather.model.WeatherSnapshot
import com.ys.weather.model.windDirectionChinese
import com.ys.weather.model.windSpeedToBeaufort
import com.ys.weather.ui.theme.WeatherPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MetricsScreen(
    snapshot: WeatherSnapshot?,
    barometer: BarometerReading?,
    isActivePage: Boolean
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isActivePage) {
        if (isActivePage) runCatching { focusRequester.requestFocus() }
    }

    val current = snapshot?.current
    val aqi = snapshot?.airQuality
    val glow = snapshot?.sunsetGlow

    val glowProgress by animateFloatAsState(
        targetValue = if (isActivePage) (glow?.sunsetScore ?: 0) / 100f else 0f,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "glow_arc"
    )

    ScreenScaffold(
        scrollState = listState,
        scrollIndicator = { ScrollIndicator(state = listState) }
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester
                ),
            contentPadding = PaddingValues(top = 30.dp, bottom = 32.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // 1. 晚霞 & 朝霞环形仪表盘卡片
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF381E2C), Color(0xFF23192C))
                            )
                        )
                        .border(0.8.dp, WeatherPalette.SunsetCoral.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sw = 4.dp.toPx()
                            val inset = sw / 2f
                            drawArc(
                                color = Color(0x28FFFFFF),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - sw, size.height - sw),
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(WeatherPalette.SunsetGold, WeatherPalette.SunsetCoral, Color(0xFFE06D94))
                                ),
                                startAngle = -90f,
                                sweepAngle = 360f * glowProgress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - sw, size.height - sw),
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${glow?.sunsetScore ?: "--"}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFE0CE)
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "晚霞 · ${glow?.sunsetGrade ?: "--"}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WeatherPalette.SunsetCoral
                        )
                        Text(
                            text = "高云 ${glow?.highCloudPercent ?: "--"}% · ${glow?.visibilityKm?.roundToInt() ?: "--"}km",
                            fontSize = 9.5.sp,
                            color = WeatherPalette.TextSecondary
                        )
                        Text(
                            text = "朝霞 ${glow?.sunriseScore ?: "--"}% (${glow?.sunriseGrade ?: "--"})",
                            fontSize = 9.5.sp,
                            color = WeatherPalette.SunsetGold.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // 2. 手表气压计反推海拔 & 变天趋势卡片
            item {
                val accent = if (barometer?.isStormRisk == true) WeatherPalette.AqiPoor else Color(0xFFC5A8FF)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WeatherPalette.SurfaceCard)
                        .border(0.8.dp, accent.copy(alpha = 0.36f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (barometer?.isFromHardwareSensor == true) "实测海拔 (QNH校准)" else "气压海拔",
                            fontSize = 9.5.sp,
                            color = WeatherPalette.TextSecondary
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = barometer?.let { "${it.altitudeMeters.roundToInt()} m" } ?: "-- m",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = barometer?.trendLabel ?: "等待气压计",
                            fontSize = 9.5.sp,
                            color = if (barometer?.isStormRisk == true) WeatherPalette.SunsetGold else WeatherPalette.TextMuted
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = barometer?.let { String.format("%.1f", it.sensorPressureHpa) }
                                ?: current?.pressureHpa?.roundToInt()?.toString()
                                ?: "--",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WeatherPalette.TextPrimary
                        )
                        Text(
                            text = "hPa",
                            fontSize = 9.sp,
                            color = WeatherPalette.TextMuted
                        )
                    }
                }
            }

            // 3. 第一排 2x2：AQI & UV
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val aqiColor = when {
                        (aqi?.aqi ?: 35) <= 50 -> WeatherPalette.AqiGood
                        (aqi?.aqi ?: 35) <= 100 -> WeatherPalette.AqiModerate
                        else -> WeatherPalette.AqiPoor
                    }
                    CompactMetricCard(
                        title = "空气质量",
                        value = if (aqi != null) "${aqi.aqi} ${aqi.levelLabel}" else "--",
                        sub = if (aqi != null) "PM2.5 ${aqi.pm25.roundToInt()}" else "--",
                        accent = aqiColor,
                        modifier = Modifier.weight(1f)
                    )

                    val uv = current?.uvIndex ?: 0.0
                    val uvLevel = when {
                        uv < 3 -> "弱"
                        uv < 6 -> "中等"
                        uv < 8 -> "强"
                        else -> "极强"
                    }
                    CompactMetricCard(
                        title = "紫外线",
                        value = "${uv.roundToInt()} $uvLevel",
                        sub = "云量 ${current?.cloudCoverPercent ?: "--"}%",
                        accent = WeatherPalette.SunsetGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. 第二排 2x2：湿度露点 & 能见度
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactMetricCard(
                        title = "湿度",
                        value = "${current?.humidityPercent ?: "--"}%",
                        sub = "露点 ${current?.dewPointC?.roundToInt() ?: "--"}°",
                        accent = WeatherPalette.RainBlue,
                        modifier = Modifier.weight(1f)
                    )

                    CompactMetricCard(
                        title = "能见度",
                        value = current?.let { "${it.visibilityKm.roundToInt()} km" } ?: "--",
                        sub = current?.let { "降水 ${String.format("%.1f", it.precipitationMm)}mm" } ?: "--",
                        accent = WeatherPalette.SkyAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 5. 风向罗盘胶囊卡片
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WeatherPalette.SurfaceCard)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = current?.let { windDirectionChinese(it.windDirectionDeg) } ?: "风向",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WeatherPalette.TextPrimary
                        )
                        Text(
                            text = current?.let {
                                "${windSpeedToBeaufort(it.windSpeedKmh)}级 · ${it.windSpeedKmh.roundToInt()} km/h"
                            } ?: "--",
                            fontSize = 9.5.sp,
                            color = WeatherPalette.TextSecondary
                        )
                    }
                    WindCompassBadge(
                        directionDeg = current?.windDirectionDeg ?: 0,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMetricCard(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(WeatherPalette.SurfaceCard)
            .border(0.7.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            fontSize = 9.5.sp,
            color = WeatherPalette.TextSecondary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = sub,
            fontSize = 9.sp,
            color = WeatherPalette.TextMuted
        )
    }
}

@Composable
private fun WindCompassBadge(
    directionDeg: Int,
    modifier: Modifier = Modifier
) {
    val animatedDeg by animateFloatAsState(
        targetValue = directionDeg.toFloat(),
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "wind_compass"
    )
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = Color(0x22FFFFFF),
            radius = r,
            center = c,
            style = Stroke(width = 1.4.dp.toPx())
        )
        val rad = ((animatedDeg - 90.0) * PI / 180.0).toFloat()
        val tip = Offset(c.x + cos(rad) * r * 0.72f, c.y + sin(rad) * r * 0.72f)
        val tail = Offset(c.x - cos(rad) * r * 0.45f, c.y - sin(rad) * r * 0.45f)
        drawLine(
            color = WeatherPalette.SkyAccent,
            start = tail,
            end = tip,
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = WeatherPalette.SunsetCoral, radius = 2.4.dp.toPx(), center = tip)
    }
}

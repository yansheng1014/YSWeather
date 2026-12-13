package com.ys.weather.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.ys.weather.model.HourlyPoint
import com.ys.weather.model.windSpeedToBeaufort
import com.ys.weather.ui.components.WeatherIcon
import com.ys.weather.ui.components.watchRotaryStep
import com.ys.weather.ui.theme.WeatherPalette
import kotlin.math.roundToInt

@Composable
fun HourlyForecastScreen(
    hourly: List<HourlyPoint>,
    isActivePage: Boolean
) {
    var selectedIdx by remember(hourly) { mutableIntStateOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, (hourly.size - 1).coerceAtLeast(0))
    val selected = hourly.getOrNull(safeIdx)

    // 显示 6 小时窗口随旋转表圈平滑滑动
    val windowSize = 6
    val startIdx = (safeIdx - 2).coerceIn(0, (hourly.size - windowSize).coerceAtLeast(0))
    val visible = hourly.drop(startIdx).take(windowSize)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0C1426), Color(0xFF101D34), Color(0xFF070A12))
                )
            )
            .watchRotaryStep(active = isActivePage && hourly.isNotEmpty()) { delta ->
                selectedIdx = (selectedIdx + delta).coerceIn(0, (hourly.size - 1).coerceAtLeast(0))
            }
    ) {
        if (hourly.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("--", color = WeatherPalette.TextMuted, fontSize = 14.sp)
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 26.dp, bottom = 24.dp, start = 14.dp, end = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部高亮选中时刻胶囊
            if (selected != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(WeatherPalette.SurfaceCardActive)
                        .border(0.8.dp, WeatherPalette.SkyAccent.copy(alpha = 0.42f), RoundedCornerShape(20.dp))
                        .clickable {
                            selectedIdx = (selectedIdx + 1) % hourly.size
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WeatherIcon(
                        category = selected.category,
                        isDay = selected.isDay,
                        size = 22.dp,
                        animated = false
                    )
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = selected.hourLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WeatherPalette.TextPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${selected.temperatureC.roundToInt()}°",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = WeatherPalette.SunsetGold
                            )
                        }
                        Text(
                            text = "降水 ${selected.precipitationProb}% · ${windSpeedToBeaufort(selected.windSpeedKmh)}级风",
                            fontSize = 9.5.sp,
                            color = WeatherPalette.TextSecondary
                        )
                    }
                }
            }

            // 中央：贝塞尔温度曲线 + 降水概率柱
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部温度数字行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    visible.forEachIndexed { i, pt ->
                        val isCur = (startIdx + i) == safeIdx
                        Text(
                            text = "${pt.temperatureC.roundToInt()}°",
                            fontSize = if (isCur) 11.5.sp else 10.sp,
                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCur) WeatherPalette.SunsetGold else WeatherPalette.TextPrimary.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                HourlyCurveChart(
                    points = visible,
                    highlightedLocalIdx = (safeIdx - startIdx).coerceIn(0, (visible.size - 1).coerceAtLeast(0))
                )

                Spacer(Modifier.height(4.dp))

                // 底部时间刻度行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    visible.forEachIndexed { i, pt ->
                        val isCur = (startIdx + i) == safeIdx
                        Text(
                            text = pt.hourLabel.take(2) + "时",
                            fontSize = 9.5.sp,
                            fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCur) WeatherPalette.SkyAccent else WeatherPalette.TextMuted,
                            modifier = Modifier.clickable { selectedIdx = startIdx + i }
                        )
                    }
                }
            }

            // 极简底部时间窗口进度指示
            Text(
                text = "24H · ${safeIdx + 1}/${hourly.size}",
                fontSize = 9.5.sp,
                color = WeatherPalette.TextMuted
            )
        }
    }
}

@Composable
private fun HourlyCurveChart(
    points: List<HourlyPoint>,
    highlightedLocalIdx: Int
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .padding(horizontal = 10.dp)
    ) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val minT = points.minOf { it.temperatureC }
        val maxT = points.maxOf { it.temperatureC }
        val span = (maxT - minT).coerceAtLeast(2.0)

        val stepX = w / (points.size - 1)
        val topY = h * 0.14f
        val curveBottomY = h * 0.64f
        val barBottomY = h * 0.96f

        val coords = points.mapIndexed { i, pt ->
            val x = i * stepX
            val ratio = ((pt.temperatureC - minT) / span).toFloat()
            val y = curveBottomY - ratio * (curveBottomY - topY)
            Offset(x, y)
        }

        // 降水概率柱
        points.forEachIndexed { i, pt ->
            if (pt.precipitationProb > 0) {
                val barH = (pt.precipitationProb / 100f) * (h * 0.30f)
                val x = coords[i].x
                drawRoundRect(
                    color = WeatherPalette.RainBlue.copy(alpha = if (i == highlightedLocalIdx) 0.72f else 0.34f),
                    topLeft = Offset(x - 5.dp.toPx(), barBottomY - barH),
                    size = Size(10.dp.toPx(), barH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }

        // 三次贝塞尔曲线
        val linePath = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            for (i in 0 until coords.size - 1) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, barBottomY)
            lineTo(coords.first().x, barBottomY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(WeatherPalette.SkyAccent.copy(alpha = 0.28f), Color.Transparent),
                startY = topY,
                endY = barBottomY
            )
        )

        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                listOf(WeatherPalette.SkyAccent, Color(0xFFAAD8FF), WeatherPalette.SunsetGold)
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )

        coords.forEachIndexed { i, pt ->
            val isHi = i == highlightedLocalIdx
            if (isHi) {
                drawCircle(
                    color = WeatherPalette.SunsetGold.copy(alpha = 0.32f),
                    radius = 8.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = WeatherPalette.SunsetGold,
                    radius = 4.dp.toPx(),
                    center = pt
                )
            } else {
                drawCircle(
                    color = Color(0xFFC5E3FF),
                    radius = 2.6.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}

package com.ys.weather.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Text
import com.ys.weather.model.WeatherCategory
import com.ys.weather.ui.WeatherUiState
import com.ys.weather.ui.components.WeatherDynamicBackground
import com.ys.weather.ui.components.WeatherIcon
import com.ys.weather.ui.theme.WeatherPalette
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CurrentWeatherScreen(
    state: WeatherUiState,
    isActivePage: Boolean,
    onJumpToCities: () -> Unit,
    onJumpToMetrics: () -> Unit,
    onJumpToAstronomy: () -> Unit
) {
    val snap = state.snapshot
    val current = snap?.current
    val today = snap?.daily?.firstOrNull()
    val aqi = snap?.airQuality
    val glow = snap?.sunsetGlow
    val alert = state.smartAlert

    val nowMinute = Calendar.getInstance().let {
        it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
    }
    val nearSunset = abs(nowMinute - state.astronomy.sunsetMinute) <= 75
    val isSunsetGolden = nearSunset && (glow?.sunsetScore ?: 0) >= 55

    Box(modifier = Modifier.fillMaxSize()) {
        WeatherDynamicBackground(
            category = current?.category ?: WeatherCategory.CLEAR,
            isDay = current?.isDay ?: true,
            isSunsetGolden = isSunsetGolden,
            animate = isActivePage
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 26.dp, bottom = 24.dp, start = 14.dp, end = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部：城市名 + 极简状态点（点击进入城市管理/刷新）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onJumpToCities)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                if (state.isOffline) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(WeatherPalette.SunsetGold)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = state.selectedCity.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WeatherPalette.TextPrimary.copy(alpha = 0.94f)
                )
                if (state.isRefreshing) {
                    Spacer(Modifier.width(6.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.6.dp
                    )
                }
            }

            // 中央核心视觉：图标 + 平滑过渡超大温度 + 极简状态
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    WeatherIcon(
                        category = current?.category ?: WeatherCategory.PARTLY_CLOUDY,
                        isDay = current?.isDay ?: true,
                        size = 34.dp,
                        animated = isActivePage
                    )
                    Spacer(Modifier.width(6.dp))
                    val tempDisplay = current?.temperatureC?.roundToInt()?.let { "${it}°" } ?: "--°"
                    AnimatedContent(
                        targetState = tempDisplay,
                        transitionSpec = {
                            (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 5 })
                                .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 5 })
                        },
                        label = "temp_roll"
                    ) { text ->
                        Text(
                            text = text,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            letterSpacing = (-1.5).sp
                        )
                    }
                }

                Text(
                    text = if (current != null) {
                        "${current.label} · 体感 ${current.apparentTempC.roundToInt()}°"
                    } else {
                        "同步中"
                    },
                    fontSize = 12.sp,
                    color = WeatherPalette.TextPrimary.copy(alpha = 0.90f)
                )

                if (alert != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = alert.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = WeatherPalette.SunsetGold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x664A2918))
                            .clickable(onClick = onJumpToMetrics)
                            .padding(horizontal = 8.dp, vertical = 1.5.dp)
                    )
                } else if (today != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "↑${today.tempMaxC.roundToInt()}°  ↓${today.tempMinC.roundToInt()}°",
                        fontSize = 11.sp,
                        color = WeatherPalette.TextSecondary.copy(alpha = 0.88f)
                    )
                }
            }

            // 底部双胶囊：AQI + 晚霞概率
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val aqiColor = when {
                    (aqi?.aqi ?: 35) <= 50 -> WeatherPalette.AqiGood
                    (aqi?.aqi ?: 35) <= 100 -> WeatherPalette.AqiModerate
                    else -> WeatherPalette.AqiPoor
                }
                MetricPill(
                    text = if (aqi != null) "${aqi.levelLabel} · ${aqi.aqi}" else "AQI --",
                    textColor = aqiColor,
                    bgColor = Color(0x99121C2B),
                    borderColor = aqiColor.copy(alpha = 0.45f),
                    onClick = onJumpToMetrics
                )
                MetricPill(
                    text = if (glow != null) "晚霞 ${glow.sunsetScore}%" else "晚霞 --",
                    textColor = WeatherPalette.SunsetCoral,
                    bgColor = Color(0xAA331B24),
                    borderColor = WeatherPalette.SunsetCoral.copy(alpha = 0.50f),
                    onClick = onJumpToAstronomy
                )
            }
        }
    }
}

@Composable
private fun MetricPill(
    text: String,
    textColor: Color,
    bgColor: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = textColor
        )
    }
}
